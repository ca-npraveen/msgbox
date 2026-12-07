package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reminders")
data class ReminderEntity(
  @PrimaryKey val id: String,
  val sourceMessageId: Long?,
  val sourceAddress: String?,
  val sourceDateMillis: Long?,
  val type: String,
  val title: String,
  val details: String,
  val dueAtMillis: Long,
  val notifyAtMillis: Long,
  val secondNotifyAtMillis: Long?,
  val amountPaise: Long?,
  val status: String,
)

@Dao
interface ReminderDao {
  @Query("""
    SELECT * FROM reminders WHERE status <> 'DISMISSED'
      AND (sourceAddress IS NULL OR sourceAddress NOT IN (SELECT normalizedAddress FROM blocked_senders))
    ORDER BY dueAtMillis
  """)
  fun visible(): Flow<List<ReminderEntity>>

  @Query("SELECT * FROM reminders WHERE id = :id")
  suspend fun get(id: String): ReminderEntity?

  @Query("SELECT * FROM reminders")
  suspend fun all(): List<ReminderEntity>

  @Upsert
  suspend fun save(reminder: ReminderEntity)
}
