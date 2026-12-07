package com.inboxsorter.app.receivers

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.inboxsorter.app.App
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val parts = intent.data?.pathSegments ?: return
    val id = parts.getOrNull(0)?.toLongOrNull() ?: return
    val part = parts.getOrNull(1)?.toIntOrNull() ?: return
    val kind = parts.getOrNull(2) ?: return
    val success = resultCode == Activity.RESULT_OK
    val pending = goAsync()
    val container = (context.applicationContext as App).container
    container.scope.launch {
      try {
        container.sender.handleResult(id, part, kind, success)
        container.messages.refresh()
      } catch (_: RuntimeException) {
        container.messages.refresh()
      } finally {
        pending.finish()
      }
    }
  }
}
