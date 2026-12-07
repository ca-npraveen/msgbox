package com.inboxsorter.app.ui.compose

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.telephony.SmsSim
import kotlinx.coroutines.launch

fun smsRecipient(uri: Uri?): String {
  if (uri?.scheme?.lowercase() !in setOf("sms", "smsto", "mms", "mmsto")) return ""
  return Uri.decode(uri?.encodedSchemeSpecificPart.orEmpty().substringBefore('?')).trim()
}

@Composable
fun MessageComposer(
  container: AppContainer,
  recipient: String?,
  initialBody: String = "",
  initialRecipient: String = "",
  onSent: () -> Unit = {},
) {
  var number by rememberSaveable(initialRecipient) { mutableStateOf(initialRecipient) }
  var body by rememberSaveable(initialBody) { mutableStateOf(initialBody) }
  var selected by rememberSaveable { mutableStateOf<Int?>(null) }
  var expanded by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val sims by produceState(emptyList<SmsSim>()) { value = container.sender.sims() }
  val target = recipient ?: number
  Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
    if (recipient == null) OutlinedTextField(
      number, { number = it }, Modifier.fillMaxWidth(), label = { Text("Phone number") },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true,
    )
    if (sims.size > 1) {
      TextButton(onClick = { expanded = true }) { Text(sims.firstOrNull { it.id == selected }?.label ?: "Choose SIM") }
      DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        sims.forEach { sim ->
          DropdownMenuItem(text = { Text(sim.label) }, onClick = { selected = sim.id; expanded = false })
        }
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      OutlinedTextField(
        body, { body = it }, Modifier.weight(1f), label = { Text("Message") }, maxLines = 5,
      )
      Button(
        modifier = Modifier.padding(start = 8.dp),
        enabled = !busy && body.isNotBlank() && target.isNotBlank() && (sims.size <= 1 || selected != null),
        onClick = {
          busy = true
          error = null
          scope.launch {
            try {
              container.sender.send(target, body, selected)
              body = ""
              container.messages.refresh()
              onSent()
            } catch (_: IllegalArgumentException) {
              error = "Enter a valid phone number and message"
            } catch (_: RuntimeException) {
              error = "Couldn’t send the SMS"
            } finally {
              busy = false
            }
          }
        },
      ) { Text("Send") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
  }
}
