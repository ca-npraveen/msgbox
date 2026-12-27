package com.inboxsorter.app.ui.conversation

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Sms
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.data.db.MessageEntity
import com.inboxsorter.app.data.db.SendStatus
import com.inboxsorter.app.data.telephony.Contact
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.domain.text.LinkFinder
import com.inboxsorter.app.receivers.NotificationActionReceiver
import com.inboxsorter.app.ui.compose.MessageComposer
import com.inboxsorter.app.ui.inbox.MoveDialog
import com.inboxsorter.app.ui.reminders.ReminderEditor
import com.inboxsorter.app.ui.theme.ConfirmDialog
import com.inboxsorter.app.ui.theme.ScreenBar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationViewModel(val address: String, private val container: AppContainer) : ViewModel() {
  private val limit = MutableStateFlow(100)
  val uiState = limit.flatMapLatest { container.messages.conversation(address, it) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  val sendStatus = container.database.sendStatus().conversation(address)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  val blocked = container.messages.blocked.map { list -> list.any { it.normalizedAddress == address } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
  val scheduled = container.scheduled.all.map { list ->
    list.count { row -> row.recipients.split(';').any { SenderHeaderParser.parse(it).normalized == address } }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
  val error = MutableStateFlow<String?>(null)

  fun loadMore() { limit.value += 100 }
  fun opened() = edit {
    container.notifier.cancel(address)
    container.messages.markConversation(address, true)
  }
  fun delete(id: Long) = edit { container.writer.delete(listOf(id)) }
  fun deleteAll() = edit { container.writer.delete(container.messages.conversationIds(address)) }
  fun star(id: Long, starred: Boolean) = edit { container.messages.starMessage(id, starred) }
  fun move(category: Category) = edit { container.messages.move(address, category) }
  fun block(blocked: Boolean) = edit { if (blocked) container.messages.block(address) else container.messages.unblock(address) }
  fun retry(message: MessageEntity) = edit {
    container.sender.retry(message.providerId, message.address, message.body, message.subId)
  }
  fun remind(message: MessageEntity, title: String, due: Long) = edit {
    container.reminders.custom(title, message.body, due, message)
  }

  private fun edit(action: suspend () -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      error.value = null
      try {
        action()
        container.messages.refresh()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: RuntimeException) {
        error.value = "That didn’t work. Check that MsgBox is your default SMS app."
      }
    }
  }
}

@Composable
fun ConversationScreen(model: ConversationViewModel, container: AppContainer, back: () -> Unit, openScheduled: () -> Unit) {
  val messages by model.uiState.collectAsStateWithLifecycle()
  val statuses by model.sendStatus.collectAsStateWithLifecycle()
  val statusByMessage = remember(statuses) { statuses.associateBy { it.messageId } }
  val error by model.error.collectAsStateWithLifecycle()
  val blocked by model.blocked.collectAsStateWithLifecycle()
  val scheduled by model.scheduled.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val clipboard = context.getSystemService(ClipboardManager::class.java)
  var chatMenu by remember { mutableStateOf(false) }
  var moving by remember { mutableStateOf(false) }
  var deletingAll by remember { mutableStateOf(false) }
  var delete by remember { mutableStateOf<Long?>(null) }
  var reminder by remember { mutableStateOf<MessageEntity?>(null) }
  val recipient = messages.firstOrNull()?.address ?: model.address
  val sender = SenderHeaderParser.parse(recipient)
  val canReply = sender is SenderHeader.PhoneNumber || sender is SenderHeader.ShortCode
  val contactChanges by container.contacts.changes.collectAsStateWithLifecycle()
  val contact by produceState<Contact?>(null, recipient, contactChanges) { value = container.contacts.find(recipient) }
  val label by produceState(recipient, recipient) { value = withContext(Dispatchers.IO) { container.messages.label(recipient) } }
  val name = contact?.name?.takeIf { it.isNotBlank() } ?: label.ifBlank { "Unknown sender" }
  val list = rememberLazyListState()
  val unread = messages.any { it.type == Sms.MESSAGE_TYPE_INBOX && !it.read }
  LaunchedEffect(unread, messages.firstOrNull()?.providerId) { if (unread) model.opened() }
  // Follow new messages only when the newest one is already on screen.
  LaunchedEffect(messages.firstOrNull()?.providerId) { if (list.firstVisibleItemIndex <= 1) list.scrollToItem(0) }

  Column(Modifier.fillMaxSize().imePadding()) {
    ScreenBar(name, back, recipient.takeIf { it != name }) {
      if (sender is SenderHeader.PhoneNumber) IconButton(onClick = { open(context, "tel:$recipient") }) { Icon(Icons.Outlined.Call, "Call") }
      Box {
        IconButton(onClick = { chatMenu = true }) { Icon(Icons.Outlined.MoreVert, "Conversation menu") }
        DropdownMenu(chatMenu, { chatMenu = false }, shape = MaterialTheme.shapes.medium) {
          DropdownMenuItem(text = { Text("Move to another tab") }, onClick = { chatMenu = false; moving = true })
          DropdownMenuItem(text = { Text(if (blocked) "Unblock" else "Block") }, onClick = { chatMenu = false; model.block(!blocked) })
          DropdownMenuItem(text = { Text("Delete conversation") }, onClick = { chatMenu = false; deletingAll = true })
        }
      }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    if (scheduled > 0) TextButton(onClick = openScheduled, Modifier.fillMaxWidth()) {
      Text(if (scheduled == 1) "1 scheduled message" else "$scheduled scheduled messages")
    }
    error?.let { Text(it, Modifier.padding(16.dp, 8.dp), color = MaterialTheme.colorScheme.error) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), list, reverseLayout = true) {
      itemsIndexed(messages, key = { _, message -> message.providerId }) { index, message ->
        val day = localDay(message.dateMillis)
        val previousDay = messages.getOrNull(index + 1)?.let { localDay(it.dateMillis) }
        Column {
          if (day != null && day != previousDay) Text(dayLabel(day), Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Bubble(
            message, statusByMessage[message.providerId],
            copyCode = { clipboard.setPrimaryClip(NotificationActionReceiver.sensitiveClip(it)) },
            copy = { clipboard.setPrimaryClip(ClipData.newPlainText("Message", message.body)) },
            star = { model.star(message.providerId, !message.starred) },
            remind = { reminder = message },
            forward = { context.startActivity(Intent(context, ComposeActivity::class.java).putExtra("sms_body", message.body)) },
            delete = { delete = message.providerId }, retry = { model.retry(message) },
          )
        }
      }
      if (messages.isNotEmpty() && messages.size % 100 == 0) item {
        TextButton(onClick = model::loadMore, Modifier.fillMaxWidth()) { Text("Show older messages") }
      }
    }
    if (blocked) Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("This sender is blocked", Modifier.weight(1f))
      TextButton(onClick = { model.block(false) }) { Text("Unblock") }
    } else if (canReply) MessageComposer(container, listOf(recipient), messages.firstOrNull { it.subId != null }?.subId)
    else Text("You can’t reply to this sender", Modifier.fillMaxWidth().padding(20.dp, 14.dp),
      style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
  if (moving) MoveDialog({ moving = false }) { model.move(it); moving = false }
  if (deletingAll) ConfirmDialog("Delete this conversation?",
    "Every message in it is removed from your phone, including starred ones. This can’t be undone.", "Delete", { deletingAll = false }) {
    model.deleteAll()
    back()
  }
  delete?.let { id ->
    ConfirmDialog("Delete this message?", "It is removed from your phone. This can’t be undone.", "Delete", { delete = null }) { model.delete(id) }
  }
  reminder?.let { message ->
    ReminderEditor(initialTitle = name, onClose = { reminder = null }) { title, due ->
      model.remind(message, title, due)
      reminder = null
    }
  }
}

@Composable
private fun Bubble(
  message: MessageEntity, status: SendStatus?, copyCode: (String) -> Unit, copy: () -> Unit, star: () -> Unit,
  remind: () -> Unit, forward: () -> Unit, delete: () -> Unit, retry: () -> Unit,
) {
  val context = LocalContext.current
  val incoming = message.type == Sms.MESSAGE_TYPE_INBOX
  val failed = !incoming && (message.type == Sms.MESSAGE_TYPE_FAILED || status?.failed == true)
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(18.dp, 18.dp, if (incoming) 18.dp else 4.dp, if (incoming) 4.dp else 18.dp)
  val ink = if (incoming) colors.onSurface else colors.onPrimary
  var menu by remember { mutableStateOf(false) }
  val text = remember(message.body, ink) { linked(message.body, ink) { open(context, it) } }
  Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalAlignment = if (incoming) Alignment.Start else Alignment.End) {
    Box {
      Column(
        Modifier.widthIn(max = 310.dp).clip(shape).background(if (incoming) colors.surfaceContainer else colors.primary)
          .combinedClickable(onClick = {}, onLongClick = { menu = true }, onLongClickLabel = "Message options")
          .padding(horizontal = 14.dp, vertical = 9.dp),
      ) {
        Text(text, color = ink, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.align(Alignment.End).padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (message.starred) Icon(Icons.Filled.Star, "Starred", Modifier.size(13.dp), tint = ink)
          Text(clock(message.dateMillis), color = ink.copy(alpha = .8f), style = MaterialTheme.typography.labelSmall)
          val delivered = status != null && status.delivered.isNotEmpty() && status.delivered.split(',').size == status.total
          when {
            incoming || failed -> Unit
            delivered -> Icon(Icons.Outlined.DoneAll, "Delivered", Modifier.size(15.dp), tint = ink)
            message.type == Sms.MESSAGE_TYPE_SENT -> Icon(Icons.Outlined.Done, "Sent", Modifier.size(15.dp), tint = ink)
            message.type == Sms.MESSAGE_TYPE_OUTBOX -> Icon(Icons.Outlined.Schedule, "Sending", Modifier.size(13.dp), tint = ink)
          }
        }
      }
      DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
        listOf("Copy" to copy, (if (message.starred) "Remove star" else "Star") to star, "Remind me" to remind, "Forward" to forward, "Delete" to delete)
          .forEach { (label, run) -> DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; run() }) }
      }
    }
    message.otpCode?.takeIf { incoming }?.let { code ->
      FilledTonalButton(onClick = { copyCode(code) }, Modifier.padding(top = 4.dp)) {
        Icon(Icons.Outlined.ContentCopy, null, Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text("Copy $code")
      }
    }
    if (failed) Text("Not sent. Tap to try again", Modifier.clickable(onClick = retry).padding(vertical = 10.dp, horizontal = 4.dp),
      color = colors.error, style = MaterialTheme.typography.labelLarge)
  }
}

private fun linked(body: String, ink: androidx.compose.ui.graphics.Color, open: (String) -> Unit): AnnotatedString = buildAnnotatedString {
  val styles = TextLinkStyles(SpanStyle(color = ink, textDecoration = TextDecoration.Underline))
  var end = 0
  for (link in LinkFinder.find(body)) {
    append(body.substring(end, link.range.first))
    withLink(LinkAnnotation.Clickable(link.target, styles) { open(link.target) }) { append(body.substring(link.range)) }
    end = link.range.last + 1
  }
  append(body.substring(end))
}

/** Hands a web address or number to the phone's own browser or dialler. MsgBox itself never goes online. */
private fun open(context: Context, target: String) {
  val action = if (target.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
  try {
    context.startActivity(Intent(action, Uri.parse(target)))
  } catch (_: ActivityNotFoundException) {
    android.widget.Toast.makeText(context, "No app can open this", android.widget.Toast.LENGTH_SHORT).show()
  }
}

private fun localDay(millis: Long): LocalDate? =
  if (millis > 0) Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate() else null

private fun dayLabel(day: LocalDate) = when (day) {
  LocalDate.now() -> "Today"
  LocalDate.now().minusDays(1) -> "Yesterday"
  else -> day.format(DateTimeFormatter.ofPattern("d MMM uuuu"))
}

private fun clock(millis: Long) = if (millis <= 0) "" else
  Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a"))
