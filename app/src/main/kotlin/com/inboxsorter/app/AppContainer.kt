package com.inboxsorter.app

import android.content.Context
import androidx.room.Room
import com.inboxsorter.app.data.db.AppDatabase
import com.inboxsorter.app.data.db.migrate1To2
import com.inboxsorter.app.data.repo.MessageRepository
import com.inboxsorter.app.data.repo.SettingsRepository
import com.inboxsorter.app.data.telephony.ContactsLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
  private val applicationContext = context.applicationContext
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  val settings by lazy { SettingsRepository(applicationContext) }
  val contacts by lazy { ContactsLookup(applicationContext) }
  val messages by lazy { MessageRepository(applicationContext, database, settings, scope) }

  val database: AppDatabase by lazy {
    Room.databaseBuilder(applicationContext, AppDatabase::class.java, "inbox-sorter.db")
      .addMigrations(migrate1To2)
      .build()
  }
}
