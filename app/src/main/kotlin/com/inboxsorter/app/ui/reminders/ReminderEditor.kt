package com.inboxsorter.app.ui.reminders

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditor(
  initialTitle: String = "",
  onClose: () -> Unit,
  save: (String, Long) -> Unit,
) {
  var title by rememberSaveable { mutableStateOf(initialTitle) }
  var choosingDate by rememberSaveable { mutableStateOf(false) }
  var dayMillis by rememberSaveable { mutableStateOf(LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()) }
  val datePicker = rememberDatePickerState(initialSelectedDateMillis = dayMillis)
  val time = rememberTimePickerState(initialHour = LocalTime.now().hour, initialMinute = LocalTime.now().minute)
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
    ) { DatePicker(datePicker) }
  } else {
    AlertDialog(
      onDismissRequest = onClose, title = { Text("Set reminder") },
      text = {
        Column {
          OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true)
          TextButton(onClick = { choosingDate = true }) { Text("Date: $day") }
          TimeInput(time)
          if (due <= System.currentTimeMillis()) Text("Choose a future time")
        }
      },
      confirmButton = {
        TextButton(
          enabled = title.isNotBlank() && due > System.currentTimeMillis(),
          onClick = { save(title.trim(), due) },
        ) { Text("Save") }
      },
      dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
  }
}
