package com.inboxsorter.app.ui.inbox

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.data.repo.SwipeAction
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.ui.theme.ChoiceDialog
import com.inboxsorter.app.ui.theme.ConfirmDialog
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.isDark
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val tabs = listOf(
  Category.PERSONAL to "Personal", Category.TRANSACTION to "Transactions", Category.PROMOTION to "Promotions",
)

@Composable
fun MoveDialog(close: () -> Unit, pick: (Category) -> Unit) = ChoiceDialog(
  "Move to", tabs, null, "All messages from this sender will go there from now on.", close, pick,
)

@Composable
fun InboxScreen(
  model: InboxViewModel,
  onOpen: (String) -> Unit,
  onOffers: () -> Unit,
  onScheduled: () -> Unit,
  onBlocked: () -> Unit,
  onSettings: () -> Unit,
) {
  val state by model.uiState.collectAsStateWithLifecycle()
  val filter by model.filter.collectAsStateWithLifecycle()
  val search by model.search.collectAsStateWithLifecycle()
  val selected by model.selected.collectAsStateWithLifecycle()
  val settings by model.settings.collectAsStateWithLifecycle()
  val offers by model.offerCount.collectAsStateWithLifecycle()
  val error by model.actionError.collectAsStateWithLifecycle()
  var deleting by remember { mutableStateOf(emptySet<String>()) }
  var moving by remember { mutableStateOf(emptySet<String>()) }
  var blocking by remember { mutableStateOf(emptySet<String>()) }
  val focus = LocalFocusManager.current
  val list = rememberLazyListState()
  LaunchedEffect(filter) { list.scrollToItem(0) }
  BackHandler(selected.isNotEmpty() || search.isNotEmpty()) {
    if (selected.isNotEmpty()) model.clearSelection() else {
      model.search.value = ""
      focus.clearFocus()
    }
  }

  Column(Modifier.fillMaxSize().imePadding()) {
    if (selected.isNotEmpty()) {
      val rows = state.threads.filter { it.key in selected }
      val anyUnread = rows.any { it.row.unread > 0 }
      val allStarred = rows.isNotEmpty() && rows.all { it.row.starred }
      Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = model::clearSelection) { Icon(Icons.Outlined.Close, "Cancel selection") }
        Text("${selected.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        BarAction(if (anyUnread) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
          if (anyUnread) "Mark read" else "Mark unread") { model.mark(selected, anyUnread) }
        BarAction(if (allStarred) Icons.Filled.Star else Icons.Outlined.StarOutline,
          if (allStarred) "Remove star" else "Star") { model.star(selected, !allStarred) }
        BarAction(Icons.AutoMirrored.Outlined.DriveFileMove, "Move to another tab") { moving = selected }
        BarAction(Icons.Outlined.Block, "Block") { blocking = selected }
        BarAction(Icons.Outlined.Delete, "Delete") { deleting = selected }
      }
    } else SearchBar(search, { model.search.value = it }, onScheduled, onBlocked, onSettings, model::markAllRead)

    if (search.isBlank()) Row(
      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      InboxFilter.entries.forEach { tab ->
        val unread = tab.category in state.unread
        FilterChip(
          selected = tab == filter, onClick = { model.select(tab) },
          modifier = Modifier.semantics { contentDescription = tab.title + if (unread) ", has unread messages" else "" },
          label = { Text(tab.title) },
          trailingIcon = if (unread) ({ Box(Modifier.size(8.dp).background(Color(0xFFD93A3F), CircleShape)) }) else null,
          border = null,
          colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
          ),
        )
      }
    }
    if (state.sync.active && state.sync.total > InboxViewModel.PAGE) {
      val progress = state.sync.imported.toFloat() / state.sync.total
      LinearProgressIndicator({ progress }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
      Text("Sorting ${state.sync.imported} of ${state.sync.total} messages", Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodySmall)
    }
    if (state.sync.failed) TextButton(onClick = model::refresh) { Text("Couldn’t load messages. Tap to retry") }
    error?.let { Text(it, Modifier.padding(16.dp, 6.dp), color = MaterialTheme.colorScheme.error) }

    if (state.threads.isEmpty() && state.loaded && !state.sync.active) {
      if (search.isNotBlank()) EmptyState(Icons.Outlined.Search, "Nothing found", "Try a name, a number or a word from the message.")
      else EmptyState(Icons.AutoMirrored.Outlined.Message, "No messages", filter.emptyHint)
    } else LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 4.dp, bottom = 88.dp)) {
      if (filter == InboxFilter.PROMOTIONS && search.isBlank() && offers > 0) item(key = "offers") {
        Row(Modifier.fillMaxWidth().clickable(onClick = onOffers).padding(horizontal = 24.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
          Icon(Icons.Outlined.LocalOffer, null, tint = MaterialTheme.colorScheme.primary)
          Text(if (offers == 1) "1 current offer" else "$offers current offers", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall)
          Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.primary)
        }
      }
      items(state.threads, key = { it.key }) { thread ->
        val keys = setOf(thread.key)
        SwipeRow(
          right = settings.swipeRight, left = settings.swipeLeft, thread = thread, enabled = selected.isEmpty(),
          act = { action ->
            when (action) {
              SwipeAction.READ -> model.mark(keys, thread.row.unread > 0)
              SwipeAction.MOVE -> moving = keys
              SwipeAction.STAR -> model.star(keys, !thread.row.starred)
              SwipeAction.DELETE -> deleting = keys
              SwipeAction.NONE -> Unit
            }
          },
        ) {
          ConversationRow(thread, thread.key in selected, onLongPress = { model.toggle(thread.key) }) {
            if (selected.isNotEmpty()) model.toggle(thread.key) else {
              focus.clearFocus()
              onOpen(thread.key)
            }
          }
        }
      }
      if (state.threads.size >= InboxViewModel.PAGE && state.threads.size % InboxViewModel.PAGE == 0) {
        item(key = "more") { TextButton(onClick = model::loadMore, Modifier.fillMaxWidth()) { Text("Show more") } }
      }
    }
  }

  if (moving.isNotEmpty()) MoveDialog({ moving = emptySet() }) { model.move(moving, it); moving = emptySet() }
  if (deleting.isNotEmpty()) ConfirmDialog(
    if (deleting.size == 1) "Delete this conversation?" else "Delete ${deleting.size} conversations?",
    "Every message in it is removed from your phone, including starred ones. This can’t be undone.", "Delete", { deleting = emptySet() },
  ) { model.delete(deleting) }
  if (blocking.isNotEmpty()) ConfirmDialog(
    if (blocking.size == 1) "Block this sender?" else "Block ${blocking.size} senders?",
    "Their messages go to Blocked, without a notification.", "Block", { blocking = emptySet() },
  ) { model.block(blocking) }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, run: () -> Unit) = IconButton(onClick = run) { Icon(icon, label) }

@Composable
private fun SearchBar(
  query: String, change: (String) -> Unit, scheduled: () -> Unit, blocked: () -> Unit, settings: () -> Unit, readAll: () -> Unit,
) {
  var menu by remember { mutableStateOf(false) }
  TextField(
    query, change, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true, shape = CircleShape,
    placeholder = { Text("Search messages") },
    leadingIcon = { Icon(Icons.Outlined.Search, null) },
    trailingIcon = {
      if (query.isNotEmpty()) IconButton(onClick = { change("") }) { Icon(Icons.Outlined.Close, "Clear search") }
      else Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "Menu") }
        DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
          listOf("Mark all as read" to readAll, "Scheduled messages" to scheduled, "Blocked" to blocked, "Settings" to settings)
            .forEach { (label, open) -> DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; open() }) }
        }
      }
    },
    colors = TextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
      focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    ),
  )
}

@Composable
private fun SwipeRow(
  right: SwipeAction, left: SwipeAction, thread: DisplayThread, enabled: Boolean, act: (SwipeAction) -> Unit, content: @Composable () -> Unit,
) {
  val swipe = rememberSwipeToDismissBoxState()
  val scope = rememberCoroutineScope()
  SwipeToDismissBox(
    swipe, enableDismissFromStartToEnd = enabled && right != SwipeAction.NONE, enableDismissFromEndToStart = enabled && left != SwipeAction.NONE,
    // Called once the finger is up. The row always slides back; rows that no longer belong in the tab leave when the list updates.
    onDismiss = { side ->
      act(if (side == SwipeToDismissBoxValue.StartToEnd) right else left)
      scope.launch { swipe.reset() }
    },
    backgroundContent = {
      val toEnd = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
      val action = if (toEnd) right else left
      if (swipe.dismissDirection != SwipeToDismissBoxValue.Settled) Row(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp),
        horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.CenterVertically,
      ) {
        val (icon, label) = when (action) {
          SwipeAction.READ -> if (thread.row.unread > 0) Icons.Outlined.MarkEmailRead to "Mark read" else Icons.Outlined.MarkEmailUnread to "Mark unread"
          SwipeAction.MOVE -> Icons.AutoMirrored.Outlined.DriveFileMove to "Move"
          SwipeAction.STAR -> Icons.Outlined.StarOutline to if (thread.row.starred) "Remove star" else "Star"
          SwipeAction.DELETE -> Icons.Outlined.Delete to "Delete"
          SwipeAction.NONE -> Icons.Outlined.Close to ""
        }
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Spacer(Modifier.width(10.dp))
        Text(label, color = MaterialTheme.colorScheme.onSecondaryContainer)
      }
    },
  ) { content() }
}

@Composable
private fun ConversationRow(thread: DisplayThread, selected: Boolean, onLongPress: () -> Unit, onOpen: () -> Unit) {
  val unread = thread.row.unread > 0
  val colors = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth().background(if (selected) colors.secondaryContainer else colors.background)
      .combinedClickable(onClick = onOpen, onLongClick = onLongPress, onLongClickLabel = "Select")
      .padding(horizontal = 16.dp, vertical = 11.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Avatar(thread.contact?.thumbnail, thread.title, thread.key)
    Column(Modifier.weight(1f)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(thread.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
          fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (thread.row.starred) Icon(Icons.Filled.Star, "Starred", Modifier.padding(horizontal = 4.dp).size(15.dp), tint = Color(0xFFE0A100))
        Text(smsDate(thread.row.dateMillis), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium,
          color = if (unread) colors.primary else colors.onSurfaceVariant)
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(thread.row.body.ifBlank { "Empty message" }.replace('\n', ' '), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodyMedium, color = if (unread) colors.onSurface else colors.onSurfaceVariant)
        if (unread) Badge(Modifier.padding(start = 10.dp), containerColor = colors.primary, contentColor = colors.onPrimary) {
          Text(if (thread.row.unread > 99) "99+" else thread.row.unread.toString())
        }
      }
    }
  }
}

private val avatarHues = listOf(0xFF3367B8, 0xFF7A4FB5, 0xFF2B7A62, 0xFFB0552B, 0xFFAD3E6A, 0xFF4B6A7C)

@Composable
internal fun Avatar(uri: Uri?, title: String, key: String, diameter: Int = 44) {
  val resolver = LocalContext.current.contentResolver
  val bitmap by produceState<Bitmap?>(null, uri) {
    value = if (uri == null) null else withContext(Dispatchers.IO) {
      runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ -> decoder.setTargetSize(120, 120) }
      }.getOrNull()
    }
  }
  val hue = Color(avatarHues[(key.hashCode() % avatarHues.size).absoluteValue])
  val dark = MaterialTheme.colorScheme.isDark
  Box(Modifier.size(diameter.dp).clip(CircleShape).background(if (dark) hue.copy(alpha = .55f) else hue.copy(alpha = .16f)),
    contentAlignment = Alignment.Center) {
    val photo = bitmap
    val tint = if (dark) Color.White else hue
    val letter = title.firstOrNull()?.takeIf(Char::isLetter)
    when {
      photo != null -> Image(photo.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      letter != null -> Text(letter.uppercase(), color = tint, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      else -> Icon(Icons.Outlined.Person, null, tint = tint)
    }
  }
}

internal fun smsDate(millis: Long): String {
  if (millis <= 0) return ""
  val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
  val today = LocalDate.now()
  val pattern = when {
    date.toLocalDate() == today -> "h:mm a"
    date.toLocalDate() == today.minusDays(1) -> return "Yesterday"
    date.year == today.year -> "d MMM"
    else -> "dd/MM/yy"
  }
  return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
