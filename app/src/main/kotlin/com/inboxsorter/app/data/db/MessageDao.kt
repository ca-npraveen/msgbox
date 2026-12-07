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
    ORDER BY dateMillis DESC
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

  @Query("SELECT * FROM messages WHERE normalizedAddress = :key AND :key NOT IN (SELECT normalizedAddress FROM blocked_senders) ORDER BY dateMillis DESC, providerId DESC LIMIT :limit")
  fun conversation(key: String, limit: Int): Flow<List<MessageEntity>>

  @Query("SELECT providerId FROM messages WHERE normalizedAddress = :key")
  suspend fun conversationIds(key: String): List<Long>

  @Query("UPDATE messages SET starred = :starred WHERE normalizedAddress = :key")
  suspend fun starConversation(key: String, starred: Boolean)

  @Query("UPDATE messages SET starred = :starred WHERE providerId = :id")
  suspend fun starMessage(id: Long, starred: Boolean)

  @Query("UPDATE messages SET category = :category WHERE normalizedAddress = :key")
  suspend fun setCategory(key: String, category: String)

  @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE parserVersion < :version)")
  suspend fun needsReparse(version: Int): Boolean

  @Query("SELECT * FROM messages WHERE providerId IN (:ids)")
  suspend fun find(ids: List<Long>): List<MessageEntity>

  @Query("SELECT providerId FROM messages ORDER BY providerId")
  suspend fun ids(): List<Long>

  @Query("DELETE FROM messages WHERE providerId IN (:ids)")
  suspend fun delete(ids: List<Long>)

  @Upsert
  suspend fun upsert(messages: List<MessageEntity>)
}
