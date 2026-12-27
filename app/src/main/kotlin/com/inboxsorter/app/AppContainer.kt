package com.inboxsorter.app

import android.content.Context
import androidx.room.Room
import com.inboxsorter.app.data.db.AppDatabase
import com.inboxsorter.app.data.db.migrate1To2
import com.inboxsorter.app.data.db.migrate2To3
import com.inboxsorter.app.data.db.migrate3To4
import com.inboxsorter.app.data.db.migrate4To5
import com.inboxsorter.app.data.db.migrate5To6
import com.inboxsorter.app.data.db.migrate6To7
import com.inboxsorter.app.data.db.migrate7To8
import com.inboxsorter.app.data.repo.FinanceRepository
import com.inboxsorter.app.data.repo.ReminderRepository
import com.inboxsorter.app.data.repo.BackupRepository
import com.inboxsorter.app.data.repo.MessageRepository
import com.inboxsorter.app.data.repo.OfferRepository
import com.inboxsorter.app.data.repo.ScheduledSmsRepository
import com.inboxsorter.app.data.repo.SettingsRepository
import com.inboxsorter.app.data.telephony.ContactsLookup
import com.inboxsorter.app.data.telephony.SmsProviderWriter
import com.inboxsorter.app.data.telephony.SmsRole
import com.inboxsorter.app.data.telephony.SmsSender
import com.inboxsorter.app.notifications.MessageNotifier
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(context: Context) {
  private val applicationContext = context.applicationContext
  val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
    // Only the error type is logged. Its message could contain SMS text.
    Log.e("MsgBox", "Background task failed: ${error.javaClass.name}")
  })
  val settings by lazy { SettingsRepository(applicationContext) }
  val contacts by lazy { ContactsLookup(applicationContext) }
  val finance by lazy { FinanceRepository(database.transactions()) }
  val reminders by lazy { ReminderRepository(applicationContext, database.reminders()) }
  val messages by lazy { MessageRepository(applicationContext, database, settings, finance, reminders, role, writer, scope) }
  val role by lazy { SmsRole(applicationContext) }
  val writer by lazy { SmsProviderWriter(applicationContext, role) }
  val sender by lazy { SmsSender(applicationContext, role, writer, database.sendStatus()) }
  val notifier by lazy { MessageNotifier(applicationContext) }
  val scheduled by lazy { ScheduledSmsRepository(applicationContext, database.scheduled(), sender, notifier) }
  val offers by lazy { OfferRepository(database.messages(), messages::label) }
  val backup by lazy { BackupRepository(applicationContext, database, messages, reminders, writer, role) }

  val database: AppDatabase by lazy {
    Room.databaseBuilder(applicationContext, AppDatabase::class.java, "inbox-sorter.db")
      .addMigrations(migrate1To2, migrate2To3, migrate3To4, migrate4To5, migrate5To6, migrate6To7, migrate7To8)
      .build()
  }
}
