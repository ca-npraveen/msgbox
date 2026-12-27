package com.inboxsorter.app.ui.reminders

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditor(
  initialTitle: String = "",
  heading: String = "Set reminder",
  askTitle: Boolean = true,
  action: String = "Save",
  note: String? = null,
  onClose: () -> Unit,
  save: (String, Long) -> Unit,
) {
  val start = remember { LocalDateTime.now().plusHours(1).withMinute(0) }
  var title by rememberSaveable { mutableStateOf(initialTitle) }
  var choosingDate by rememberSaveable { mutableStateOf(false) }
  var dayMillis by rememberSaveable { mutableStateOf(start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()) }
  val datePicker = rememberDatePickerState(initialSelectedDateMillis = dayMillis)
  val time = rememberTimePickerState(initialHour = start.hour, initialMinute = 0)
  val day = Instant.ofEpochMilli(dayMillis).atZone(ZoneOffset.UTC).toLocalDate()
  val due = day.atTime(time.hour, time.minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
  if (choosingDate) {
    DatePickerDialog(
      onDismissRequest = { choosingDate = false },
      confirmButton = {
        TextButton(onClick = {
          dayMillis = datePicker.selectedDateMillis ?: dayMillis
          choosingDate = false
        }) { Text("OK") }
      },
      dismissButton = { TextButton(onClick = { choosingDate = false }) { Text("Cancel") } },
    ) { DatePicker(datePicker) }
  } else {
    AlertDialog(
      onDismissRequest = onClose, title = { Text(heading) },
      text = {
        Column {
          if (askTitle) OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
          TextButton(onClick = { choosingDate = true }) { Text(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu"))) }
          TimeInput(time)
          if (due <= System.currentTimeMillis()) Text("Choose a future time", color = MaterialTheme.colorScheme.error)
          note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
      },
      confirmButton = {
        TextButton(
          enabled = (!askTitle || title.isNotBlank()) && due > System.currentTimeMillis(),
          onClick = { save(title.trim(), due) },
        ) { Text(action) }
      },
      dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
  }
}
