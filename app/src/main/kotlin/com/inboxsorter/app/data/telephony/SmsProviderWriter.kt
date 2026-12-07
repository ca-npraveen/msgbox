package com.inboxsorter.app.data.telephony

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.Telephony.Sms
import android.provider.Telephony.Threads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsProviderWriter(private val context: Context, private val role: SmsRole) {
  private val resolver = context.contentResolver

  suspend fun insert(message: ProviderSms): Long? = withContext(Dispatchers.IO) {
    check(role.held()) { "SMS role is required" }
    val values = ContentValues().apply {
      put(Sms.ADDRESS, message.address)
      put(Sms.BODY, message.body)
      put(Sms.DATE, message.date)
      put(Sms.DATE_SENT, message.dateSent)
      put(Sms.TYPE, message.type)
      put(Sms.READ, if (message.read) 1 else 0)
      put(Sms.SEEN, if (message.read) 1 else 0)
      message.subscriptionId?.let { put("sub_id", it) }
      if (message.address.isNotBlank()) {
        put(Sms.THREAD_ID, Threads.getOrCreateThreadId(context, message.address))
      }
    }
    val uri = if (message.type == Sms.MESSAGE_TYPE_INBOX) Sms.Inbox.CONTENT_URI else Sms.CONTENT_URI
    resolver.insert(uri, values)?.let(ContentUris::parseId)
  }

  suspend fun updateType(id: Long, type: Int) = withContext(Dispatchers.IO) {
    check(role.held()) { "SMS role is required" }
    val values = ContentValues().apply {
      put(Sms.TYPE, type)
      if (type == Sms.MESSAGE_TYPE_SENT) put(Sms.DATE_SENT, System.currentTimeMillis())
    }
    resolver.update(ContentUris.withAppendedId(Sms.CONTENT_URI, id), values, null, null)
  }

  suspend fun markRead(ids: List<Long>, read: Boolean) = withContext(Dispatchers.IO) {
    check(role.held()) { "SMS role is required" }
    val values = ContentValues().apply {
      put(Sms.READ, if (read) 1 else 0)
      put(Sms.SEEN, if (read) 1 else 0)
    }
    ids.chunked(500).forEach { batch ->
      resolver.update(Sms.CONTENT_URI, values, selection(batch), batch.map(Long::toString).toTypedArray())
    }
  }

  suspend fun delete(ids: List<Long>) = withContext(Dispatchers.IO) {
    check(role.held()) { "SMS role is required" }
    ids.chunked(500).forEach { batch ->
      resolver.delete(Sms.CONTENT_URI, selection(batch), batch.map(Long::toString).toTypedArray())
    }
  }

  private fun selection(ids: List<Long>) = "${Sms._ID} IN (${ids.joinToString(",") { "?" }})"
}
