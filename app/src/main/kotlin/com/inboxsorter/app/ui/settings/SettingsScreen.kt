package com.inboxsorter.app.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.InboxTheme
import com.inboxsorter.app.data.repo.NotificationType
import com.inboxsorter.app.data.repo.Retention
import com.inboxsorter.app.data.repo.StartTab
import com.inboxsorter.app.data.repo.SwipeAction
import com.inboxsorter.app.ui.inbox.smsDate
import com.inboxsorter.app.ui.theme.ChoiceDialog
import com.inboxsorter.app.ui.theme.ConfirmDialog
import com.inboxsorter.app.ui.theme.ScreenBar
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val periods = listOf(0 to "Never", 3 to "After 3 days", 7 to "After 1 week", 30 to "After 1 month", 365 to "After 1 year")
private val schedules = listOf(0 to "Off", 1 to "Every day", 7 to "Every week", 30 to "Every month")

private sealed interface Ask {
  data object Theme : Ask
  data object Tab : Ask
  data class Swipe(val right: Boolean) : Ask
  data object Signature : Ask
  data class Clean(val kind: Retention) : Ask
  data class ConfirmClean(val kind: Retention, val days: Int) : Ask
  data object AutoBackup : Ask
  data object Restore : Ask
}

@Composable
fun SettingsScreen(
  container: AppContainer, lockError: String?, back: () -> Unit, openBlocked: () -> Unit, openAbout: () -> Unit, changeLock: (Boolean) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val settings by container.settings.config.collectAsStateWithLifecycle(AppSettings())
  val sync by container.messages.syncStatus.collectAsStateWithLifecycle()
  var ask by remember { mutableStateOf<Ask?>(null) }
  var busy by remember { mutableStateOf(false) }
  var result by remember { mutableStateOf<String?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  var pendingSchedule by remember { mutableIntStateOf(0) }

  fun save(action: suspend () -> Unit) {
    ask = null
    scope.launch {
      error = try {
        action()
        null
      } catch (_: IOException) {
        "Couldn’t save this setting."
      }
    }
  }
  fun backup(failure: String, action: suspend () -> String) {
    busy = true
    result = "Working…"
    scope.launch {
      result = try {
        action()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: IOException) {
        failure
      } catch (_: RuntimeException) {
        failure
      }
      busy = false
    }
  }
  val exporter = rememberLauncherForActivityResult(remember {
    object : ActivityResultContracts.CreateDocument("application/json") {
      override fun createIntent(context: Context, input: String) = super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    }
  }) { uri ->
    if (uri != null) backup("Couldn’t save the backup. Try another folder.") {
      val count = container.backup.export(uri)
      container.settings.backupFinished(true)
      "Saved $count messages"
    }
  }
  val importer = rememberLauncherForActivityResult(remember {
    object : ActivityResultContracts.OpenDocument() {
      override fun createIntent(context: Context, input: Array<String>) = super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    }
  }) { uri ->
    if (uri != null) backup("Couldn’t restore. Check that this is a MsgBox backup file.") { "Restored ${container.backup.restore(uri)} messages" }
  }
  val folderPicker = rememberLauncherForActivityResult(remember {
    object : ActivityResultContracts.OpenDocumentTree() {
      override fun createIntent(context: Context, input: Uri?) = super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
    }
  }) { uri ->
    // Saving the first copy straight away shows that the folder works.
    if (uri != null) backup("Couldn’t save to that folder. Choose another one.") {
      context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
      val count = container.backup.exportToFolder(uri)
      container.settings.setAutoBackup(uri.toString(), pendingSchedule)
      container.settings.backupFinished(true)
      "Saved $count messages"
    }
  }

  Column(Modifier.fillMaxSize()) {
    ScreenBar("Settings", back)
    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
      error?.let { item { Text(it, Modifier.padding(20.dp, 8.dp), color = MaterialTheme.colorScheme.error) } }
      heading("Display")
      row("Theme", settings.theme.label) { ask = Ask.Theme }
      row("First tab to show", settings.startTab.label) { ask = Ask.Tab }
      row("Swipe right", settings.swipeRight.label) { ask = Ask.Swipe(true) }
      row("Swipe left", settings.swipeLeft.label) { ask = Ask.Swipe(false) }

      heading("Notifications")
      NotificationType.entries.forEach { type ->
        toggle(type.label, null, settings.notifications.getValue(type)) { save { container.settings.setNotification(type, it) } }
      }
      row("Sound and vibration", "Opens Android settings") {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
      }

      heading("Messages")
      row("Signature", settings.signature.ifBlank { "None" }) { ask = Ask.Signature }
      row("Blocked", "Senders you have blocked", open = openBlocked)
      Retention.entries.forEach { kind ->
        val days = settings.retention.getValue(kind)
        row(kind.label, periods.firstOrNull { it.first == days }?.second ?: "After $days days") { ask = Ask.Clean(kind) }
      }
      row("Sort all messages again", if (sync.active) "Sorting…" else "Keeps the tabs you chose for senders", !sync.active) { container.messages.resort() }

      heading("Privacy")
      toggle("Lock Finance", lockError ?: "Ask for your fingerprint or screen lock", settings.financeLock, changeLock)

      heading("Backup on this phone")
      row("Back up now", result ?: when {
        settings.backupFailed -> "The last automatic backup failed. Choose the folder again"
        settings.lastBackup > 0 -> "Last backup: ${smsDate(settings.lastBackup)}"
        else -> "Saves all messages to a file. The file is not encrypted"
      }, !busy) { exporter.launch("msgbox-${LocalDate.now()}.json") }
      row("Automatic backup", schedules.firstOrNull { it.first == settings.backupEveryDays }?.second ?: "Off") { ask = Ask.AutoBackup }
      row("Restore a backup", "Adds missing messages back", !busy) { ask = Ask.Restore }

      heading("About")
      row("About MsgBox", "Privacy, licence and picture messages", open = openAbout)
    }
  }

  val close = { ask = null }
  when (val now = ask) {
    null -> Unit
    Ask.Theme -> ChoiceDialog("Theme", InboxTheme.entries.map { it to it.label }, settings.theme, close = close) { save { container.settings.setTheme(it) } }
    Ask.Tab -> ChoiceDialog("First tab to show", StartTab.entries.map { it to it.label }, settings.startTab, close = close) {
      save { container.settings.setStartTab(it) }
    }
    is Ask.Swipe -> ChoiceDialog(if (now.right) "Swipe right" else "Swipe left", SwipeAction.entries.map { it to it.label },
      if (now.right) settings.swipeRight else settings.swipeLeft, close = close) { save { container.settings.setSwipe(now.right, it) } }
    Ask.Signature -> TextEntryDialog("Signature", "Added to the end of each SMS", settings.signature, "Save", close, allowEmpty = true) {
      save { container.settings.setSignature(it) }
    }
    is Ask.Clean -> ChoiceDialog(now.kind.label, periods, settings.retention.getValue(now.kind), close = close) { days ->
      if (days == 0) save { container.settings.setRetention(now.kind, 0) } else ask = Ask.ConfirmClean(now.kind, days)
    }
    is Ask.ConfirmClean -> ConfirmDialog("${now.kind.label}?",
      "Once a day, MsgBox will permanently delete these messages from your phone ${periods.first { it.first == now.days }.second.lowercase()}. " +
        "Starred messages are always kept.", "Turn on", { if (ask == now) ask = null }) {
      save { container.settings.setRetention(now.kind, now.days) }
    }
    Ask.AutoBackup -> ChoiceDialog("Automatic backup", schedules, settings.backupEveryDays,
      "You choose a folder on this phone. The newest 4 files are kept. They are not encrypted.", close) { days ->
      if (days == 0) save { container.settings.setAutoBackup(null, 0) } else {
        ask = null
        pendingSchedule = days
        folderPicker.launch(null)
      }
    }
    Ask.Restore -> ConfirmDialog("Restore a backup?", "Missing messages, stars, blocked senders and reminders are added back. Nothing is removed.",
      "Choose file", { if (ask == now) ask = null }) { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
  }
}

private fun LazyListScope.heading(text: String) = item {
  Text(text, Modifier.padding(20.dp, 22.dp, 20.dp, 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

private fun LazyListScope.row(title: String, value: String, enabled: Boolean = true, open: () -> Unit) = item {
  Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = open).padding(20.dp, 10.dp)) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

private fun LazyListScope.toggle(title: String, value: String?, on: Boolean, change: (Boolean) -> Unit) = item {
  Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(20.dp, 6.dp).heightIn(min = 40.dp),
    verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    Switch(on, onCheckedChange = null)
  }
}
