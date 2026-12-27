package com.inboxsorter.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inboxsorter.app.App
import com.inboxsorter.app.data.repo.Retention
import java.util.concurrent.TimeUnit

class CleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result {
    val container = (applicationContext as App).container
    if (!container.role.held()) return Result.success()

    val settings = container.settings.current()
    if (!settings.cleans) return Result.success()
    val now = System.currentTimeMillis()
    fun cutoff(kind: Retention) = settings.retention.getValue(kind).takeIf { it > 0 }
      ?.let { now - TimeUnit.DAYS.toMillis(it.toLong()) }
    return try {
      container.messages.sync()
      if (container.messages.syncStatus.value.failed) return Result.retry()
      val eligible = container.database.messages().cleanupCandidates(
        cutoff(Retention.OTP), cutoff(Retention.PROMOTIONS), cutoff(Retention.BLOCKED),
      )
      if (eligible.isNotEmpty() && container.settings.current().retention == settings.retention) {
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
