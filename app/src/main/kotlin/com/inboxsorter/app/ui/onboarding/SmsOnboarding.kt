package com.inboxsorter.app.ui.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.inboxsorter.app.AppContainer

@Composable
fun rememberSmsRole(container: AppContainer): Boolean {
  var held by remember { mutableStateOf(container.role.held()) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { held = container.role.held() }
  return held
}

@Composable
fun SmsOnboarding(container: AppContainer) {
  val context = LocalContext.current
  val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
  val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
    if (container.role.held()) {
      val missing = buildList {
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
      }.filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
      if (missing.isNotEmpty()) permissions.launch(missing.toTypedArray())
      container.messages.refresh()
    }
  }
  val request = remember(container) { container.role.requestIntent() }
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
      Text(if (request == null) "SMS is unavailable on this device" else "Set as default SMS app to send and receive")
      if (request != null) Button(onClick = { role.launch(request) }) { Text("Set as default") }
    }
  }
}
