package com.inboxsorter.app

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.inboxsorter.app.ui.nav.InboxNavigation
import com.inboxsorter.app.ui.theme.InboxSorterTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.InboxTheme

class MainActivity : FragmentActivity() {
  private var openedAddress by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    if (savedInstanceState == null) openedAddress = intent.getStringExtra(OPEN_ADDRESS)
    setContent {
      val settings by (application as App).container.settings.config.collectAsStateWithLifecycle(AppSettings())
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
      InboxSorterTheme(dark) { InboxNavigation(openedAddress) { openedAddress = null } }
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
