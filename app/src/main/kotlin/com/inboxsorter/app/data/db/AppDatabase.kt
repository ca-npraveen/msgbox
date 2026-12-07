package com.inboxsorter.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [MessageEntity::class, SendStatus::class], version = 3)
abstract class AppDatabase : RoomDatabase() {
  abstract fun messages(): MessageDao
  abstract fun sendStatus(): SendStatusDao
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
