package com.inboxsorter.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.inboxsorter.app.ui.theme.BrandMark
import com.inboxsorter.app.ui.theme.ScreenBar

/** Holds the privacy policy inside the app, which Google Play requires. Keep it in step with PRIVACY.md. */
@Composable
fun AboutScreen(back: () -> Unit) {
  val context = LocalContext.current
  val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
  Column(Modifier.fillMaxSize()) {
    ScreenBar("About MsgBox", back)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BrandMark(48)
        Column {
          Text("MsgBox", style = MaterialTheme.typography.titleLarge)
          Text("Version $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Section("Privacy policy",
        "MsgBox reads your SMS and contact names only to show, sort and send your messages. It does this on your phone and only while it is your default SMS app.\n\n" +
          "MsgBox has no internet access, no accounts, no ads and no tracking. The developer never receives your data.\n\n" +
          "Your data leaves MsgBox only when you send an SMS, copy text, open a link, or save a backup. Backup files are not encrypted, so keep them somewhere safe.\n\n" +
          "To remove MsgBox’s own data, uninstall it. Your SMS stay in Android’s message store. Backup files stay until you delete them.")
      Section("Picture messages (MMS)",
        "MsgBox handles text messages only. If someone sends a picture message, you get a notice. To see it, make your previous SMS app the default for a moment.")
      Section("Open source", "MsgBox is free software under the GNU General Public License, version 3. You may use, study, share and change it. It comes with no warranty.\n\n" +
        "It uses AndroidX, Jetpack Compose and Kotlin libraries, licensed under Apache 2.0.")
    }
  }
}

@Composable
private fun Section(title: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
  Text(title, style = MaterialTheme.typography.titleMedium)
  Text(text, style = MaterialTheme.typography.bodyMedium)
}
