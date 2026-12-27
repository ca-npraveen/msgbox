package com.inboxsorter.app

import android.app.Application
import com.inboxsorter.app.work.BackupWorker
import com.inboxsorter.app.work.CleanupWorker
import kotlinx.coroutines.launch

class App : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.notifier.setup()
    container.scope.launch {
      val settings = container.settings.current()
      CleanupWorker.schedule(this@App, settings.cleans)
      BackupWorker.schedule(this@App, settings.backupFolder != null && settings.backupEveryDays > 0)
      container.scheduled.rearm()
    }
  }
}
