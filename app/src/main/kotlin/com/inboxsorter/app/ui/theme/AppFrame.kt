package com.inboxsorter.app.ui.theme

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.InboxTheme

/** Applies the chosen theme to the app and its system bars. */
@Composable
fun AppFrame(container: AppContainer, content: @Composable () -> Unit) {
  val settings by container.settings.config.collectAsStateWithLifecycle(AppSettings())
  val window = LocalActivity.current?.window
  val dark = when (settings.theme) {
    InboxTheme.SYSTEM -> isSystemInDarkTheme()
    InboxTheme.DARK -> true
    InboxTheme.LIGHT -> false
  }
  SideEffect {
    window?.let {
      WindowCompat.getInsetsController(it, it.decorView).apply {
        isAppearanceLightStatusBars = !dark
        isAppearanceLightNavigationBars = !dark
      }
    }
  }
  InboxSorterTheme(dark, content)
}
