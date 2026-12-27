package com.inboxsorter.app.receivers

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.inboxsorter.app.App
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
    val container = (context.applicationContext as App).container
    val pending = goAsync()
    container.scope.launch {
      try {
        container.scheduled.fire(id)
        container.messages.refresh()
      } finally {
        pending.finish()
      }
    }
  }
}

/** Sets scheduled SMS alarms again after a restart, an update, or a change of clock or alarm permission. */
class RearmReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action !in handled) return
    val container = (context.applicationContext as App).container
    val pending = goAsync()
    container.scope.launch {
      try {
        container.scheduled.rearm()
      } finally {
        pending.finish()
      }
    }
  }

  private companion object {
    val handled = setOf(
      Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
      AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
    )
  }
}
