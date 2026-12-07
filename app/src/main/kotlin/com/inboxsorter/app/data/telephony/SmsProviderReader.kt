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
    val selection = "${Sms._ID} > ?"
    val args = arrayOf(after.toString())
    fun query(projection: Array<String>) = resolver.query(
      Sms.CONTENT_URI, projection, selection, args, "${Sms._ID} ASC",
    )
    val cursor = try {
      query(columns + "sub_id")
    } catch (_: IllegalArgumentException) {
      query(columns)
    } catch (_: SQLiteException) {
      query(columns)
    }
    checkNotNull(cursor) { "SMS provider unavailable" }
    cursor.use {
      val subscription = it.getColumnIndex("sub_id")
      val batch = ArrayList<ProviderSms>(BATCH_SIZE)
      while (it.moveToNext()) {
        val id = it.longAt(0) ?: continue
        batch.add(
          ProviderSms(
            id, it.longAt(1) ?: id, it.getString(2).orEmpty(), it.getString(3).orEmpty(),
            it.longAt(4) ?: 0, it.longAt(5) ?: 0, it.longAt(6)?.toInt() ?: Sms.MESSAGE_TYPE_ALL,
            it.longAt(7) == 1L, it.longAt(subscription)?.toInt()?.takeIf { value -> value >= 0 },
          ),
        )
        if (batch.size == BATCH_SIZE) {
          consume(batch.toList(), it.count)
          batch.clear()
        }
      }
      if (batch.isNotEmpty()) consume(batch.toList(), it.count)
    }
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
