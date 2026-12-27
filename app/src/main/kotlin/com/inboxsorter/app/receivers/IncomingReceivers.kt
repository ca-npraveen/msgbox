package com.inboxsorter.app.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony.Sms
import com.inboxsorter.app.App
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.repo.NotificationType
import com.inboxsorter.app.data.telephony.ProviderSms
import com.inboxsorter.app.data.telephony.insertIncomingWithRetry
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
        val incoming = ProviderSms(
          0, 0, address, body, System.currentTimeMillis(), first.timestampMillis,
          Sms.MESSAGE_TYPE_INBOX, false, subscription,
        )
        val id = insertIncomingWithRetry { container.writer.insert(incoming) }
        if (id == null) {
          notifyFallback(container, address, body)
          return@launch
        }
        val message = withTimeoutOrNull(5_000) { container.messages.indexIncoming(id) }
        if (message == null) {
          notifyFallback(container, address, body)
          return@launch
        }
        if (container.messages.isBlocked(message.normalizedAddress)) return@launch
        val type = when {
          message.isOtp -> NotificationType.OTP
          message.category == Category.PROMOTION.name -> NotificationType.PROMOTIONS
          message.category == Category.TRANSACTION.name -> NotificationType.TRANSACTIONS
          else -> NotificationType.PERSONAL
        }
        if (!container.settings.current().notifications.getValue(type)) return@launch
        val title = container.contacts.find(address)?.name?.takeIf(String::isNotBlank)
          ?: container.messages.label(address).ifBlank { "Unknown sender" }
        container.notifier.message(message, container.messages.latestUnread(message.normalizedAddress), title)
      } catch (error: CancellationException) {
        throw error
      } catch (_: RuntimeException) {
        notifyFallback(container, address, body)
      } finally {
        try {
          container.messages.refresh()
        } finally {
          pending.finish()
        }
      }
    }
  }

  private suspend fun notifyFallback(container: AppContainer, address: String, body: String) {
    val key = SenderHeaderParser.parse(address).normalized
    val blocked = try {
      withTimeoutOrNull(750) { container.messages.isBlocked(key) } == true
    } catch (error: CancellationException) {
      throw error
    } catch (_: RuntimeException) {
      false
    }
    if (!blocked) {
      try {
        container.notifier.incomingSmsFallback(address, body)
      } catch (_: SecurityException) {
        // Android can revoke notification permission while this broadcast is in progress.
      }
    }
  }
}

class MmsWapPushReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Sms.Intents.WAP_PUSH_DELIVER_ACTION || intent.type != "application/vnd.wap.mms-message") return
    val container = (context.applicationContext as App).container
    val pending = goAsync()
    container.scope.launch {
      try {
        container.notifier.unsupportedMms()
      } finally {
        pending.finish()
      }
    }
  }
}
