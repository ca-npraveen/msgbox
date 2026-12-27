package com.inboxsorter.app.data.repo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony.Sms
import androidx.room.withTransaction
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.inboxsorter.app.data.db.AppDatabase
import com.inboxsorter.app.data.db.BlockedSender
import com.inboxsorter.app.data.db.SenderOverride
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.data.telephony.ProviderSms
import com.inboxsorter.app.data.telephony.SmsProviderReader
import com.inboxsorter.app.data.telephony.SmsProviderWriter
import com.inboxsorter.app.data.telephony.SmsRole
import com.inboxsorter.app.domain.classify.MessageClassifier
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.work.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

data class SyncStatus(val imported: Int = 0, val total: Int = 0, val active: Boolean = false, val failed: Boolean = false)

class MessageRepository(
  private val context: Context,
  private val database: AppDatabase,
  private val settings: SettingsRepository,
  private val finance: FinanceRepository,
  private val reminders: ReminderRepository,
  private val role: SmsRole,
  private val writer: SmsProviderWriter,
  scope: CoroutineScope,
) {
  private val dao = database.messages()
  private val senderRules = database.senderRules()
  private val reader = SmsProviderReader(context.contentResolver)
  private val mutex = Mutex()
  private var observingProvider = false
  private var lastCompletedSyncId = 0L
  private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) { refresh() }
  }
  private val refreshes = Channel<Unit>(Channel.CONFLATED)
  private val status = MutableStateFlow(SyncStatus())
  val syncStatus = status.asStateFlow()
  val unreadCategories = dao.unreadCategories()
  val blocked = senderRules.blocked()
  private val labels by lazy {
    val json = context.assets.open("sender_map.json").bufferedReader().use { JSONObject(it.readText()) }
    json.keys().asSequence().filterNot { it.startsWith('_') }.associateWith { json.getString(it) }
  }

  init {
    scope.launch {
      for (request in refreshes) {
        delay(150)
        sync()
      }
    }
  }

  fun refresh() { refreshes.trySend(Unit) }

  fun threads(category: String, starred: Boolean, search: String, contactMatches: List<String>, limit: Int) =
    dao.threads(category, starred, search, contactMatches, limit)

  fun conversation(key: String, limit: Int) = dao.conversation(key, limit)
  suspend fun conversationIds(key: String) = dao.conversationIds(key)
  suspend fun find(id: Long) = dao.find(listOf(id)).firstOrNull()
  suspend fun starConversation(key: String, starred: Boolean) = dao.starConversation(key, starred)
  suspend fun starMessage(id: Long, starred: Boolean) = dao.starMessage(id, starred)
  suspend fun latestUnread(key: String) = dao.latestUnread(key, 6)
  suspend fun lastSim(key: String) = dao.lastSim(key)

  /** Marking unread flags only the newest incoming SMS, so the badge shows 1. */
  suspend fun markConversation(key: String, read: Boolean) {
    val ids = if (read) dao.unreadIds(key) else listOfNotNull(dao.latestIncomingId(key))
    if (ids.isNotEmpty()) writer.markRead(ids, read)
  }

  suspend fun markAllRead() {
    val ids = dao.allUnreadIds()
    if (ids.isNotEmpty()) writer.markRead(ids, true)
  }

  suspend fun isBlocked(key: String) = senderRules.isBlocked(key)
  suspend fun block(key: String) = senderRules.block(BlockedSender(key, System.currentTimeMillis()))
  suspend fun unblock(key: String) = senderRules.unblock(key)

  suspend fun move(key: String, category: Category) = mutex.withLock {
    database.withTransaction {
      senderRules.override(SenderOverride(key, category.name))
      dao.setCategory(key, category.name)
    }
    dao.conversationIds(key).chunked(SmsProviderReader.BATCH_SIZE).forEach { ids ->
      val messages = dao.find(ids)
      database.withTransaction { finance.index(messages, labels) }
      reminders.index(messages, labels)
    }
  }

  fun resort() {
    WorkManager.getInstance(context).enqueueUniqueWork(
      "resort", ExistingWorkPolicy.KEEP,
      OneTimeWorkRequestBuilder<SyncWorker>().setInputData(workDataOf("force" to true)).build(),
    )
  }

  fun label(address: String): String = labels[SenderHeaderParser.parse(address).normalized] ?: address

  suspend fun indexIncoming(id: Long): MessageEntity? = withContext(Dispatchers.IO) {
    val sms = reader.find(id) ?: return@withContext null
    val indexed = database.withTransaction {
      val key = senderKey(sms)
      val override = senderRules.categoryFor(key)?.let(Category::valueOf)
      val overrides = if (override == null) emptyMap() else mapOf(key to override)
      indexMessages(listOf(sms), overrides)
    }
    reminders.index(indexed, labels)
    indexed.single()
  }

  suspend fun sync(force: Boolean = false) = withContext(Dispatchers.IO) {
    // Google Play allows SMS access only while this is the default SMS app.
    if (!role.held()) return@withContext
    if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return@withContext
    mutex.withLock {
      status.value = SyncStatus(active = true)
      try {
        if (!observingProvider) {
          try {
            context.contentResolver.registerContentObserver(Sms.CONTENT_URI, true, observer)
            observingProvider = true
          } catch (_: SecurityException) {
            // An explicit refresh can still read SMS if the provider denies observation.
          }
        }
        var after = if (force || dao.needsReparse(MessageClassifier.parserVersion)) 0L else {
          try {
            settings.lastSyncedId()
          } catch (_: IOException) {
            lastCompletedSyncId
          }
        }
        val overrides = senderRules.overrides().associate { it.normalizedAddress to Category.valueOf(it.category) }
        var count = 0
        reader.batches(after) { batch, total ->
          val indexed = database.withTransaction { indexMessages(batch, overrides) }
          reminders.index(indexed, labels)
          after = maxOf(after, batch.last().id)
          count += batch.size
          status.value = SyncStatus(count, total, active = true)
        }
        database.withTransaction {
          val states = reader.states()
          val indexed = dao.states()
          indexed.asSequence().map { it.providerId }.filterNot(states::containsKey)
            .chunked(SmsProviderReader.BATCH_SIZE).forEach { dao.delete(it) }
          indexed.forEach { message ->
            val current = states[message.providerId]
            if (current != null && (current.read != message.read || current.type != message.type)) {
              dao.updateState(message.providerId, current.read, current.type)
            }
          }
        }
        lastCompletedSyncId = after
        try {
          settings.saveLastSyncedId(after)
        } catch (_: IOException) {
          // Keep the checkpoint for this process when preferences cannot be written.
        }
        status.value = SyncStatus()
      } catch (_: SecurityException) {
        status.value = SyncStatus(failed = true)
      } catch (_: android.database.SQLException) {
        status.value = SyncStatus(failed = true)
      } catch (_: IllegalStateException) {
        status.value = SyncStatus(failed = true)
      } catch (_: IllegalArgumentException) {
        status.value = SyncStatus(failed = true)
      } finally {
        if (status.value.active) status.value = SyncStatus()
      }
    }
  }

  private suspend fun indexMessages(batch: List<ProviderSms>, overrides: Map<String, Category>): List<MessageEntity> {
    val previous = dao.find(batch.map { it.id }).associateBy { it.providerId }
    val indexed = batch.map { index(it, previous[it.id], overrides) }
    dao.upsert(indexed)
    finance.index(indexed, labels)
    return indexed
  }

  private fun senderKey(sms: ProviderSms) =
    SenderHeaderParser.parse(sms.address).normalized.ifBlank { "unknown:${sms.threadId}" }

  private fun index(sms: ProviderSms, previous: MessageEntity?, overrides: Map<String, Category>): MessageEntity {
    val key = senderKey(sms)
    val parsed = MessageClassifier.classify(sms.address, sms.body, overrides[key])
    return MessageEntity(
      sms.id, sms.threadId, sms.address, key, sms.body, sms.date, sms.type, sms.read,
      sms.subscriptionId, parsed.category.name, parsed.otpCode != null, parsed.otpCode,
      previous?.starred ?: false, MessageClassifier.parserVersion, sms.dateSent,
    )
  }
}
