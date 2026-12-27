package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sender_overrides")
data class SenderOverride(@PrimaryKey val normalizedAddress: String, val category: String)

@Entity(tableName = "blocked_senders")
data class BlockedSender(@PrimaryKey val normalizedAddress: String, val createdAt: Long)

@Dao
interface SenderRulesDao {
  @Query("SELECT * FROM sender_overrides")
  suspend fun overrides(): List<SenderOverride>

  @Query("SELECT category FROM sender_overrides WHERE normalizedAddress = :key")
  suspend fun categoryFor(key: String): String?

  @Query("SELECT * FROM blocked_senders ORDER BY createdAt DESC")
  fun blocked(): Flow<List<BlockedSender>>

  @Query("SELECT * FROM blocked_senders")
  suspend fun blockedOnce(): List<BlockedSender>

  @Query("SELECT EXISTS(SELECT 1 FROM blocked_senders WHERE normalizedAddress = :key)")
  suspend fun isBlocked(key: String): Boolean

  @Query("DELETE FROM blocked_senders WHERE normalizedAddress = :key")
  suspend fun unblock(key: String)

  @Upsert
  suspend fun override(rule: SenderOverride)

  @Upsert
  suspend fun block(sender: BlockedSender)
}
