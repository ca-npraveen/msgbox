package com.inboxsorter.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.ui.inbox.Avatar
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.ScreenBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BlockedScreen(container: AppContainer, back: () -> Unit, open: (String) -> Unit) {
  val blocked by container.messages.blocked.collectAsStateWithLifecycle(null)
  val scope = rememberCoroutineScope()
  val contactChanges by container.contacts.changes.collectAsStateWithLifecycle()
  var adding by remember { mutableStateOf(false) }
  Column(Modifier.fillMaxSize()) {
    ScreenBar("Blocked", back) { IconButton(onClick = { adding = true }) { Icon(Icons.Outlined.Add, "Block a number") } }
    val senders = blocked ?: return
    if (senders.isEmpty()) EmptyState(Icons.Outlined.Block, "No one is blocked", "Messages from blocked senders are kept here, without a notification.")
    else LazyColumn {
      items(senders, key = { it.normalizedAddress }) { sender ->
        val key = sender.normalizedAddress
        val name by produceState(key, key, contactChanges) {
          value = container.contacts.find(key)?.name?.ifBlank { null } ?: withContext(Dispatchers.IO) { container.messages.label(key) }
        }
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Read messages") { open(key) }.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          Avatar(null, name, key)
          Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
          TextButton(onClick = { scope.launch { container.messages.unblock(key) } }) { Text("Unblock") }
        }
      }
    }
  }
  if (adding) TextEntryDialog("Block a number", "Number or sender name", "", "Block", { adding = false }) { typed ->
    adding = false
    scope.launch { container.messages.block(SenderHeaderParser.parse(typed).normalized) }
  }
}

@Composable
fun TextEntryDialog(
  title: String, label: String, initial: String, action: String, close: () -> Unit, allowEmpty: Boolean = false, save: (String) -> Unit,
) {
  var text by remember { mutableStateOf(initial) }
  AlertDialog(
    onDismissRequest = close, title = { Text(title) },
    text = { OutlinedTextField(text, { text = it.take(160) }, label = { Text(label) }, shape = MaterialTheme.shapes.medium) },
    confirmButton = { TextButton(enabled = allowEmpty || text.isNotBlank(), onClick = { save(text.trim()) }) { Text(action) } },
    dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
  )
}
