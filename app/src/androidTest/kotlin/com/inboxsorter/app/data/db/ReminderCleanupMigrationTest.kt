package com.inboxsorter.app.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderCleanupMigrationTest {
  @Test fun dismissesOnlyOldAutomaticReminders() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
      .callback(object : SupportSQLiteOpenHelper.Callback(6) {
        override fun onCreate(db: SupportSQLiteDatabase) {
          db.execSQL("CREATE TABLE reminders (id TEXT PRIMARY KEY, type TEXT, dueAtMillis INTEGER, status TEXT)")
        }

        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
      })
      .build()
    val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
    try {
      val db = helper.writableDatabase
      val now = Instant.now()
      val old = now.minus(2, ChronoUnit.DAYS).toEpochMilli()
      val upcoming = now.plus(7, ChronoUnit.DAYS).toEpochMilli()
      db.execSQL("INSERT INTO reminders VALUES ('bill', 'BILL', ?, 'ACTIVE')", arrayOf<Any>(old))
      db.execSQL("INSERT INTO reminders VALUES ('train', 'TRAIN', ?, 'ACTIVE')", arrayOf<Any>(old))
      db.execSQL("INSERT INTO reminders VALUES ('flight', 'FLIGHT', ?, 'ACTIVE')", arrayOf<Any>(upcoming))
      db.execSQL("INSERT INTO reminders VALUES ('custom', 'CUSTOM', ?, 'ACTIVE')", arrayOf<Any>(old))

      migrate6To7.migrate(db)

      val statuses = db.query("SELECT id, status FROM reminders").use { cursor ->
        buildMap {
          while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
        }
      }
      assertEquals(
        mapOf("bill" to "DISMISSED", "train" to "DISMISSED", "flight" to "ACTIVE", "custom" to "ACTIVE"),
        statuses,
      )
    } finally {
      helper.close()
    }
  }
}
