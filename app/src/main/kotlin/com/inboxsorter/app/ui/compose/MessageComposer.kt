package com.inboxsorter.app.ui.compose

import android.telephony.SmsMessage
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.telephony.SmsSim
import com.inboxsorter.app.ui.reminders.ReminderEditor
import kotlinx.coroutines.launch

/** The message box with its send, schedule and SIM buttons. Several recipients each get their own SMS. */
@Composable
fun MessageComposer(
  container: AppContainer,
  recipients: List<String>,
  lastSim: Int? = null,
  initialBody: String = "",
  onSent: (scheduled: Boolean) -> Unit = {},
) {
  val context = LocalContext.current
  var body by rememberSaveable(initialBody) { mutableStateOf(initialBody) }
  var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
  var simMenu by remember { mutableStateOf(false) }
  var scheduling by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val sims by produceState(emptyList<SmsSim>()) { value = container.sender.sims() }
  val suggested by produceState<Int?>(null, sims, lastSim) { value = container.sender.preferredSim(sims, lastSim) }
  val sim = chosen ?: suggested
  val ready = !busy && body.isNotBlank() && recipients.isNotEmpty()

  suspend fun fullText(): String {
    val signature = container.settings.current().signature
    return if (signature.isBlank()) body.trimEnd() else "${body.trimEnd()}\n$signature"
  }
  fun run(action: suspend () -> Unit) {
    busy = true
    error = null
    scope.launch {
      try {
        action()
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: RuntimeException) {
        error = "Not sent. Check the number and your signal, then try again."
      } finally {
        busy = false
      }
    }
  }
  fun send() = run {
    val text = fullText()
    val failures = recipients.mapNotNull { number ->
      try {
        container.sender.send(number, text, sim)
        null
      } catch (failure: kotlinx.coroutines.CancellationException) {
        throw failure
      } catch (failure: RuntimeException) {
        failure
      }
    }
    container.messages.refresh()
    if (failures.size == recipients.size) throw failures.first()
    if (failures.isNotEmpty()) Toast.makeText(context, "Not sent to ${failures.size} of ${recipients.size}", Toast.LENGTH_LONG).show()
    body = ""
    onSent(false)
  }

  Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
    error?.let { Text(it, Modifier.padding(start = 12.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    if (sims.size > 1) Box {
      TextButton(onClick = { simMenu = true }) { Text("Send with ${sims.firstOrNull { it.id == sim }?.label ?: "SIM"}") }
      DropdownMenu(simMenu, { simMenu = false }, shape = MaterialTheme.shapes.medium) {
        sims.forEach { option -> DropdownMenuItem(text = { Text(option.label) }, onClick = { chosen = option.id; simMenu = false }) }
      }
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextField(
        body, { body = it }, Modifier.weight(1f), placeholder = { Text("Text message") }, maxLines = 6, shape = RoundedCornerShape(26.dp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        trailingIcon = if (body.isNotBlank()) ({
          IconButton(enabled = ready, onClick = { scheduling = true }) { Icon(Icons.Outlined.Schedule, "Send later") }
        }) else null,
        colors = TextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
          focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
      )
      FilledIconButton(enabled = ready, onClick = ::send, modifier = Modifier.padding(bottom = 4.dp).size(48.dp)) {
        Icon(Icons.AutoMirrored.Filled.Send, "Send")
      }
    }
    if (body.length > 100) {
      val count = remember(body) { SmsMessage.calculateLength(body, false) }
      if (count[0] > 1 || count[2] < 30) Text("${count[2]} left · ${count[0]} SMS", Modifier.padding(start = 16.dp, top = 4.dp),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
  if (scheduling) ReminderEditor(
    heading = "Send later", askTitle = false, action = "Schedule",
    note = if (container.scheduled.exact()) null else "Without the “Alarms & reminders” permission, Android may send this a few minutes late.",
    onClose = { scheduling = false },
  ) { _, sendAt ->
    scheduling = false
    run {
      container.scheduled.schedule(recipients, fullText(), sim, sendAt)
      Toast.makeText(context, "Scheduled", Toast.LENGTH_SHORT).show()
      body = ""
      onSent(true)
    }
  }
}
