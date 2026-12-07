package com.inboxsorter.app.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
  tableName = "transactions",
  foreignKeys = [ForeignKey(entity = MessageEntity::class, parentColumns = ["providerId"], childColumns = ["messageId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index("accountKey", "dateMillis")],
)
data class TransactionEntity(
  @PrimaryKey val messageId: Long,
  val accountKey: String,
  val bankLabel: String,
  val normalizedAddress: String,
  val last4: String?,
  val direction: String,
  val amountPaise: Long,
  val balancePaise: Long?,
  val counterparty: String?,
  val mode: String,
  val dateMillis: Long,
)

data class FinanceAccount(
  val accountKey: String,
  val bankLabel: String,
  val last4: String?,
  val balancePaise: Long?,
  val balanceDate: Long?,
)
data class MonthlyTotals(val spent: Long, val received: Long)

@Dao
interface TransactionDao {
  @Query("""
    SELECT latest.accountKey, latest.bankLabel, latest.last4, balance.balancePaise,
      balance.dateMillis AS balanceDate
    FROM transactions AS latest
    LEFT JOIN transactions balance ON balance.messageId = (
      SELECT messageId FROM transactions entry
      WHERE entry.accountKey = latest.accountKey AND entry.balancePaise IS NOT NULL
      ORDER BY dateMillis DESC, messageId DESC LIMIT 1
    )
    WHERE latest.normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
      AND latest.messageId = (
        SELECT messageId FROM transactions entry WHERE entry.accountKey = latest.accountKey
        ORDER BY dateMillis DESC, messageId DESC LIMIT 1
      )
    ORDER BY latest.dateMillis DESC
  """)
  fun accounts(): Flow<List<FinanceAccount>>

  @Query("""
    SELECT COALESCE(SUM(CASE WHEN direction = 'DEBIT' THEN amountPaise ELSE 0 END), 0) AS spent,
      COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amountPaise ELSE 0 END), 0) AS received
    FROM transactions WHERE dateMillis >= :start AND dateMillis < :end
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
  """)
  fun totals(start: Long, end: Long): Flow<MonthlyTotals>

  @Query("""
    SELECT * FROM transactions WHERE accountKey = :key
      AND normalizedAddress NOT IN (SELECT normalizedAddress FROM blocked_senders)
    ORDER BY dateMillis DESC, messageId DESC LIMIT :limit
  """)
  fun entries(key: String, limit: Int): Flow<List<TransactionEntity>>

  @Query("DELETE FROM transactions WHERE messageId IN (:ids)")
  suspend fun delete(ids: List<Long>)

  @Upsert
  suspend fun upsert(transactions: List<TransactionEntity>)
}
