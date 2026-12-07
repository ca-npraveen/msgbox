package com.inboxsorter.app.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.inboxsorter.app.App
import com.inboxsorter.app.ui.compose.smsRecipient
import kotlinx.coroutines.launch

class HeadlessSmsSendService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val container = (application as App).container
    container.scope.launch {
      try {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
          val recipient = smsRecipient(intent.data)
          val body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
          if (recipient.isNotBlank() && body.isNotBlank()) container.sender.send(recipient, body, null)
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
