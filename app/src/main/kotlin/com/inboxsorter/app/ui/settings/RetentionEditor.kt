package com.inboxsorter.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun RetentionEditor(label: String, currentDays: Int, close: () -> Unit, save: (Int) -> Unit) {
  var input by rememberSaveable { mutableStateOf(currentDays.takeIf { it > 0 }?.toString() ?: "30") }
  val days = input.toIntOrNull()
  AlertDialog(
    onDismissRequest = close,
    title = { Text("Auto-delete $label?") },
    text = {
      Column {
        Text("Inbox Sorter will permanently delete matching messages older than this many days. Starred messages are kept.")
        OutlinedTextField(
          input, { input = it.filter(Char::isDigit).take(3) },
          label = { Text("Days (1–365)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
      }
    },
    confirmButton = {
      TextButton(enabled = days != null && days in 1..365, onClick = { days?.let(save) }) { Text("Enable auto-delete") }
    },
    dismissButton = {
      TextButton(onClick = { if (currentDays > 0) save(0) else close() }) {
        Text(if (currentDays > 0) "Turn off" else "Cancel")
      }
    },
  )
}
