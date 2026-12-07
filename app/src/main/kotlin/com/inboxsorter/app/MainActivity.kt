package com.inboxsorter.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.inboxsorter.app.ui.nav.InboxNavigation
import com.inboxsorter.app.ui.theme.InboxSorterTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    setContent {
      InboxSorterTheme { InboxNavigation() }
    }
  }
}
