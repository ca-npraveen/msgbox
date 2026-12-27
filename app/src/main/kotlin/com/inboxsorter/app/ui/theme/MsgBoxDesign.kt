package com.inboxsorter.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun BrandMark(size: Int = 44) {
  Box(
    Modifier.size(size.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape((size / 4).dp)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(Icons.Outlined.Email, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size((size * .6).dp))
  }
}

/** The one top bar used on every screen. */
@Composable
fun ScreenBar(title: String, back: (() -> Unit)? = null, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = if (back == null) 20.dp else 4.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
      Text(title, style = if (back == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      subtitle?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
    actions()
  }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String, modifier: Modifier = Modifier) {
  Column(modifier.fillMaxSize().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
    Icon(icon, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.outline)
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
  }
}

/** Pick one option from a short list. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T?, note: String? = null, close: () -> Unit, pick: (T) -> Unit) {
  AlertDialog(
    onDismissRequest = close, title = { Text(title) },
    text = {
      Column {
        note?.let { Text(it, Modifier.padding(bottom = 8.dp)) }
        options.forEach { (value, label) ->
          Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(value == selected, role = Role.RadioButton) { pick(value) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RadioButton(value == selected, onClick = null)
            Text(label, style = MaterialTheme.typography.bodyLarge)
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = close) { Text("Cancel") } },
  )
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, close: () -> Unit, confirm: () -> Unit) {
  AlertDialog(
    onDismissRequest = close, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onClick = { confirm(); close() }) { Text(action) } },
    dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
  )
}

val creditGreen: Color
  @Composable get() = if (MaterialTheme.colorScheme.isDark) Color(0xFF7FD79B) else Color(0xFF1E7B43)
