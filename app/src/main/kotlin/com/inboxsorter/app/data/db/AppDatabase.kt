package com.inboxsorter.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.inboxsorter.app.domain.reminders.AutoReminderAge
import java.time.Instant

@Database(entities = [MessageEntity::class, SendStatus::class, SenderOverride::class, BlockedSender::class, TransactionEntity::class, ReminderEntity::class, ScheduledSms::class], version = 8)
abstract class AppDatabase : RoomDatabase() {
  abstract fun messages(): MessageDao
  abstract fun sendStatus(): SendStatusDao
  abstract fun senderRules(): SenderRulesDao
  abstract fun transactions(): TransactionDao
  abstract fun reminders(): ReminderDao
  abstract fun scheduled(): ScheduledSmsDao
}

val migrate7To8 = object : Migration(7, 8) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("""
      CREATE TABLE scheduled_sms (
        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, recipients TEXT NOT NULL, body TEXT NOT NULL,
        subId INTEGER, sendAtMillis INTEGER NOT NULL, status TEXT NOT NULL
      )
    """.trimIndent())
  }
}

val migrate6To7 = object : Migration(6, 7) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL(
      "UPDATE reminders SET status = 'DISMISSED' WHERE type IN ('BILL', 'TRAIN', 'FLIGHT') AND dueAtMillis < ?",
      arrayOf<Any>(AutoReminderAge.cutoffMillis(Instant.now())),
    )
  }
}

val migrate5To6 = object : Migration(5, 6) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("""
      CREATE TABLE reminders (
        id TEXT NOT NULL PRIMARY KEY, sourceMessageId INTEGER, sourceAddress TEXT, sourceDateMillis INTEGER,
        type TEXT NOT NULL, title TEXT NOT NULL, details TEXT NOT NULL,
        dueAtMillis INTEGER NOT NULL, notifyAtMillis INTEGER NOT NULL, secondNotifyAtMillis INTEGER,
        amountPaise INTEGER, status TEXT NOT NULL
      )
    """.trimIndent())
  }
}

val migrate4To5 = object : Migration(4, 5) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("""
      CREATE TABLE transactions (
        messageId INTEGER NOT NULL PRIMARY KEY, accountKey TEXT NOT NULL, bankLabel TEXT NOT NULL,
        normalizedAddress TEXT NOT NULL, last4 TEXT, direction TEXT NOT NULL, amountPaise INTEGER NOT NULL,
        balancePaise INTEGER, counterparty TEXT, mode TEXT NOT NULL, dateMillis INTEGER NOT NULL,
        FOREIGN KEY(messageId) REFERENCES messages(providerId) ON UPDATE NO ACTION ON DELETE CASCADE
      )
    """.trimIndent())
    db.execSQL("CREATE INDEX index_transactions_accountKey_dateMillis ON transactions (accountKey, dateMillis)")
  }
}

val migrate3To4 = object : Migration(3, 4) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE sender_overrides (normalizedAddress TEXT NOT NULL PRIMARY KEY, category TEXT NOT NULL)")
    db.execSQL("CREATE TABLE blocked_senders (normalizedAddress TEXT NOT NULL PRIMARY KEY, createdAt INTEGER NOT NULL)")
  }
}

val migrate2To3 = object : Migration(2, 3) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("CREATE TABLE send_status (messageId INTEGER NOT NULL PRIMARY KEY, total INTEGER NOT NULL, sent TEXT NOT NULL, delivered TEXT NOT NULL, failed INTEGER NOT NULL)")
  }
}

val migrate1To2 = object : Migration(1, 2) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE messages ADD COLUMN dateSentMillis INTEGER NOT NULL DEFAULT 0")
    db.execSQL("CREATE INDEX index_messages_normalizedAddress_dateMillis ON messages (normalizedAddress, dateMillis)")
  }
}
