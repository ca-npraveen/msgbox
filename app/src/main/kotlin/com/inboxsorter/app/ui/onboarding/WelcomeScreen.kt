package com.inboxsorter.app.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ui.theme.BrandMark

@Composable
fun rememberSmsRole(container: AppContainer): Boolean {
  var held by remember { mutableStateOf(container.role.held()) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { held = container.role.held() }
  return held
}

/** Asked once MsgBox is the default SMS app. Both are optional: notifications, and the names of dual SIMs. */
fun missingPermissions(context: Context): Array<String> = buildList {
  if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
  add(Manifest.permission.READ_CONTACTS)
  add(Manifest.permission.READ_PHONE_STATE)
}.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }.toTypedArray()

/** Shown whenever MsgBox is not the default SMS app. No SMS is read before this step. */
@Composable
fun WelcomeScreen(container: AppContainer) {
  val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
    container.messages.refresh()
  }
  val request = remember(container) { container.role.requestIntent() }
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
  ) {
    BrandMark(72)
    Text("Your SMS, sorted", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Column(Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
      Point(Icons.Outlined.Inbox, "Personal, transactions and promotions in separate tabs")
      Point(Icons.Outlined.Event, "Reminders for bills and trips, and your bank activity in one place")
      Point(Icons.Outlined.Lock, "Everything stays on this phone. MsgBox has no internet access and no ads")
    }
    if (request == null) Text("SMS is not available on this device.", textAlign = TextAlign.Center)
    else Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Button(onClick = { role.launch(request) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Set as default SMS app") }
      Text("MsgBox needs this to show, receive and send your SMS. You can switch back at any time in Android settings.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
  }
}

@Composable
private fun Point(icon: ImageVector, text: String) {
  Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
    Text(text, style = MaterialTheme.typography.bodyLarge)
  }
}
