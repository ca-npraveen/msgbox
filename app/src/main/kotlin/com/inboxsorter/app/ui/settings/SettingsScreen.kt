package com.inboxsorter.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer) {
  val blocked by container.messages.blocked.collectAsStateWithLifecycle(emptyList())
  val sync by container.messages.syncStatus.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  val defaultSms = rememberSmsRole(container)
  var busy by remember { mutableStateOf(false) }
  var result by remember { mutableStateOf<String?>(null) }
  var confirmRestore by remember { mutableStateOf(false) }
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
  val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
    if (uri != null) runBackup("Couldn’t save the backup. Check SMS access and the selected file.") {
      "Exported ${container.backup.export(uri)} messages"
    }
  }
  val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) runBackup("Couldn’t finish the restore. Check the file and default SMS status, then retry.") {
      "Restored ${container.backup.restore(uri)} new messages"
    }
  }
  LazyColumn {
    item {
      Column(Modifier.padding(16.dp)) {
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
  if (confirmRestore) AlertDialog(
    onDismissRequest = { confirmRestore = false },
    title = { Text("Restore messages?") },
    text = { Text("The backup will add missing messages to the phone’s SMS store and restore its sender rules, stars, and reminders.") },
    confirmButton = { TextButton(onClick = { confirmRestore = false; importer.launch(arrayOf("application/json", "text/plain")) }) { Text("Choose file") } },
    dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } },
  )
}
