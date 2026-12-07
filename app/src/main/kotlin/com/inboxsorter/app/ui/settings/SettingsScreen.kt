package com.inboxsorter.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer) {
  val blocked by container.messages.blocked.collectAsStateWithLifecycle(emptyList())
  val sync by container.messages.syncStatus.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  LazyColumn {
    item {
      Column(Modifier.padding(16.dp)) {
        Button(enabled = !sync.active, onClick = container.messages::resort) { Text("Re-sort all messages") }
        if (sync.active) Text("Sorting messages…")
      }
      HorizontalDivider()
      Text("Blocked senders", Modifier.padding(16.dp))
      if (blocked.isEmpty()) Text("No blocked senders", Modifier.padding(horizontal = 16.dp))
    }
    items(blocked, key = { it.normalizedAddress }) { sender ->
      Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sender.normalizedAddress, Modifier.weight(1f))
        TextButton(onClick = { scope.launch { container.messages.unblock(sender.normalizedAddress) } }) {
          Text("Unblock")
        }
      }
    }
  }
}
