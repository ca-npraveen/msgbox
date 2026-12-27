package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scheduled_sms")
data class ScheduledSms(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  /** Numbers separated by ';'. Each person gets their own SMS. */
  val recipients: String,
  val body: String,
  val subId: Int?,
  val sendAtMillis: Long,
  val status: String = PENDING,
) {
  companion object {
    const val PENDING = "PENDING"
    const val SENDING = "SENDING"
    const val FAILED = "FAILED"
  }
}

@Dao
interface ScheduledSmsDao {
  @Query("SELECT * FROM scheduled_sms ORDER BY sendAtMillis")
  fun all(): Flow<List<ScheduledSms>>

  @Query("SELECT * FROM scheduled_sms WHERE status = 'PENDING'")
  suspend fun pending(): List<ScheduledSms>

  @Query("SELECT * FROM scheduled_sms WHERE id = :id")
  suspend fun find(id: Long): ScheduledSms?

  @Insert
  suspend fun add(message: ScheduledSms): Long

  @Query("UPDATE scheduled_sms SET status = :status, recipients = :recipients WHERE id = :id")
  suspend fun update(id: Long, status: String, recipients: String)

  @Query("UPDATE scheduled_sms SET status = 'FAILED' WHERE status = 'SENDING'")
  suspend fun failInterrupted()

  @Query("DELETE FROM scheduled_sms WHERE id = :id")
  suspend fun delete(id: Long)
}
