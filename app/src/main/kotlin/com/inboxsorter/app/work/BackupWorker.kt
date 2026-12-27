package com.inboxsorter.app.work

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inboxsorter.app.App
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result {
    val container = (applicationContext as App).container
    val settings = container.settings.current()
    val folder = settings.backupFolder ?: return Result.success()
    if (settings.backupEveryDays == 0 || !container.role.held()) return Result.success()
    // The job runs daily. An hour of slack stops a weekly backup from slipping to the eighth day.
    val due = settings.lastBackup + TimeUnit.DAYS.toMillis(settings.backupEveryDays.toLong()) - TimeUnit.HOURS.toMillis(1)
    if (System.currentTimeMillis() < due) return Result.success()
    val saved = try {
      container.backup.exportToFolder(Uri.parse(folder))
      true
    } catch (error: CancellationException) {
      throw error
    } catch (_: IOException) {
      false
    } catch (_: RuntimeException) {
      false
    }
    container.settings.backupFinished(saved)
    return Result.success()
  }

  companion object {
    private const val NAME = "sms-backup"
    fun schedule(context: Context, enabled: Boolean) {
      val work = WorkManager.getInstance(context)
      if (enabled) {
        work.enqueueUniquePeriodicWork(
          NAME, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build(),
        )
      } else work.cancelUniqueWork(NAME)
    }
  }
}
