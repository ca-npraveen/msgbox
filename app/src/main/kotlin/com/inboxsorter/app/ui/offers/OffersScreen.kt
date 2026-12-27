package com.inboxsorter.app.ui.offers

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.inboxsorter.app.data.repo.OfferRepository
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.ScreenBar
import java.time.format.DateTimeFormatter

@Composable
fun OffersScreen(repository: OfferRepository, back: () -> Unit, open: (String) -> Unit) {
  val offers by repository.current.collectAsStateWithLifecycle(null)
  val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
  Column(Modifier.fillMaxSize()) {
    ScreenBar("Offers", back, "Found in your own messages")
    val found = offers ?: return
    if (found.isEmpty()) EmptyState(Icons.Outlined.LocalOffer, "No current offers", "Codes and discounts from promotional SMS appear here.")
    else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
      items(found, key = { it.message.providerId }) { offer ->
        val code = offer.details.code
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open message") { open(offer.message.normalizedAddress) }.padding(20.dp, 12.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          Column(Modifier.weight(1f)) {
            Text(offer.details.headline ?: "Code from ${offer.label}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            val expiry = offer.details.expires?.let { " · until ${it.format(DateTimeFormatter.ofPattern("d MMM"))}" }.orEmpty()
            Text(offer.label + expiry, style = MaterialTheme.typography.bodyMedium)
            Text(offer.message.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          if (code != null) OutlinedButton(onClick = { clipboard.setPrimaryClip(ClipData.newPlainText("Offer code", code)) }) { Text("Copy $code") }
        }
      }
    }
  }
}
