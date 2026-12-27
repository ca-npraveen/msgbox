package com.inboxsorter.app.data.telephony

import android.content.ContentResolver
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.provider.Telephony.Sms

data class ProviderSms(
  val id: Long,
  val threadId: Long,
  val address: String,
  val body: String,
  val date: Long,
  val dateSent: Long,
  val type: Int,
  val read: Boolean,
  val subscriptionId: Int?,
)

data class ProviderState(val read: Boolean, val type: Int)

class SmsProviderReader(private val resolver: ContentResolver) {
  private val columns = arrayOf(
    Sms._ID, Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.DATE_SENT, Sms.TYPE, Sms.READ,
  )

  suspend fun batches(after: Long, consume: suspend (List<ProviderSms>, Int) -> Unit) {
    queryMessages("${Sms._ID} > ?", after, "${Sms._ID} ASC").use {
      val subscription = it.getColumnIndex("sub_id")
      val batch = ArrayList<ProviderSms>(BATCH_SIZE)
      while (it.moveToNext()) {
        val message = it.toMessage(subscription) ?: continue
        batch.add(message)
        if (batch.size == BATCH_SIZE) {
          consume(batch.toList(), it.count)
          batch.clear()
        }
      }
      if (batch.isNotEmpty()) consume(batch.toList(), it.count)
    }
  }

  fun find(id: Long): ProviderSms? = queryMessages("${Sms._ID} = ?", id, null).use {
    if (it.moveToFirst()) it.toMessage(it.getColumnIndex("sub_id")) else null
  }

  private fun queryMessages(selection: String, id: Long, order: String?): Cursor {
    fun query(projection: Array<String>) = resolver.query(
      Sms.CONTENT_URI, projection, selection, arrayOf(id.toString()), order,
    )
    val cursor = try {
      query(columns + "sub_id")
    } catch (_: IllegalArgumentException) {
      query(columns)
    } catch (_: SQLiteException) {
      query(columns)
    }
    return checkNotNull(cursor) { "SMS provider unavailable" }
  }

  private fun Cursor.toMessage(subscription: Int): ProviderSms? {
    val id = longAt(0) ?: return null
    return ProviderSms(
      id, longAt(1) ?: id, getString(2).orEmpty(), getString(3).orEmpty(),
      longAt(4) ?: 0, longAt(5) ?: 0, longAt(6)?.toInt() ?: Sms.MESSAGE_TYPE_ALL,
      longAt(7) == 1L, longAt(subscription)?.toInt()?.takeIf { it >= 0 },
    )
  }

  fun states(): Map<Long, ProviderState> {
    val cursor = checkNotNull(resolver.query(
      Sms.CONTENT_URI, arrayOf(Sms._ID, Sms.READ, Sms.TYPE), null, null, null,
    )) { "SMS provider unavailable" }
    return cursor.use {
      buildMap {
        while (it.moveToNext()) {
          val id = it.longAt(0) ?: continue
          put(id, ProviderState(it.longAt(1) == 1L, it.longAt(2)?.toInt() ?: Sms.MESSAGE_TYPE_ALL))
        }
      }
    }
  }

  private fun Cursor.longAt(index: Int): Long? = if (index < 0 || isNull(index)) null else getLong(index)

  companion object {
    const val BATCH_SIZE = 500
  }
}
