package com.inboxsorter.app.data.repo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Telephony.Sms
import androidx.room.withTransaction
import com.inboxsorter.app.data.db.AppDatabase
import com.inboxsorter.app.data.db.BlockedSender
import com.inboxsorter.app.data.db.ReminderEntity
import com.inboxsorter.app.data.db.SenderOverride
import com.inboxsorter.app.data.telephony.ProviderSms
import com.inboxsorter.app.data.telephony.SmsProviderReader
import com.inboxsorter.app.data.telephony.SmsProviderWriter
import com.inboxsorter.app.data.telephony.SmsRole
import com.inboxsorter.app.domain.backup.BackupBlocked
import com.inboxsorter.app.domain.backup.BackupOverride
import com.inboxsorter.app.domain.backup.BackupReminder
import com.inboxsorter.app.domain.backup.BackupSms
import com.inboxsorter.app.domain.backup.InboxBackup
import com.inboxsorter.app.domain.backup.RestoreIndex
import com.inboxsorter.app.domain.backup.SmsIdentity
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.reminders.ReminderKind
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

@OptIn(ExperimentalSerializationApi::class)
class BackupRepository(
  private val context: Context,
  private val database: AppDatabase,
  private val messages: MessageRepository,
  private val reminders: ReminderRepository,
  private val writer: SmsProviderWriter,
  private val role: SmsRole,
) {
  private val reader = SmsProviderReader(context.contentResolver)
  private val mutex = Mutex()
  private val format = Json { ignoreUnknownKeys = true }
  private val dao = database.messages()
  private val rules = database.senderRules()

  suspend fun export(uri: Uri): Int = withContext(Dispatchers.IO) {
    mutex.withLock {
      check(role.held()) { "Set MsgBox as the default SMS app first" }
      check(context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
        "SMS read access is required"
      }
      val entries = mutableListOf<BackupSms>()
      reader.batches(0) { batch, _ ->
        val stars = dao.find(batch.map { it.id }).filter { it.starred }.mapTo(hashSetOf()) { it.providerId }
        entries += batch.map {
          BackupSms(it.id, it.address, it.body, it.date, it.dateSent, it.type, it.read, it.id in stars)
        }
      }
      val backup = database.withTransaction {
        InboxBackup(
          InboxBackup.VERSION, entries,
          rules.overrides().map { BackupOverride(it.normalizedAddress, it.category) },
          rules.blockedOnce().map { BackupBlocked(it.normalizedAddress, it.createdAt) },
          database.reminders().all().map {
            BackupReminder(
              it.id, it.sourceMessageId, it.sourceAddress, it.sourceDateMillis, it.type, it.title,
              it.details, it.dueAtMillis, it.notifyAtMillis, it.secondNotifyAtMillis, it.amountPaise, it.status,
            )
          },
        )
      }
      checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { format.encodeToStream(backup, it) }
      entries.size
    }
  }

  /** Writes a dated file and keeps the newest [KEPT]. Only files this app named are ever removed. */
  suspend fun exportToFolder(tree: Uri): Int = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val folderId = DocumentsContract.getTreeDocumentId(tree)
    val folder = DocumentsContract.buildDocumentUriUsingTree(tree, folderId)
    val name = PREFIX + DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").format(LocalDateTime.now())
    val file = checkNotNull(DocumentsContract.createDocument(resolver, folder, "application/json", name)) {
      "The backup folder is unavailable"
    }
    val count = try {
      export(file)
    } catch (error: Exception) {
      runCatching { DocumentsContract.deleteDocument(resolver, file) }
      throw error
    }
    val saved = resolver.query(
      DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId),
      arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
    )?.use { cursor ->
      buildList {
        while (cursor.moveToNext()) {
          val title = cursor.getString(1).orEmpty()
          if (title.startsWith(PREFIX)) add(title to cursor.getString(0))
        }
      }
    }.orEmpty()
    saved.sortedByDescending { it.first }.drop(KEPT).forEach { (_, id) ->
      runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id)) }
    }
    count
  }

  suspend fun restore(uri: Uri): Int = withContext(Dispatchers.IO) {
    mutex.withLock {
      check(role.held()) { "Set MsgBox as the default SMS app before restoring" }
      val backup = checkNotNull(context.contentResolver.openInputStream(uri)).use {
        format.decodeFromStream<InboxBackup>(it)
      }
      require(backup.schemaVersion == InboxBackup.VERSION) { "Unsupported backup version" }
      validate(backup)
      val known = hashMapOf<SmsIdentity, Long>()
      reader.batches(0) { batch, _ ->
        batch.forEach { known.putIfAbsent(SmsIdentity(it.address, it.date, it.body), it.id) }
      }
      val dedupe = RestoreIndex(known)
      val ids = mutableMapOf<Long, Long>()
      var inserted = 0
      for (sms in backup.messages) {
        ids[sms.id] = dedupe.resolve(sms) {
          val type = when (sms.type) {
            Sms.MESSAGE_TYPE_INBOX, Sms.MESSAGE_TYPE_SENT, Sms.MESSAGE_TYPE_DRAFT, Sms.MESSAGE_TYPE_FAILED -> sms.type
            else -> Sms.MESSAGE_TYPE_FAILED
          }
          val id = checkNotNull(writer.insert(
            ProviderSms(0, 0, sms.address, sms.body, sms.date, sms.dateSent, type, sms.read, null),
          )) { "The phone rejected an SMS restore" }
          inserted++
          id
        }
      }
      database.withTransaction {
        backup.overrides.forEach { rules.override(SenderOverride(it.sender, it.category)) }
        backup.blocked.forEach { rules.block(BlockedSender(it.sender, it.createdAt)) }
      }
      reminders.restore(backup.reminders.map {
        ReminderEntity(
          it.id, it.sourceMessageId?.let(ids::get), it.sourceAddress, it.sourceDate, it.type,
          it.title, it.details, it.due, it.notifyAt, it.secondNotifyAt, it.amountPaise, it.status,
        )
      })
      messages.sync(force = true)
      check(!messages.syncStatus.value.failed) { "SMS imported but indexing needs to be retried" }
      database.withTransaction {
        backup.messages.filter { it.starred }.mapNotNull { ids[it.id] }.distinct()
          .forEach { dao.starMessage(it, true) }
      }
      inserted
    }
  }

  private companion object {
    const val PREFIX = "msgbox-auto-"
    const val KEPT = 4
  }

  private fun validate(backup: InboxBackup) {
    require(backup.messages.map { it.id }.distinct().size == backup.messages.size)
    require(backup.overrides.all { it.sender.isNotBlank() && Category.entries.any { category -> category.name == it.category } })
    require(backup.blocked.all { it.sender.isNotBlank() })
    require(backup.reminders.all {
      it.id.isNotBlank() && it.status in setOf("ACTIVE", "DONE", "DISMISSED") &&
        ReminderKind.entries.any { kind -> kind.name == it.type }
    })
  }
}
