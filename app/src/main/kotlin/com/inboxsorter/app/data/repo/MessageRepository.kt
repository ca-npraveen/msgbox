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

data class SyncStatus(val imported: Int = 0, val total: Int = 0, val active: Boolean = false, val failed: Boolean = false)

class MessageRepository(
  private val context: Context,
  private val database: AppDatabase,
  private val settings: SettingsRepository,
  private val finance: FinanceRepository,
  private val reminders: ReminderRepository,
  scope: CoroutineScope,
) {
  private val dao = database.messages()
  private val senderRules = database.senderRules()
  private val reader = SmsProviderReader(context.contentResolver)
  private val mutex = Mutex()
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
    context.contentResolver.registerContentObserver(
      Sms.CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refresh() }
      },
    )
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

  suspend fun sync(force: Boolean = false) = withContext(Dispatchers.IO) {
    if (context.checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) return@withContext
    mutex.withLock {
      status.value = SyncStatus(active = true)
      try {
        var after = if (force || dao.needsReparse(MessageClassifier.parserVersion)) 0L else settings.lastSyncedId()
        val overrides = senderRules.overrides().associate { it.normalizedAddress to Category.valueOf(it.category) }
        var count = 0
        reader.batches(after) { batch, total ->
          val indexed = database.withTransaction {
            val previous = dao.find(batch.map { it.id }).associateBy { it.providerId }
            val indexed = batch.map { index(it, previous[it.id], overrides) }
            dao.upsert(indexed)
            finance.index(indexed, labels)
            indexed
          }
          reminders.index(indexed, labels)
          after = maxOf(after, batch.last().id)
          count += batch.size
          status.value = SyncStatus(count, total, active = true)
        }
        val states = reader.states()
        database.withTransaction {
          dao.ids().chunked(SmsProviderReader.BATCH_SIZE).forEach { ids ->
            dao.delete(ids.filterNot(states::containsKey))
            val existing = dao.find(ids.filter(states::containsKey))
            val changes = existing.mapNotNull { message ->
              val current = states.getValue(message.providerId)
              if (current.read == message.read && current.type == message.type) null
              else message.copy(read = current.read, type = current.type)
            }
            if (changes.isNotEmpty()) dao.upsert(changes)
          }
        }
        settings.saveLastSyncedId(after)
        status.value = SyncStatus()
      } catch (_: SecurityException) {
        status.value = SyncStatus(failed = true)
      } catch (_: android.database.SQLException) {
        status.value = SyncStatus(failed = true)
      } catch (_: IllegalStateException) {
        status.value = SyncStatus(failed = true)
      } finally {
        if (status.value.active) status.value = SyncStatus()
      }
    }
  }

  private fun index(sms: ProviderSms, previous: MessageEntity?, overrides: Map<String, Category>): MessageEntity {
    val sender = SenderHeaderParser.parse(sms.address)
    val key = sender.normalized.ifBlank { "unknown:${sms.threadId}" }
    val parsed = MessageClassifier.classify(sms.address, sms.body, overrides[key])
    return MessageEntity(
      sms.id, sms.threadId, sms.address, key, sms.body, sms.date, sms.type, sms.read,
      sms.subscriptionId, parsed.category.name, parsed.otpCode != null, parsed.otpCode,
      previous?.starred ?: false, MessageClassifier.parserVersion, sms.dateSent,
    )
  }
}
