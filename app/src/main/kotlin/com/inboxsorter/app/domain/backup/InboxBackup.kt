package com.inboxsorter.app.domain.backup

import kotlinx.serialization.Serializable

@Serializable
data class InboxBackup(
  val schemaVersion: Int,
  val messages: List<BackupSms>,
  val overrides: List<BackupOverride>,
  val blocked: List<BackupBlocked>,
  val reminders: List<BackupReminder>,
) {
  companion object { const val VERSION = 1 }
}

@Serializable
data class BackupSms(
  val id: Long,
  val address: String,
  val body: String,
  val date: Long,
  val dateSent: Long,
  val type: Int,
  val read: Boolean,
  val starred: Boolean,
) {
  fun key() = SmsIdentity(address, date, body)
}

@Serializable data class BackupOverride(val sender: String, val category: String)
@Serializable data class BackupBlocked(val sender: String, val createdAt: Long)

@Serializable
data class BackupReminder(
  val id: String,
  val sourceMessageId: Long?,
  val sourceAddress: String?,
  val sourceDate: Long?,
  val type: String,
  val title: String,
  val details: String,
  val due: Long,
  val notifyAt: Long,
  val secondNotifyAt: Long?,
  val amountPaise: Long?,
  val status: String,
)

data class SmsIdentity(val address: String, val date: Long, val body: String)

class RestoreIndex(private val known: MutableMap<SmsIdentity, Long>) {
  suspend fun resolve(message: BackupSms, insert: suspend () -> Long): Long {
    val key = message.key()
    return known[key] ?: insert().also { known[key] = it }
  }
}
