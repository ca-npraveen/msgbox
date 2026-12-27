package com.inboxsorter.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.inboxsorter.app.data.telephony.smsRecipients
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.ui.compose.NewMessageScreen
import com.inboxsorter.app.ui.onboarding.WelcomeScreen
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import com.inboxsorter.app.ui.theme.AppFrame

class ComposeActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val container = (application as App).container
    val recipients = smsRecipients(intent.data)
    val body = intent.getStringExtra("sms_body") ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
      ?: intent.data?.encodedSchemeSpecificPart?.substringAfter('?', "")?.split('&')
        ?.firstOrNull { it.startsWith("body=") }?.substringAfter('=')?.let(Uri::decode).orEmpty()
    enableEdgeToEdge()
    setContent {
      AppFrame(container) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          Box(Modifier.safeDrawingPadding()) {
            if (rememberSmsRole(container)) NewMessageScreen(container, recipients, body, ::finish, ::sent)
            else WelcomeScreen(container)
          }
        }
      }
    }
  }

  private fun sent(numbers: List<String>, scheduled: Boolean) {
    numbers.singleOrNull()?.takeUnless { scheduled }?.let {
      startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(MainActivity.OPEN_ADDRESS, SenderHeaderParser.parse(it).normalized))
    }
    finish()
  }
}
