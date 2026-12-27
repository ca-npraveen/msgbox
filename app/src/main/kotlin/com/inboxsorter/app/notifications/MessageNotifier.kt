package com.inboxsorter.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import com.inboxsorter.app.MainActivity
import com.inboxsorter.app.R
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.receivers.NotificationActionReceiver
import java.util.concurrent.atomic.AtomicInteger

class MessageNotifier(private val context: Context) {
  private val manager = context.getSystemService(NotificationManager::class.java)
  private val fallbackId = AtomicInteger(SystemClock.elapsedRealtime().toInt())

  fun setup() {
    manager.createNotificationChannels(listOf(
      NotificationChannel("personal", "Personal", NotificationManager.IMPORTANCE_HIGH),
      NotificationChannel("transactions", "Transactions", NotificationManager.IMPORTANCE_DEFAULT),
      NotificationChannel("otp", "One-time passwords", NotificationManager.IMPORTANCE_HIGH),
      NotificationChannel("promotions", "Promotions", NotificationManager.IMPORTANCE_LOW),
      NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
      NotificationChannel("mms", "MMS", NotificationManager.IMPORTANCE_DEFAULT),
      NotificationChannel("sms_attention", "SMS that needs attention", NotificationManager.IMPORTANCE_HIGH),
    ))
  }

  /** [unread] is newest first. One notification is kept per sender and updated as messages arrive. */
  fun message(message: MessageEntity, unread: List<MessageEntity>, title: String) {
    if (!permitted()) return
    val key = message.normalizedAddress
    val code = message.otpCode
    if (code != null) {
      val text = "$title · ${message.body}"
      val notification = builder("otp", code, text, key)
        .setStyle(Notification.BigTextStyle().bigText(text))
        .setWhen(message.dateMillis).setShowWhen(true)
        .addAction(button("Copy", action(NotificationActionReceiver.COPY, key, message)))
        .addAction(button("Copy and delete", action(NotificationActionReceiver.COPY_DELETE, key, message)))
        .build()
      manager.notify("otp:$key", 0, notification)
      return
    }
    val channel = when (message.category) {
      Category.PROMOTION.name -> "promotions"
      Category.TRANSACTION.name -> "transactions"
      else -> "personal"
    }
    val person = Person.Builder().setName(title).setKey(key).build()
    val style = Notification.MessagingStyle(Person.Builder().setName("You").build())
    unread.ifEmpty { listOf(message) }.reversed().forEach { style.addMessage(it.body, it.dateMillis, person) }
    val builder = builder(channel, title, message.body, key).setStyle(style)
      .setCategory(Notification.CATEGORY_MESSAGE)
      .setWhen(message.dateMillis).setShowWhen(true)
    if (canReply(message.address)) {
      val input = RemoteInput.Builder(NotificationActionReceiver.REPLY_TEXT).setLabel("Reply by SMS").build()
      val reply = Notification.Action.Builder(null, "Reply", action(NotificationActionReceiver.REPLY, key, message, mutable = true))
        .addRemoteInput(input).build()
      builder.addAction(reply)
    }
    builder.addAction(button("Mark as read", action(NotificationActionReceiver.READ, key, message)))
    manager.notify("message:$key", 0, builder.build())
  }

  fun cancel(key: String) {
    manager.cancel("message:$key", 0)
    cancelOtp(key)
  }

  fun cancelOtp(key: String) = manager.cancel("otp:$key", 0)
  fun cancelReminder(id: String) = manager.cancel("reminder-$id", 0)

  fun cancelMessages() = manager.activeNotifications.forEach {
    val tag = it.tag.orEmpty()
    if (tag.startsWith("message:") || tag.startsWith("otp:")) manager.cancel(tag, it.id)
  }

  fun reminder(id: String, title: String, details: String, address: String?) {
    if (!permitted()) return
    val notification = builder("reminders", title, details, address)
      .setStyle(Notification.BigTextStyle().bigText(details))
      .addAction(button("Done", action(NotificationActionReceiver.REMINDER_DONE, id)))
      .addAction(button("Snooze 1 hour", action(NotificationActionReceiver.REMINDER_SNOOZE, id)))
      .build()
    manager.notify("reminder-$id", 0, notification)
  }

  fun unsupportedMms() {
    if (!permitted()) return
    attention("mms", "mms", 0, "You received a picture message (MMS)",
      "MsgBox can't show picture messages. To see it, make your previous SMS app the default for a moment.", null)
  }

  fun incomingSmsFallback(address: String, body: String) {
    if (!permitted()) return
    attention("sms_attention", "incoming-sms-fallback", fallbackId.getAndIncrement(),
      "SMS from ${address.ifBlank { "Unknown sender" }}", body, null)
  }

  fun replyFailed(key: String, title: String) {
    if (!permitted()) return
    attention("sms_attention", "message:$key", 0, "Reply not sent", "Tap to open $title and try again.", key)
  }

  fun scheduledFailed(id: Long, people: Int) {
    if (!permitted()) return
    val who = if (people == 1) "1 person" else "$people people"
    attention("sms_attention", "scheduled-$id", 0, "Scheduled SMS not sent",
      "It could not be sent to $who. Open MsgBox, then Scheduled messages.", null)
  }

  private fun attention(channel: String, tag: String, id: Int, title: String, text: String, key: String?) =
    manager.notify(tag, id, builder(channel, title, text, key).setStyle(Notification.BigTextStyle().bigText(text)).build())

  private fun canReply(address: String) = when (SenderHeaderParser.parse(address)) {
    is SenderHeader.PhoneNumber, is SenderHeader.ShortCode -> true
    else -> false
  }

  private fun button(label: String, intent: PendingIntent) = Notification.Action.Builder(null, label, intent).build()

  private fun action(name: String, key: String, message: MessageEntity? = null, mutable: Boolean = false): PendingIntent {
    val intent = Intent(context, NotificationActionReceiver::class.java).setAction(name)
      .setData(Uri.Builder().scheme("inbox-sorter").authority("action").appendPath(key).build())
      .putExtra(NotificationActionReceiver.KEY, key)
    if (message != null) {
      intent.putExtra(NotificationActionReceiver.ID, message.providerId)
        .putExtra(NotificationActionReceiver.ADDRESS, message.address)
        .putExtra(NotificationActionReceiver.SIM, message.subId ?: -1)
        .putExtra(NotificationActionReceiver.CODE, message.otpCode)
    }
    // Android writes the typed reply into the intent, so only that one may be mutable.
    val kind = if (!mutable) PendingIntent.FLAG_IMMUTABLE else if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    return PendingIntent.getBroadcast(context, 0, intent, kind or PendingIntent.FLAG_UPDATE_CURRENT)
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
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(0xFF005ACF.toInt())
      .setContentIntent(pending)
      .setAutoCancel(true)
  }

  private fun permitted() = Build.VERSION.SDK_INT < 33 ||
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
