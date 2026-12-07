package com.inboxsorter.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inboxsorter.app.App
import com.inboxsorter.app.data.repo.NotificationType

class ReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result {
    val container = (applicationContext as App).container
    val id = inputData.getString("id") ?: return Result.failure()
    val scheduled = inputData.getLong("scheduled", 0)
    val reminder = container.database.reminders().get(id) ?: return Result.success()
    if (reminder.status != "ACTIVE" ||
      scheduled != reminder.notifyAtMillis && scheduled != reminder.secondNotifyAtMillis
    ) return Result.success()
    if (reminder.sourceAddress?.let { container.messages.isBlocked(it) } == true) return Result.success()
    if (!container.settings.current().notifications.getValue(NotificationType.REMINDERS)) return Result.success()
    container.notifier.reminder(id, reminder.title, reminder.details, reminder.sourceAddress)
    return Result.success()
  }
}
