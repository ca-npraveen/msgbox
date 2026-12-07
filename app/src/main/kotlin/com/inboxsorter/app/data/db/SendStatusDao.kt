package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "send_status")
data class SendStatus(
  @PrimaryKey val messageId: Long,
  val total: Int,
  val sent: String = "",
  val delivered: String = "",
  val failed: Boolean = false,
)

@Dao
interface SendStatusDao {
  @Query("SELECT * FROM send_status WHERE messageId = :id")
  suspend fun find(id: Long): SendStatus?

  @Query("SELECT * FROM send_status WHERE messageId IN (SELECT providerId FROM messages WHERE normalizedAddress = :key)")
  fun conversation(key: String): Flow<List<SendStatus>>

  @Upsert
  suspend fun put(status: SendStatus)
}
