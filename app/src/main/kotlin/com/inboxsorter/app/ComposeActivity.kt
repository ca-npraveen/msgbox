package com.inboxsorter.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.InboxTheme
import com.inboxsorter.app.ui.compose.MessageComposer
import com.inboxsorter.app.ui.compose.smsRecipient
import com.inboxsorter.app.ui.onboarding.SmsOnboarding
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import com.inboxsorter.app.ui.theme.InboxSorterTheme

class ComposeActivity : ComponentActivity() {
  @OptIn(ExperimentalMaterial3Api::class)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val container = (application as App).container
    val recipient = smsRecipient(intent.data)
    val body = intent.getStringExtra("sms_body") ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
      ?: intent.data?.encodedSchemeSpecificPart?.substringAfter('?', "")?.split('&')
        ?.firstOrNull { it.startsWith("body=") }?.substringAfter('=')?.let(Uri::decode).orEmpty()
    enableEdgeToEdge()
    setContent {
      val settings by container.settings.config.collectAsStateWithLifecycle(AppSettings())
      val dark = when (settings.theme) {
        InboxTheme.SYSTEM -> isSystemInDarkTheme()
        InboxTheme.DARK -> true
        InboxTheme.LIGHT -> false
      }
      SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
          isAppearanceLightStatusBars = !dark
          isAppearanceLightNavigationBars = !dark
        }
      }
      InboxSorterTheme(dark) {
        Scaffold(topBar = { TopAppBar(title = { Text("New message") }, navigationIcon = {
          TextButton(onClick = ::finish) { Text("Back") }
        }) }) { padding ->
          Column(androidx.compose.ui.Modifier.fillMaxSize().padding(padding)) {
            if (rememberSmsRole(container)) MessageComposer(container, null, body, recipient, ::finish)
            else SmsOnboarding(container)
          }
        }
      }
    }
  }
}
