package com.inboxsorter.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.InboxTheme
import com.inboxsorter.app.data.repo.NotificationType
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer, financeLockError: Boolean, changeFinanceLock: (Boolean) -> Unit) {
  val blocked by container.messages.blocked.collectAsStateWithLifecycle(emptyList())
  val sync by container.messages.syncStatus.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  val defaultSms = rememberSmsRole(container)
  var busy by remember { mutableStateOf(false) }
  var result by remember { mutableStateOf<String?>(null) }
  var confirmRestore by remember { mutableStateOf(false) }
  val preferences by container.settings.config.collectAsStateWithLifecycle(AppSettings())
  var retention by remember { mutableStateOf<Boolean?>(null) }
  val grantPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
    container.messages.refresh()
  }
  fun runBackup(failure: String, action: suspend () -> String) {
    busy = true
    result = null
    scope.launch {
      try {
        result = action()
      } catch (_: IOException) {
        result = failure
      } catch (_: RuntimeException) {
        result = failure
      } finally {
        busy = false
      }
    }
  }
  val exportContract = remember {
    object : ActivityResultContracts.CreateDocument("application/json") {
      override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    }
  }
  val importContract = remember {
    object : ActivityResultContracts.OpenDocument() {
      override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    }
  }
  val exporter = rememberLauncherForActivityResult(exportContract) { uri ->
    if (uri != null) runBackup("Couldn’t save the backup. Check SMS access and the selected file.") {
      "Exported ${container.backup.export(uri)} messages"
    }
  }
  val importer = rememberLauncherForActivityResult(importContract) { uri ->
    if (uri != null) runBackup("Couldn’t finish the restore. Check the file and default SMS status, then retry.") {
      "Restored ${container.backup.restore(uri)} new messages"
    }
  }
  LazyColumn {
    item {
      Column(Modifier.padding(16.dp)) {
        Text("Theme")
        InboxTheme.entries.forEach { theme ->
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
              selected = preferences.theme == theme,
              onClick = { scope.launch { container.settings.setTheme(theme) } },
            )
            Text(theme.name.lowercase().replaceFirstChar(Char::uppercase))
          }
        }
        HorizontalDivider()
        Text("Notifications", Modifier.padding(top = 12.dp))
        NotificationType.entries.forEach { type ->
          SettingsToggle(type.label, preferences.notifications.getValue(type)) {
            scope.launch { container.settings.setNotification(type, it) }
          }
        }
        TextButton(onClick = {
          val needed = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.READ_CONTACTS)
            if (defaultSms) add(Manifest.permission.READ_PHONE_STATE)
          }
          grantPermissions.launch(needed.toTypedArray())
        }) { Text("Manage app permissions") }
        HorizontalDivider()
        Text("Privacy", Modifier.padding(top = 12.dp))
        SettingsToggle("Lock Finance", preferences.financeLock, changeFinanceLock)
        if (financeLockError) Text("Authentication did not complete. Set up a screen lock or biometrics and try again.")
        listOf(true to preferences.otpDays, false to preferences.promotionDays).forEach { (otp, days) ->
          val label = if (otp) "OTP auto-delete" else "Promotions auto-delete"
          TextButton(enabled = defaultSms || days > 0, onClick = { retention = otp }) {
            Text("$label · ${if (days > 0) "$days days" else "Off"}")
          }
        }
        HorizontalDivider()
        Button(enabled = !sync.active, onClick = container.messages::resort) { Text("Re-sort all messages") }
        if (sync.active) Text("Sorting messages…")
        HorizontalDivider()
        Text("Backup and restore", Modifier.padding(top = 12.dp))
        Text("The JSON file contains your SMS and reminder details.")
        TextButton(enabled = !busy, onClick = { exporter.launch("Inbox-Sorter-${LocalDate.now()}.json") }) { Text("Export backup") }
        TextButton(enabled = !busy && defaultSms, onClick = { confirmRestore = true }) { Text("Restore backup") }
        if (!defaultSms) Text("Set Inbox Sorter as the default SMS app to restore messages.")
        if (busy) Text("Working…")
        result?.let { Text(it) }
      }
      HorizontalDivider()
      Text("Blocked senders", Modifier.padding(16.dp))
      if (blocked.isEmpty()) Text("No blocked senders", Modifier.padding(horizontal = 16.dp))
    }
    items(blocked, key = { it.normalizedAddress }) { sender ->
      Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sender.normalizedAddress, Modifier.weight(1f))
        TextButton(onClick = { scope.launch { container.messages.unblock(sender.normalizedAddress) } }) {
          Text("Unblock")
        }
      }
    }
  }
  retention?.let { otp ->
    RetentionEditor(
      if (otp) "OTP messages" else "promotions",
      if (otp) preferences.otpDays else preferences.promotionDays, close = { retention = null },
    ) { days ->
      retention = null
      if (days == 0 || defaultSms) scope.launch { container.settings.setRetention(otp, days) }
    }
  }
  if (confirmRestore) AlertDialog(
    onDismissRequest = { confirmRestore = false },
    title = { Text("Restore messages?") },
    text = { Text("The backup will add missing messages to the phone’s SMS store and restore its sender rules, stars, and reminders.") },
    confirmButton = { TextButton(onClick = { confirmRestore = false; importer.launch(arrayOf("application/json", "text/plain")) }) { Text("Choose file") } },
    dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
  )
}

@Composable
private fun SettingsToggle(label: String, enabled: Boolean, change: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f))
    Switch(checked = enabled, onCheckedChange = change)
  }
}
