package com.inboxsorter.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PersistableBundle
import com.inboxsorter.app.MainActivity
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.domain.classify.Category

class MessageNotifier(private val context: Context) {
  private val manager = context.getSystemService(NotificationManager::class.java)

  fun setup() {
    manager.createNotificationChannels(listOf(
      NotificationChannel("personal", "Personal", NotificationManager.IMPORTANCE_DEFAULT),
      NotificationChannel("transactions", "Transactions", NotificationManager.IMPORTANCE_DEFAULT),
      NotificationChannel("otp", "One-time passwords", NotificationManager.IMPORTANCE_HIGH),
      NotificationChannel("promotions", "Promotions", NotificationManager.IMPORTANCE_LOW),
      NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
    ))
  }

  fun message(message: MessageEntity, title: String, enabled: Boolean) {
    if (!enabled || !permitted()) return
    val channel = when {
      message.isOtp -> "otp"
      message.category == Category.PROMOTION.name -> "promotions"
      message.category == Category.TRANSACTION.name -> "transactions"
      else -> "personal"
    }
    val builder = builder(channel, title, message.otpCode?.let { "Code: $it" } ?: message.body, message.normalizedAddress)
    message.otpCode?.let { code ->
      val copy = Intent(context, CopyOtpReceiver::class.java)
        .setData(Uri.parse("inbox-sorter://copy/${message.providerId}"))
        .putExtra("code", code)
      val action = PendingIntent.getBroadcast(context, 0, copy, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      builder.addAction(Notification.Action.Builder(null, "Copy", action).build())
    }
    manager.notify("message", message.providerId.hashCode(), builder.build())
  }

  fun reminder(id: String, title: String, details: String, address: String?) {
    if (!permitted()) return
    manager.notify("reminder-$id", 0, builder("reminders", title, details, address).build())
  }

  private fun builder(channel: String, title: String, body: String, address: String?): Notification.Builder {
    val open = Intent(context, MainActivity::class.java)
      .setData(Uri.Builder().scheme("inbox-sorter").authority("open").appendPath(address.orEmpty()).build())
      .putExtra(MainActivity.OPEN_ADDRESS, address)
    val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    return Notification.Builder(context, channel)
      .setContentTitle(title)
      .setContentText(body)
      .setVisibility(Notification.VISIBILITY_PRIVATE)
      .setSmallIcon(android.R.drawable.sym_action_chat)
      .setContentIntent(pending)
      .setAutoCancel(true)
  }

  private fun permitted() = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
    PackageManager.PERMISSION_GRANTED || android.os.Build.VERSION.SDK_INT < 33
}

class CopyOtpReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val code = intent.getStringExtra("code") ?: return
    val clip = ClipData.newPlainText("One-time password", code)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
  }
}
