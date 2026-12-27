package com.inboxsorter.app.data.repo

import android.content.Context
import android.provider.Telephony.Sms
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.data.db.ReminderDao
import com.inboxsorter.app.data.db.ReminderEntity
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.reminders.AutoReminderAge
import com.inboxsorter.app.domain.reminders.ReminderFinder
import com.inboxsorter.app.domain.reminders.ReminderKind
import com.inboxsorter.app.work.ReminderWorker
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ReminderRepository(context: Context, private val dao: ReminderDao) {
  private val work = WorkManager.getInstance(context)
  private val updates = Mutex()
  val visible = dao.visible()

  suspend fun index(messages: List<MessageEntity>, labels: Map<String, String>) = updates.withLock {
    val zone = ZoneId.systemDefault()
    val now = Instant.now()
    for (sms in messages) {
      if (sms.type != Sms.MESSAGE_TYPE_INBOX || sms.isOtp || sms.category != Category.TRANSACTION.name) continue
      val date = Instant.ofEpochMilli(sms.dateMillis).atZone(zone).toLocalDate()
      val parsed = ReminderFinder.find(
        sms.body, date, sms.normalizedAddress, labels[sms.normalizedAddress] ?: sms.normalizedAddress,
      ) ?: continue
      val id = "${parsed.kind}-${parsed.key}"
      val existing = dao.get(id)
      if (existing != null && (existing.sourceDateMillis ?: 0) >= sms.dateMillis) continue
      val due = AutoReminderAge.dueIfRecent(parsed, zone, now) ?: continue
      val dayBefore = parsed.date.minusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
      val dueMillis = due.toInstant().toEpochMilli()
      val second = if (parsed.kind == ReminderKind.BILL) dueMillis
        else parsed.time?.let { due.minusHours(3).toInstant().toEpochMilli() }
      val reminder = ReminderEntity(
        id, sms.providerId, sms.normalizedAddress, sms.dateMillis, parsed.kind.name,
        parsed.title, sms.body, dueMillis, dayBefore, second, parsed.amountPaise, "ACTIVE",
      )
      save(reminder)
    }
  }

  suspend fun custom(title: String, details: String, due: Long, source: MessageEntity? = null) = updates.withLock {
    save(ReminderEntity(
      UUID.randomUUID().toString(), source?.providerId, source?.normalizedAddress, source?.dateMillis,
      ReminderKind.CUSTOM.name, title, details, due, due, null, null, "ACTIVE",
    ))
  }

  suspend fun done(id: String) = change(id) { it.copy(status = "DONE") }
  suspend fun delete(id: String) = change(id) { it.copy(status = "DISMISSED") }
  suspend fun snooze(id: String) = change(id) {
    it.copy(notifyAtMillis = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1), secondNotifyAtMillis = null)
  }

  suspend fun restore(reminders: List<ReminderEntity>) = updates.withLock {
    val cutoff = AutoReminderAge.cutoffMillis(Instant.now())
    reminders.forEach { reminder ->
      if (dao.get(reminder.id) == null) {
        val expired = reminder.type != ReminderKind.CUSTOM.name && reminder.dueAtMillis < cutoff
        save(if (expired) reminder.copy(status = "DISMISSED") else reminder)
      }
    }
  }

  private suspend fun change(id: String, update: (ReminderEntity) -> ReminderEntity) = updates.withLock {
    dao.get(id)?.let { save(update(it)) }
  }

  private suspend fun save(reminder: ReminderEntity) {
    dao.save(reminder)
    val name = "reminder-${reminder.id}"
    val now = System.currentTimeMillis()
    val dates = listOfNotNull(reminder.notifyAtMillis, reminder.secondNotifyAtMillis)
      .distinct().filter { reminder.status == "ACTIVE" && it > now }
    if (dates.isEmpty()) {
      work.cancelUniqueWork(name)
    } else {
      val requests = dates.map { date ->
        OneTimeWorkRequestBuilder<ReminderWorker>()
          .setInitialDelay(date - now, TimeUnit.MILLISECONDS)
          .setInputData(workDataOf("id" to reminder.id, "scheduled" to date))
          .build()
      }
      work.enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, requests)
    }
  }
}
