package com.inboxsorter.app.ui.reminders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.data.db.ReminderEntity
import com.inboxsorter.app.data.repo.ReminderRepository
import com.inboxsorter.app.domain.reminders.ReminderKind
import com.inboxsorter.app.ui.finance.rupees
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.ScreenBar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RemindersUiState(val reminders: List<ReminderEntity> = emptyList(), val loaded: Boolean = false)

class ReminderViewModel(private val repository: ReminderRepository) : ViewModel() {
  val uiState = repository.visible.map { RemindersUiState(it, true) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RemindersUiState())
  fun add(title: String, due: Long) { viewModelScope.launch { repository.custom(title, "", due) } }
  fun done(id: String) { viewModelScope.launch { repository.done(id) } }
  fun snooze(id: String) { viewModelScope.launch { repository.snooze(id) } }
  fun delete(id: String) { viewModelScope.launch { repository.delete(id) } }
}

@Composable
fun RemindersScreen(model: ReminderViewModel, open: (String) -> Unit) {
  val state by model.uiState.collectAsStateWithLifecycle()
  var editing by remember { mutableStateOf(false) }
  var showDone by rememberSaveable { mutableStateOf(false) }
  val now = System.currentTimeMillis()
  val today = LocalDate.now()
  val grouped = state.reminders.groupBy {
    when {
      it.status == "DONE" -> "Done"
      it.dueAtMillis < now -> "Overdue"
      Instant.ofEpochMilli(it.dueAtMillis).atZone(ZoneId.systemDefault()).toLocalDate() == today -> "Today"
      else -> "Upcoming"
    }
  }
  val done = grouped["Done"].orEmpty()
  Column(Modifier.fillMaxSize()) {
    ScreenBar("Reminders") { IconButton(onClick = { editing = true }) { Icon(Icons.Outlined.Add, "Add reminder") } }
    if (state.loaded && state.reminders.isEmpty()) EmptyState(
      Icons.Outlined.Event, "Nothing coming up", "Bills, trips and bookings found in your SMS appear here. Tap + to add your own.",
    ) else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
      for (group in listOf("Overdue", "Today", "Upcoming")) {
        val rows = grouped[group].orEmpty()
        if (rows.isEmpty()) continue
        item(key = group) {
          Text(group, Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = MaterialTheme.typography.titleSmall,
            color = if (group == "Overdue") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        items(rows, key = { it.id }) { ReminderRow(it, open, model) }
      }
      if (done.isNotEmpty()) {
        item(key = "Done") {
          TextButton(onClick = { showDone = !showDone }, Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(if (showDone) "Hide done" else "Show done (${done.size})")
          }
        }
        if (showDone) items(done, key = { it.id }) { ReminderRow(it, open, model) }
      }
    }
  }
  if (editing) ReminderEditor(onClose = { editing = false }) { title, date ->
    model.add(title, date)
    editing = false
  }
}

@Composable
private fun ReminderRow(reminder: ReminderEntity, open: (String) -> Unit, model: ReminderViewModel) {
  val icon = when (reminder.type) {
    ReminderKind.BILL.name -> Icons.AutoMirrored.Outlined.ReceiptLong
    ReminderKind.TRAIN.name -> Icons.Outlined.Train
    ReminderKind.FLIGHT.name -> Icons.Outlined.Flight
    ReminderKind.BUS.name -> Icons.Outlined.DirectionsBus
    ReminderKind.MOVIE.name -> Icons.Outlined.Movie
    ReminderKind.BOOKING.name -> Icons.Outlined.EventAvailable
    else -> Icons.Outlined.Notifications
  }
  var menu by remember { mutableStateOf(false) }
  val done = reminder.status == "DONE"
  val due = Instant.ofEpochMilli(reminder.dueAtMillis).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern(if (reminder.type == ReminderKind.BILL.name) "EEE, d MMM" else "EEE, d MMM · h:mm a"))
  val source = reminder.sourceAddress
  Row(
    Modifier.fillMaxWidth().then(if (source != null) Modifier.clickable(onClickLabel = "Open message") { open(source) } else Modifier)
      .padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Icon(icon, null, Modifier.padding(top = 2.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.weight(1f)) {
      Text(reminder.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
      Text(due + reminder.amountPaise?.let { " · ${rupees(it)}" }.orEmpty(), style = MaterialTheme.typography.bodyMedium)
      if (reminder.details.isNotBlank()) Text(reminder.details, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!done) IconButton(onClick = { model.done(reminder.id) }) { Icon(Icons.Outlined.Check, "Mark done", tint = MaterialTheme.colorScheme.primary) }
    Box {
      IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Reminder menu") }
      DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
        if (!done) DropdownMenuItem(text = { Text("Remind me in 1 hour") }, onClick = { menu = false; model.snooze(reminder.id) })
        DropdownMenuItem(text = { Text("Delete reminder") }, onClick = { menu = false; model.delete(reminder.id) })
      }
    }
  }
}
