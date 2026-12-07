package com.inboxsorter.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inboxsorter.app.App
import java.util.concurrent.TimeUnit

class CleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result {
    val container = (applicationContext as App).container
    if (!container.role.held()) return Result.success()

    val settings = container.settings.current()
    if (settings.otpDays == 0 && settings.promotionDays == 0) return Result.success()
    val now = System.currentTimeMillis()
    val otpCutoff = settings.otpDays.takeIf { it > 0 }?.let { now - TimeUnit.DAYS.toMillis(it.toLong()) }
    val promotionCutoff = settings.promotionDays.takeIf { it > 0 }?.let { now - TimeUnit.DAYS.toMillis(it.toLong()) }
    return try {
      container.messages.sync()
      if (container.messages.syncStatus.value.failed) return Result.retry()
      val eligible = container.database.messages().cleanupCandidates(otpCutoff, promotionCutoff)
      if (container.settings.current().let { it.otpDays to it.promotionDays } == (settings.otpDays to settings.promotionDays)) {
        container.writer.delete(eligible)
        container.messages.refresh()
      }
      Result.success()
    } catch (_: SecurityException) {
      Result.success()
    } catch (_: android.database.SQLException) {
      Result.retry()
    } catch (_: IllegalStateException) {
      if (container.role.held()) Result.retry() else Result.success()
    }
  }

  companion object {
    private const val name = "sms-cleanup"
    fun schedule(context: Context, enabled: Boolean) {
      val work = WorkManager.getInstance(context)
      if (enabled) {
        work.enqueueUniquePeriodicWork(
          name, ExistingPeriodicWorkPolicy.KEEP,
          PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build(),
        )
      } else work.cancelUniqueWork(name)
    }
  }
}
