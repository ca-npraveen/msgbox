package com.inboxsorter.app.ui.conversation

import android.provider.Telephony.Sms
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ui.inbox.smsDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val address: String, container: AppContainer) : ViewModel() {
  private val limit = MutableStateFlow(100)
  val uiState = limit.flatMapLatest { container.messages.conversation(address, it) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  fun loadMore() { limit.value += 100 }
}

@Composable
fun ConversationScreen(model: ConversationViewModel) {
  val messages by model.uiState.collectAsStateWithLifecycle()
  LazyColumn(reverseLayout = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    items(messages, key = { it.providerId }) { message ->
      val incoming = message.type == Sms.MESSAGE_TYPE_INBOX
      Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End,
      ) {
        Surface(
          modifier = Modifier.widthIn(max = 304.dp),
          shape = RoundedCornerShape(16.dp),
          color = if (incoming) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text(message.body)
            Text(smsDate(message.dateMillis), style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
    if (messages.isNotEmpty() && messages.size % 100 == 0) {
      item { TextButton(onClick = model::loadMore) { Text("Show older messages") } }
    }
  }
}
