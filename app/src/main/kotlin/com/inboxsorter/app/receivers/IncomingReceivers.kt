package com.inboxsorter.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import com.inboxsorter.app.App
import com.inboxsorter.app.data.repo.NotificationType
import com.inboxsorter.app.data.telephony.ProviderSms
import com.inboxsorter.app.domain.classify.Category
import kotlinx.coroutines.launch

class SmsDeliverReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Sms.Intents.SMS_DELIVER_ACTION) return
    val messages = Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
    val first = messages.firstOrNull() ?: return
    val address = first.originatingAddress.orEmpty()
    val body = messages.joinToString("") { it.messageBody.orEmpty() }
    val subscription = intent.getIntExtra("subscription", -1).takeIf { it >= 0 }
    val container = (context.applicationContext as App).container
    val pending = goAsync()
    container.scope.launch {
      try {
        val id = container.writer.insert(
          ProviderSms(0, 0, address, body, System.currentTimeMillis(), first.timestampMillis,
            Sms.MESSAGE_TYPE_INBOX, false, subscription),
        ) ?: return@launch
        container.messages.sync()
        val message = container.messages.find(id) ?: return@launch
        if (container.messages.isBlocked(message.normalizedAddress)) return@launch
        val title = container.contacts.find(address)?.name?.takeIf(String::isNotBlank)
          ?: container.messages.label(address).ifBlank { "Unknown sender" }
        val type = when {
          message.isOtp -> NotificationType.OTP
          message.category == Category.PROMOTION.name -> NotificationType.PROMOTIONS
          message.category == Category.TRANSACTION.name -> NotificationType.TRANSACTIONS
          else -> NotificationType.PERSONAL
        }
        container.notifier.message(message, title, container.settings.current().notifications.getValue(type))
      } catch (_: RuntimeException) {
        container.messages.refresh()
      } finally {
        pending.finish()
      }
    }
  }
}

class MmsWapPushReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) = Unit
}
