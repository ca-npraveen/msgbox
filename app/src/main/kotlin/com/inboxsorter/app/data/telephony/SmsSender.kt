package com.inboxsorter.app.data.telephony

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony.Sms
import android.telephony.PhoneNumberUtils
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import com.inboxsorter.app.data.db.SendStatus
import com.inboxsorter.app.data.db.SendStatusDao
import com.inboxsorter.app.receivers.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SmsSim(val id: Int, val label: String)

class SmsSender(
  private val context: Context,
  private val role: SmsRole,
  private val writer: SmsProviderWriter,
  private val status: SendStatusDao,
) {
  private val callbacks = Mutex()

  suspend fun sims(): List<SmsSim> = withContext(Dispatchers.IO) {
    if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return@withContext emptyList()
    try {
      context.getSystemService(SubscriptionManager::class.java)?.activeSubscriptionInfoList.orEmpty()
        .map { SmsSim(it.subscriptionId, it.displayName?.toString().orEmpty().ifBlank { "SIM ${it.simSlotIndex + 1}" }) }
    } catch (_: SecurityException) {
      emptyList()
    } catch (_: UnsupportedOperationException) {
      emptyList()
    }
  }

  suspend fun send(recipient: String, body: String, subscription: Int?) = withContext(Dispatchers.IO) {
    check(role.held() && context.checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
      "Set Inbox Sorter as the default SMS app to send"
    }
    require(PhoneNumberUtils.isGlobalPhoneNumber(recipient.trim()) && body.isNotBlank()) { "Enter a valid number and message" }
    val id = subscription ?: SubscriptionManager.getDefaultSmsSubscriptionId()
    val manager = manager(id)
    val parts = manager.divideMessage(body)
    require(parts.isNotEmpty()) { "Enter a message" }
    val messageId = checkNotNull(writer.insert(
      ProviderSms(0, 0, recipient.trim(), body, System.currentTimeMillis(), 0, Sms.MESSAGE_TYPE_OUTBOX, true,
        id.takeIf { it >= 0 }),
    )) { "Couldn’t save the outgoing SMS" }

    try {
      status.put(SendStatus(messageId, parts.size))
      val sent = ArrayList(parts.indices.map { pending(messageId, it, "sent") })
      val delivered = ArrayList(parts.indices.map { pending(messageId, it, "delivered") })
      manager.sendMultipartTextMessage(recipient.trim(), null, parts, sent, delivered)
    } catch (error: RuntimeException) {
      status.put(SendStatus(messageId, parts.size, failed = true))
      writer.updateType(messageId, Sms.MESSAGE_TYPE_FAILED)
      throw error
    }
  }

  suspend fun handleResult(id: Long, part: Int, kind: String, succeeded: Boolean) {
    callbacks.withLock {
      val current = status.find(id) ?: return
      if (current.failed || part !in 0 until current.total) return
      val updated = when {
        kind == "sent" && !succeeded -> current.copy(failed = true)
        kind == "sent" -> current.copy(sent = addPart(current.sent, part))
        kind == "delivered" && succeeded -> current.copy(delivered = addPart(current.delivered, part))
        else -> return
      }
      status.put(updated)
      if (role.held()) {
        if (updated.failed) writer.updateType(id, Sms.MESSAGE_TYPE_FAILED)
        else if (kind == "sent" && updated.sent.isNotEmpty() && updated.sent.split(',').size == updated.total && updated.sent != current.sent) {
          writer.updateType(id, Sms.MESSAGE_TYPE_SENT)
        }
      }
    }
  }

  @Suppress("DEPRECATION")
  private fun manager(subscription: Int): SmsManager =
    if (Build.VERSION.SDK_INT >= 31) {
      val manager = checkNotNull(context.getSystemService(SmsManager::class.java))
      if (subscription >= 0) manager.createForSubscriptionId(subscription) else manager
    } else if (subscription >= 0) SmsManager.getSmsManagerForSubscriptionId(subscription) else SmsManager.getDefault()

  private fun pending(id: Long, part: Int, kind: String): PendingIntent {
    val intent = Intent(context, SmsStatusReceiver::class.java)
      .setData(Uri.parse("inbox-sorter://sms-status/$id/$part/$kind"))
    return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  }

  private fun addPart(parts: String, part: Int) =
    (parts.split(',').mapNotNull(String::toIntOrNull).toSet() + part).sorted().joinToString(",")
}
