package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class ThreadRow(
  val normalizedAddress: String,
  val address: String,
  val body: String,
  val dateMillis: Long,
  val unread: Int,
  val starred: Boolean,
)

data class IndexedSmsState(val providerId: Long, val read: Boolean, val type: Int)

@Dao
interface MessageDao {
  @Query("""
    SELECT normalizedAddress, address, body, MAX(dateMillis) AS dateMillis,
      SUM(CASE WHEN read = 0 AND type = 1 THEN 1 ELSE 0 END) AS unread,
      SUM(starred) > 0 AS starred
    FROM messages
    WHERE (:category = '' OR category = :category)
      AND (:starred = 0 OR starred = 1)
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
      AND (:search = '' OR instr(lower(body), lower(:search)) > 0 OR instr(lower(address), lower(:search)) > 0
        OR normalizedAddress IN (:contactMatches))
    GROUP BY normalizedAddress
    ORDER BY MAX(dateMillis) DESC, normalizedAddress
    LIMIT :limit
  """)
  fun threads(category: String, starred: Boolean, search: String, contactMatches: List<String>, limit: Int): Flow<List<ThreadRow>>

  @Query("""
    SELECT DISTINCT category FROM messages WHERE read = 0 AND type = 1
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
    UNION SELECT 'STARRED' WHERE EXISTS (
      SELECT 1 FROM messages WHERE starred = 1 AND read = 0 AND type = 1
        AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
    )
  """)
  fun unreadCategories(): Flow<List<String>>

  /** Includes blocked senders, so their messages can still be read from the Blocked screen. */
  @Query("SELECT * FROM messages WHERE normalizedAddress = :key ORDER BY dateMillis DESC, providerId DESC LIMIT :limit")
  fun conversation(key: String, limit: Int): Flow<List<MessageEntity>>

  @Query("SELECT providerId FROM messages WHERE normalizedAddress = :key")
  suspend fun conversationIds(key: String): List<Long>

  @Query("SELECT providerId FROM messages WHERE normalizedAddress = :key AND read = 0 AND type = 1")
  suspend fun unreadIds(key: String): List<Long>

  @Query("SELECT providerId FROM messages WHERE normalizedAddress = :key AND type = 1 ORDER BY dateMillis DESC, providerId DESC LIMIT 1")
  suspend fun latestIncomingId(key: String): Long?

  @Query("""
    SELECT providerId FROM messages WHERE read = 0 AND type = 1
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
  """)
  suspend fun allUnreadIds(): List<Long>

  @Query("""
    SELECT * FROM messages WHERE normalizedAddress = :key AND read = 0 AND type = 1 AND isOtp = 0
    ORDER BY dateMillis DESC, providerId DESC LIMIT :limit
  """)
  suspend fun latestUnread(key: String, limit: Int): List<MessageEntity>

  @Query("""
    SELECT * FROM messages WHERE category = 'PROMOTION' AND type = 1 AND dateMillis >= :since
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
    ORDER BY dateMillis DESC LIMIT 500
  """)
  fun promotions(since: Long): Flow<List<MessageEntity>>

  @Query("SELECT subId FROM messages WHERE normalizedAddress = :key AND subId IS NOT NULL ORDER BY dateMillis DESC LIMIT 1")
  suspend fun lastSim(key: String): Int?

  @Query("UPDATE messages SET starred = :starred WHERE normalizedAddress = :key")
  suspend fun starConversation(key: String, starred: Boolean)

  @Query("UPDATE messages SET starred = :starred WHERE providerId = :id")
  suspend fun starMessage(id: Long, starred: Boolean)

  @Query("UPDATE messages SET category = :category WHERE normalizedAddress = :key")
  suspend fun setCategory(key: String, category: String)

  @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE parserVersion < :version)")
  suspend fun needsReparse(version: Int): Boolean

  @Query("""
    SELECT providerId FROM messages WHERE starred = 0 AND type = 1 AND (
      (:otpCutoff IS NOT NULL AND isOtp = 1 AND dateMillis < :otpCutoff)
      OR (:promotionCutoff IS NOT NULL AND category = 'PROMOTION' AND isOtp = 0 AND dateMillis < :promotionCutoff)
      OR (:blockedCutoff IS NOT NULL AND dateMillis < :blockedCutoff
        AND normalizedAddress IN (SELECT normalizedAddress FROM blocked_senders))
    )
  """)
  suspend fun cleanupCandidates(otpCutoff: Long?, promotionCutoff: Long?, blockedCutoff: Long?): List<Long>

  @Query("SELECT * FROM messages WHERE providerId IN (:ids)")
  suspend fun find(ids: List<Long>): List<MessageEntity>

  @Query("SELECT providerId, read, type FROM messages")
  suspend fun states(): List<IndexedSmsState>

  @Query("UPDATE messages SET read = :read, type = :type WHERE providerId = :id")
  suspend fun updateState(id: Long, read: Boolean, type: Int)

  @Query("DELETE FROM messages WHERE providerId IN (:ids)")
  suspend fun delete(ids: List<Long>)

  @Upsert
  suspend fun upsert(messages: List<MessageEntity>)
}
