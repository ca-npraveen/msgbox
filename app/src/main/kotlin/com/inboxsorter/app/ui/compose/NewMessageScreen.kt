package com.inboxsorter.app.ui.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.telephony.ContactNumber
import com.inboxsorter.app.domain.compose.RecipientNormalizer
import com.inboxsorter.app.ui.inbox.Avatar
import com.inboxsorter.app.ui.theme.ScreenBar
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewMessageScreen(
  container: AppContainer, initialRecipients: List<String>, initialBody: String, close: () -> Unit, sent: (List<String>, Boolean) -> Unit,
) {
  var numbers by rememberSaveable { mutableStateOf(ArrayList(initialRecipients)) }
  var typed by rememberSaveable { mutableStateOf("") }
  val contactChanges by container.contacts.changes.collectAsStateWithLifecycle()
  val focus = remember { FocusRequester() }
  val suggestions by produceState(emptyList<ContactNumber>(), typed) {
    delay(150)
    value = container.contacts.suggestions(typed.trim())
  }
  val typedNumber = RecipientNormalizer.normalize(typed)
  fun add(number: String) {
    RecipientNormalizer.normalize(number)?.let { if (it !in numbers) numbers = ArrayList(numbers + it) }
    typed = ""
  }
  LaunchedEffect(Unit) { if (numbers.isEmpty()) focus.requestFocus() }
  Column(Modifier.fillMaxSize().imePadding()) {
    ScreenBar("New message", close)
    if (numbers.isNotEmpty()) FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      numbers.forEach { number ->
        val name by produceState(number, number, contactChanges) { value = container.contacts.find(number)?.name?.ifBlank { null } ?: number }
        InputChip(true, onClick = { numbers = ArrayList(numbers - number) }, label = { Text(name) },
          trailingIcon = { Icon(Icons.Outlined.Close, "Remove $name", Modifier.size(18.dp)) })
      }
    }
    TextField(
      typed, { typed = it }, Modifier.fillMaxWidth().padding(horizontal = 4.dp).focusRequester(focus), singleLine = true,
      placeholder = { Text(if (numbers.isEmpty()) "To: name or number" else "Add another person") },
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
      keyboardActions = KeyboardActions(onNext = { typedNumber?.let(::add) }),
      colors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
      ),
    )
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    if (numbers.size > 1) Text("Each person gets a separate SMS.", Modifier.padding(20.dp, 10.dp),
      style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
      if (typedNumber != null && suggestions.none { RecipientNormalizer.normalize(it.number) == typedNumber }) item(key = "typed") {
        Suggestion(typedNumber, "Use this number", typedNumber) { add(typedNumber) }
      }
      items(suggestions, key = { "${it.name}|${it.number}" }) { contact -> Suggestion(contact.name, contact.number, contact.number) { add(contact.number) } }
    }
    MessageComposer(container, (numbers + listOfNotNull(typedNumber)).distinct(), initialBody = initialBody) { scheduled ->
      sent((numbers + listOfNotNull(typedNumber)).distinct(), scheduled)
    }
  }
}

@Composable
private fun Suggestion(title: String, subtitle: String, key: String, pick: () -> Unit) {
  Row(Modifier.fillMaxWidth().clickable(onClick = pick).padding(horizontal = 20.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Avatar(null, title, key, 40)
    Column {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}
