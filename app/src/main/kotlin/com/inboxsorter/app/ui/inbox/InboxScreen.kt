package com.inboxsorter.app.ui.inbox

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.ui.onboarding.SmsOnboarding
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun InboxScreen(
  model: InboxViewModel,
  onOpen: (String) -> Unit,
  searchOpen: Boolean,
  container: AppContainer,
  defaultSms: Boolean,
) {
  val context = LocalContext.current
  fun canRead() = context.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
  var permitted by remember { mutableStateOf(canRead()) }
  val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
    permitted = canRead()
    model.refresh()
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    permitted = canRead()
    if (permitted) model.refresh()
  }
  LaunchedEffect(permitted) { if (permitted) model.refresh() }
  val state by model.uiState.collectAsStateWithLifecycle()
  val filter by model.filter.collectAsStateWithLifecycle()
  val search by model.search.collectAsStateWithLifecycle()
  val actionError by model.actionError.collectAsStateWithLifecycle()
  var menuKey by remember { mutableStateOf<String?>(null) }
  var confirm by remember { mutableStateOf<DisplayThread?>(null) }
  var move by remember { mutableStateOf<DisplayThread?>(null) }

  if (!permitted) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (!defaultSms) SmsOnboarding(container)
        Text("Allow SMS access to show messages on this device.")
        Button(onClick = { request.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS)) }) {
          Text("Allow access")
        }
      }
    }
    return
  }
  Column(Modifier.fillMaxSize()) {
    if (!defaultSms) SmsOnboarding(container)
    actionError?.let { Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) }
    if (searchOpen) {
      OutlinedTextField(
        search, { model.search.value = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        label = { Text("Search messages or contacts") }, singleLine = true,
      )
    }
    LazyRow(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(InboxFilter.entries) { item ->
        FilterChip(
          selected = item == filter, onClick = { model.filter.value = item }, shape = CircleShape,
          label = {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
              Text(item.title)
              if (item.category in state.unread) {
                Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.error, CircleShape))
              }
            }
          },
        )
      }
    }
    if (state.sync.active) {
      LinearProgressIndicator(Modifier.fillMaxWidth())
      if (state.sync.total > 0) Text("Imported ${state.sync.imported} of ${state.sync.total}", Modifier.padding(12.dp))
    }
    if (state.sync.failed) TextButton(onClick = model::refresh) { Text("Couldn’t load messages. Retry") }
    if (state.threads.isEmpty() && !state.sync.active && !state.sync.failed) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No messages") }
    }
    LazyColumn {
      items(state.threads, key = { it.row.normalizedAddress }) { thread ->
        Box {
          ConversationRow(thread, onLongPress = { menuKey = thread.row.normalizedAddress }) {
            onOpen(thread.row.normalizedAddress)
          }
          DropdownMenu(expanded = menuKey == thread.row.normalizedAddress, onDismissRequest = { menuKey = null }) {
            DropdownMenuItem(text = { Text(if (thread.row.starred) "Unstar" else "Star") }, onClick = { model.star(thread.row); menuKey = null })
            if (defaultSms) DropdownMenuItem(text = { Text(if (thread.row.unread > 0) "Mark read" else "Mark unread") },
              onClick = { model.mark(thread.row); menuKey = null })
            DropdownMenuItem(text = { Text("Move to category") }, onClick = { move = thread; menuKey = null })
            DropdownMenuItem(text = { Text("Block sender") }, onClick = { model.block(thread.row); menuKey = null })
            if (defaultSms) DropdownMenuItem(text = { Text("Delete conversation") }, onClick = { confirm = thread; menuKey = null })
          }
        }
        HorizontalDivider(Modifier.padding(start = 72.dp))
      }
      if (state.threads.size >= 100 && state.threads.size % 100 == 0) {
        item { TextButton(onClick = model::loadMore) { Text("Show more") } }
      }
    }
  }
  move?.let { thread ->
    AlertDialog(
      onDismissRequest = { move = null }, title = { Text("Move to category") },
      text = {
        Column {
          listOf(Category.PERSONAL, Category.TRANSACTION, Category.PROMOTION).zip(InboxFilter.entries).forEach { (category, item) ->
            TextButton(onClick = { model.move(thread.row, category); move = null }) { Text(item.title) }
          }
        }
      },
      confirmButton = { TextButton(onClick = { move = null }) { Text("Cancel") } },
    )
  }
  confirm?.let { thread ->
    AlertDialog(
      onDismissRequest = { confirm = null }, title = { Text("Delete conversation?") },
      text = { Text("This permanently removes all messages from ${thread.title} from the phone’s SMS store.") },
      confirmButton = { TextButton(onClick = { model.delete(thread.row); confirm = null }) { Text("Delete") } },
      dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun ConversationRow(thread: DisplayThread, onLongPress: () -> Unit, onOpen: () -> Unit) {
  val unread = thread.row.unread > 0
  Row(
    Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLongPress).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Avatar(thread.contact?.thumbnail, thread.contact?.name?.firstOrNull()?.uppercase() ?: "#")
    Column(Modifier.weight(1f)) {
      Text(
        thread.title, fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
      )
      Text(thread.row.body, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        smsDate(thread.row.dateMillis), style = MaterialTheme.typography.labelSmall,
        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (unread) Badge { Text(thread.row.unread.toString()) }
    }
  }
}

@Composable
private fun Avatar(uri: Uri?, letter: String) {
  val resolver = LocalContext.current.contentResolver
  val bitmap by produceState<Bitmap?>(null, uri) {
    value = if (uri == null) null else withContext(Dispatchers.IO) {
      runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, _, _ ->
          decoder.setTargetSize(96, 96)
        }
      }.getOrNull()
    }
  }
  Box(
    Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
    contentAlignment = Alignment.Center,
  ) {
    val photo = bitmap
    if (photo != null) {
      Image(photo.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else Text(letter, color = MaterialTheme.colorScheme.onSecondaryContainer)
  }
}

internal fun smsDate(millis: Long): String {
  if (millis <= 0) return ""
  val date = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
  val today = LocalDate.now()
  val pattern = when {
    date.toLocalDate() == today -> "h:mm a"
    date.year == today.year -> "d MMM"
    else -> "dd/MM/yy"
  }
  return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}
