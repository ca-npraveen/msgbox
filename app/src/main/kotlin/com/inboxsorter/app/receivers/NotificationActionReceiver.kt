package com.inboxsorter.app.receivers

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import com.inboxsorter.app.App
import com.inboxsorter.app.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Handles the buttons on MsgBox notifications. */
class NotificationActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val action = intent.action ?: return
    val key = intent.getStringExtra(KEY).orEmpty()
    val container = (context.applicationContext as App).container
    if (action == COPY || action == COPY_DELETE) copyOtp(context, intent.getStringExtra(CODE) ?: return)
    val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(REPLY_TEXT)?.toString()
    val pending = goAsync()
    container.scope.launch {
      try {
        handle(container, action, key, intent, reply)
      } catch (error: CancellationException) {
        throw error
      } catch (_: RuntimeException) {
        if (action == REPLY) container.notifier.replyFailed(key, intent.getStringExtra(ADDRESS).orEmpty())
      } finally {
        try {
          container.messages.refresh()
        } finally {
          pending.finish()
        }
      }
    }
  }

  private suspend fun handle(container: AppContainer, action: String, key: String, intent: Intent, reply: String?) {
    when (action) {
      COPY -> {
        container.notifier.cancelOtp(key)
        container.writer.markRead(listOf(intent.getLongExtra(ID, -1)), true)
      }
      COPY_DELETE -> {
        container.notifier.cancelOtp(key)
        container.writer.delete(listOf(intent.getLongExtra(ID, -1)))
      }
      READ -> {
        container.notifier.cancel(key)
        container.messages.markConversation(key, true)
      }
      REPLY -> {
        val address = intent.getStringExtra(ADDRESS).orEmpty()
        val sim = intent.getIntExtra(SIM, -1).takeIf { it >= 0 }
        container.sender.send(address, checkNotNull(reply), sim)
        container.messages.markConversation(key, true)
        container.notifier.cancel(key)
      }
      REMINDER_DONE -> {
        container.notifier.cancelReminder(key)
        container.reminders.done(key)
      }
      REMINDER_SNOOZE -> {
        container.notifier.cancelReminder(key)
        container.reminders.snooze(key)
      }
    }
  }

  private fun copyOtp(context: Context, code: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(sensitiveClip(code))
    // Android 13 and later show their own confirmation.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
  }

  companion object {
    const val COPY = "com.inboxsorter.app.COPY"
    const val COPY_DELETE = "com.inboxsorter.app.COPY_DELETE"
    const val READ = "com.inboxsorter.app.READ"
    const val REPLY = "com.inboxsorter.app.REPLY"
    const val REMINDER_DONE = "com.inboxsorter.app.REMINDER_DONE"
    const val REMINDER_SNOOZE = "com.inboxsorter.app.REMINDER_SNOOZE"
    const val KEY = "key"
    const val CODE = "code"
    const val ID = "id"
    const val ADDRESS = "address"
    const val SIM = "sim"
    const val REPLY_TEXT = "reply"

    fun sensitiveClip(code: String): ClipData = ClipData.newPlainText("One-time password", code).apply {
      description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    }
  }
}
