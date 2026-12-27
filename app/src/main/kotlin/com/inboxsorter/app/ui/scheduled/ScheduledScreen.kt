package com.inboxsorter.app.ui.scheduled

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.data.db.ScheduledSms
import com.inboxsorter.app.ui.theme.ConfirmDialog
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.ScreenBar
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun ScheduledScreen(container: AppContainer, back: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val messages by container.scheduled.all.collectAsStateWithLifecycle(null)
  val contactChanges by container.contacts.changes.collectAsStateWithLifecycle()
  var exact by remember { mutableStateOf(container.scheduled.exact()) }
  var removing by remember { mutableStateOf<ScheduledSms?>(null) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { exact = container.scheduled.exact() }
  Column(Modifier.fillMaxSize()) {
    ScreenBar("Scheduled messages", back)
    val found = messages ?: return
    if (!exact && Build.VERSION.SDK_INT >= 31) Row(Modifier.fillMaxWidth().padding(20.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("Messages may go out a few minutes late.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      TextButton(onClick = {
        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null)))
      }) { Text("Send on time") }
    }
    if (found.isEmpty()) EmptyState(Icons.Outlined.Schedule, "Nothing scheduled", "Write a message, then tap the clock to send it later.")
    else LazyColumn {
      items(found, key = { it.id }) { message ->
        val names by produceState(message.recipients.replace(";", ", "), message.recipients, contactChanges) {
          value = message.recipients.split(';').map { container.contacts.find(it)?.name?.ifBlank { null } ?: it }.joinToString(", ")
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(names, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(message.body, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            val failed = message.status == ScheduledSms.FAILED
            Text(if (failed) "Not sent" else Instant.ofEpochMilli(message.sendAtMillis).atZone(ZoneId.systemDefault())
              .format(DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a")), style = MaterialTheme.typography.bodySmall,
              color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
          }
          if (message.status == ScheduledSms.FAILED) TextButton(onClick = {
            context.startActivity(Intent(context, ComposeActivity::class.java)
              .setData(Uri.fromParts("smsto", message.recipients, null)).putExtra("sms_body", message.body))
          }) { Text("Open") }
          IconButton(onClick = { removing = message }) { Icon(Icons.Outlined.Delete, "Delete scheduled message") }
        }
      }
    }
  }
  removing?.let { message ->
    ConfirmDialog("Delete scheduled message?", "It will not be sent.", "Delete", { removing = null }) {
      scope.launch { container.scheduled.cancel(message.id) }
    }
  }
}
