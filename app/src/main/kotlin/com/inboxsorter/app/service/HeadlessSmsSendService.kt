package com.inboxsorter.app.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.inboxsorter.app.App
import com.inboxsorter.app.data.telephony.smsRecipients
import kotlinx.coroutines.launch

class HeadlessSmsSendService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val container = (application as App).container
    container.scope.launch {
      try {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
          val recipients = smsRecipients(intent.data)
          val body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
          if (body.isNotBlank()) recipients.forEach { container.sender.send(it, body, null) }
        }
      } catch (_: RuntimeException) {
        container.messages.refresh()
      } finally {
        stopSelfResult(startId)
      }
    }
    return START_NOT_STICKY
  }
}
