package com.inboxsorter.app.ui.reminders

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.data.db.ReminderEntity
import com.inboxsorter.app.data.repo.ReminderRepository
import com.inboxsorter.app.domain.reminders.ReminderKind
import com.inboxsorter.app.ui.finance.rupees
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReminderViewModel(private val repository: ReminderRepository) : ViewModel() {
  val uiState = repository.visible.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  fun add(title: String, due: Long) { viewModelScope.launch { repository.custom(title, "Custom reminder", due) } }
  fun done(id: String) { viewModelScope.launch { repository.done(id) } }
  fun snooze(id: String) { viewModelScope.launch { repository.snooze(id) } }
  fun delete(id: String) { viewModelScope.launch { repository.delete(id) } }
  fun testNotification() {
    viewModelScope.launch {
      repository.custom("Test reminder", "Inbox Sorter reminder check", System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(2))
    }
  }
}

@Composable
fun RemindersScreen(model: ReminderViewModel, open: (String) -> Unit) {
  val reminders by model.uiState.collectAsStateWithLifecycle()
  var editing by remember { mutableStateOf(false) }
  val debug = (LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
  val now = System.currentTimeMillis()
  val today = LocalDate.now()
  val groups = listOf("Overdue", "Today", "Upcoming", "Done")
  val grouped = reminders.groupBy {
    when {
      it.status == "DONE" -> "Done"
      it.dueAtMillis < now -> "Overdue"
      Instant.ofEpochMilli(it.dueAtMillis).atZone(ZoneId.systemDefault()).toLocalDate() == today -> "Today"
      else -> "Upcoming"
    }
  }
  LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { editing = true }) { Text("+ Add reminder") }
        if (debug) TextButton(onClick = model::testNotification) { Text("Fire test reminder in 2 min") }
      }
      if (reminders.isEmpty()) Text("No reminders")
    }
    groups.forEach { group ->
      val rows = grouped[group].orEmpty()
      if (rows.isNotEmpty()) item { Text(group, style = MaterialTheme.typography.titleMedium) }
      items(rows, key = { it.id }) { reminder ->
        ReminderCard(reminder, open, { model.done(reminder.id) }, { model.snooze(reminder.id) }, { model.delete(reminder.id) })
      }
    }
  }
  if (editing) ReminderEditor(onClose = { editing = false }) { title, date ->
    model.add(title, date)
    editing = false
  }
}

@Composable
private fun ReminderCard(reminder: ReminderEntity, open: (String) -> Unit, done: () -> Unit, snooze: () -> Unit, delete: () -> Unit) {
  val icon = when (reminder.type) {
    ReminderKind.BILL.name -> Icons.Outlined.AccountBalanceWallet
    ReminderKind.TRAIN.name -> Icons.Outlined.Train
    ReminderKind.FLIGHT.name -> Icons.Outlined.Flight
    else -> Icons.Outlined.Event
  }
  val date = Instant.ofEpochMilli(reminder.dueAtMillis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("dd MMM uuuu, h:mm a"))
  Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null)
        Text(reminder.title, style = MaterialTheme.typography.titleMedium)
      }
      Text(date + reminder.amountPaise?.let { " · ${rupees(it)}" }.orEmpty())
      Text(reminder.details, maxLines = 2, overflow = TextOverflow.Ellipsis)
      reminder.sourceAddress?.let { address -> TextButton(onClick = { open(address) }) { Text("Open source SMS") } }
      Row {
        if (reminder.status != "DONE") {
          TextButton(onClick = done) { Text("Done") }
          TextButton(onClick = snooze) { Text("Snooze 1 h") }
        }
        TextButton(onClick = delete) { Text("Delete") }
      }
    }
  }
}
