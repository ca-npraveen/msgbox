package com.inboxsorter.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.inboxsorter.app.ui.nav.InboxNavigation
import com.inboxsorter.app.ui.theme.AppFrame

class MainActivity : FragmentActivity() {
  private var openedAddress by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    if (savedInstanceState == null) openedAddress = intent.getStringExtra(OPEN_ADDRESS)
    setContent {
      AppFrame((application as App).container) { InboxNavigation(openedAddress) { openedAddress = null } }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    openedAddress = intent.getStringExtra(OPEN_ADDRESS)
  }

  companion object {
    const val OPEN_ADDRESS = "com.inboxsorter.app.OPEN_ADDRESS"
  }
}
