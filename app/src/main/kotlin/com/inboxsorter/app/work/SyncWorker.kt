package com.inboxsorter.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.inboxsorter.app.App

class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
  override suspend fun doWork(): Result {
    val messages = (applicationContext as App).container.messages
    messages.sync(force = inputData.getBoolean("force", false))
    return if (messages.syncStatus.value.failed) Result.failure() else Result.success()
  }
}
