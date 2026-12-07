package com.inboxsorter.app.ui.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.PersistableBundle
import android.provider.Telephony.Sms
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.ui.compose.MessageComposer
import com.inboxsorter.app.ui.inbox.smsDate
import com.inboxsorter.app.ui.reminders.ReminderEditor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val address: String, private val container: AppContainer) : ViewModel() {
  private val limit = MutableStateFlow(100)
  val uiState = limit.flatMapLatest { container.messages.conversation(address, it) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  val sendStatus = container.database.sendStatus().conversation(address)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  val error = MutableStateFlow<String?>(null)
  fun loadMore() { limit.value += 100 }
  fun markRead(ids: List<Long>) = edit { container.writer.markRead(ids, true) }
  fun delete(id: Long) = edit { container.writer.delete(listOf(id)) }
  fun star(id: Long, starred: Boolean) = edit { container.messages.starMessage(id, starred) }
  fun remind(message: MessageEntity, title: String, due: Long) = edit {
    container.reminders.custom(title, message.body, due, message)
  }

  private fun edit(action: suspend () -> Unit) {
    viewModelScope.launch {
      try {
        action()
        container.messages.refresh()
      } catch (_: RuntimeException) {
        error.value = "Couldn’t update the system SMS store"
      }
    }
  }
}

@Composable
fun ConversationScreen(model: ConversationViewModel, container: AppContainer, defaultSms: Boolean) {
  val messages by model.uiState.collectAsStateWithLifecycle()
  val statuses by model.sendStatus.collectAsStateWithLifecycle()
  val error by model.error.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val clipboard = context.getSystemService(ClipboardManager::class.java)
  var menu by remember { mutableStateOf<Long?>(null) }
  var delete by remember { mutableStateOf<Long?>(null) }
  var reminder by remember { mutableStateOf<MessageEntity?>(null) }
  val unread = messages.filter { it.type == Sms.MESSAGE_TYPE_INBOX && !it.read }.map { it.providerId }
  LaunchedEffect(defaultSms, unread) {
    if (defaultSms && unread.isNotEmpty()) model.markRead(unread)
  }
  Column(Modifier.fillMaxSize()) {
    error?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
    LazyColumn(reverseLayout = true, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
    items(messages, key = { it.providerId }) { message ->
      val incoming = message.type == Sms.MESSAGE_TYPE_INBOX
      Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = if (incoming) Arrangement.Start else Arrangement.End,
      ) {
        Surface(
          modifier = Modifier.widthIn(max = 304.dp).combinedClickable(onClick = {}, onLongClick = { menu = message.providerId }),
          shape = RoundedCornerShape(16.dp),
          color = if (incoming) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.secondaryContainer,
        ) {
          Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text(message.body)
            Text(smsDate(message.dateMillis), style = MaterialTheme.typography.labelSmall)
            val status = statuses.firstOrNull { it.messageId == message.providerId }
            if (!incoming) {
              val label = when {
                message.type == Sms.MESSAGE_TYPE_FAILED || status?.failed == true -> "Failed"
                message.type == Sms.MESSAGE_TYPE_OUTBOX -> "Sending"
                status != null && status.delivered.isNotEmpty() && status.delivered.split(',').size == status.total -> "Delivered"
                message.type == Sms.MESSAGE_TYPE_SENT -> "Sent"
                else -> null
              }
              label?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
            message.otpCode?.let { otp ->
              TextButton(onClick = {
                val clip = ClipData.newPlainText("One-time password", otp)
                clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
                clipboard.setPrimaryClip(clip)
              }) { Text("Copy code") }
            }
            DropdownMenu(expanded = menu == message.providerId, onDismissRequest = { menu = null }) {
              DropdownMenuItem(text = { Text("Copy") }, onClick = {
                clipboard.setPrimaryClip(ClipData.newPlainText("Message", message.body))
                menu = null
              })
              DropdownMenuItem(text = { Text(if (message.starred) "Unstar" else "Star") }, onClick = {
                model.star(message.providerId, !message.starred)
                menu = null
              })
              DropdownMenuItem(text = { Text("Remind me") }, onClick = {
                reminder = message
                menu = null
              })
              if (defaultSms) DropdownMenuItem(text = { Text("Forward") }, onClick = {
                context.startActivity(Intent(context, ComposeActivity::class.java).putExtra("sms_body", message.body))
                menu = null
              })
              if (defaultSms) DropdownMenuItem(text = { Text("Delete") }, onClick = {
                delete = message.providerId
                menu = null
              })
            }
          }
        }
      }
    }
    if (messages.isNotEmpty() && messages.size % 100 == 0) {
      item { TextButton(onClick = model::loadMore) { Text("Show older messages") } }
    }
    }
    val recipient = messages.firstOrNull()?.address ?: model.address
    val sender = SenderHeaderParser.parse(recipient)
    if (defaultSms && (sender is SenderHeader.PhoneNumber || sender is SenderHeader.ShortCode)) {
      MessageComposer(container, recipient)
    }
  }
  delete?.let { id ->
    AlertDialog(
      onDismissRequest = { delete = null }, title = { Text("Delete SMS?") },
      text = { Text("This permanently removes the message from the phone’s SMS store.") },
      confirmButton = { TextButton(onClick = { model.delete(id); delete = null }) { Text("Delete") } },
      dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } },
    )
  }
  reminder?.let { message ->
    ReminderEditor(initialTitle = "SMS reminder", onClose = { reminder = null }) { title, due ->
      model.remind(message, title, due)
      reminder = null
    }
  }
}
