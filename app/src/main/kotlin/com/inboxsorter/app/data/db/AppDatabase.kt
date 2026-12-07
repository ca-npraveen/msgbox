package com.inboxsorter.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [MessageEntity::class], version = 2)
abstract class AppDatabase : RoomDatabase() {
  abstract fun messages(): MessageDao
}

val migrate1To2 = object : Migration(1, 2) {
  override fun migrate(db: SupportSQLiteDatabase) {
    db.execSQL("ALTER TABLE messages ADD COLUMN dateSentMillis INTEGER NOT NULL DEFAULT 0")
    db.execSQL("CREATE INDEX index_messages_normalizedAddress_dateMillis ON messages (normalizedAddress, dateMillis)")
  }
}
