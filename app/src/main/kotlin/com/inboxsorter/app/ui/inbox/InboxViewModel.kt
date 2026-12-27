package com.inboxsorter.app.ui.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.db.ThreadRow
import com.inboxsorter.app.data.repo.AppSettings
import com.inboxsorter.app.data.repo.StartTab
import com.inboxsorter.app.data.repo.SyncStatus
import com.inboxsorter.app.data.telephony.Contact
import com.inboxsorter.app.domain.classify.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class InboxFilter(val title: String, val category: String, val emptyHint: String) {
  PERSONAL("Personal", Category.PERSONAL.name, "Messages from people appear here."),
  TRANSACTIONS("Transactions", Category.TRANSACTION.name, "Bank alerts, OTPs, orders and tickets appear here."),
  PROMOTIONS("Promotions", Category.PROMOTION.name, "Offers and marketing messages appear here, without a sound."),
  STARRED("Starred", "STARRED", "Press and hold a message, then star it to keep it here."),
}

data class DisplayThread(val row: ThreadRow, val title: String, val contact: Contact?) {
  val key get() = row.normalizedAddress
}
data class InboxUiState(
  val threads: List<DisplayThread> = emptyList(),
  val unread: Set<String> = emptySet(),
  val sync: SyncStatus = SyncStatus(),
  val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class InboxViewModel(private val container: AppContainer) : ViewModel() {
  val filter = MutableStateFlow(InboxFilter.PERSONAL)
  val search = MutableStateFlow("")
  val selected = MutableStateFlow(emptySet<String>())
  val actionError = MutableStateFlow<String?>(null)
  val settings = container.settings.config.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
  val offerCount = container.offers.current.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
  private val limit = MutableStateFlow(PAGE)
  private val query = search.debounce { if (it.isBlank()) 0 else 200 }
  private val threads = combine(filter, query, limit) { tab, text, size -> ThreadQuery(tab, text.trim(), size) }
    .flatMapLatest { (tab, text, size) ->
      // A search looks through every tab, so nothing is missed because of where it was sorted.
      val starred = text.isEmpty() && tab == InboxFilter.STARRED
      val category = if (text.isNotEmpty() || starred) "" else tab.category
      container.messages.threads(category, starred, text, container.contacts.search(text), size)
    }.combine(container.contacts.changes) { rows, _ ->
      rows.map { row ->
        val contact = container.contacts.find(row.address)
        val title = contact?.name?.takeIf(String::isNotBlank) ?: container.messages.label(row.address)
        DisplayThread(row, title.ifBlank { "Unknown sender" }, contact)
      }
    }.flowOn(Dispatchers.IO)

  val uiState = combine(threads, container.messages.unreadCategories, container.messages.syncStatus) { rows, unread, sync ->
    InboxUiState(rows, unread.toSet(), sync, loaded = true)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

  init {
    viewModelScope.launch {
      filter.value = when (container.settings.current().startTab) {
        StartTab.PERSONAL -> InboxFilter.PERSONAL
        StartTab.TRANSACTIONS -> InboxFilter.TRANSACTIONS
        StartTab.PROMOTIONS -> InboxFilter.PROMOTIONS
      }
    }
  }

  fun loadMore() { limit.value += PAGE }
  fun select(filter: InboxFilter) {
    this.filter.value = filter
    limit.value = PAGE
    selected.value = emptySet()
  }
  fun toggle(key: String) { selected.value = selected.value.let { if (key in it) it - key else it + key } }
  fun clearSelection() { selected.value = emptySet() }
  fun refresh() = container.messages.refresh()

  fun star(keys: Set<String>, starred: Boolean) = action { keys.forEach { container.messages.starConversation(it, starred) } }
  fun move(keys: Set<String>, category: Category) = action { keys.forEach { container.messages.move(it, category) } }
  fun block(keys: Set<String>) = action {
    keys.forEach {
      container.messages.block(it)
      container.notifier.cancel(it)
    }
  }
  fun mark(keys: Set<String>, read: Boolean) = action {
    keys.forEach {
      container.messages.markConversation(it, read)
      if (read) container.notifier.cancel(it)
    }
    refresh()
  }
  fun markAllRead() = action {
    container.messages.markAllRead()
    container.notifier.cancelMessages()
    refresh()
  }
  fun delete(keys: Set<String>) = action {
    keys.forEach {
      container.writer.delete(container.messages.conversationIds(it))
      container.notifier.cancel(it)
    }
    refresh()
  }

  private fun action(block: suspend () -> Unit) {
    clearSelection()
    viewModelScope.launch(Dispatchers.IO) {
      actionError.value = null
      try {
        block()
      } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
      } catch (_: RuntimeException) {
        actionError.value = "That didn’t work. Check that MsgBox is your default SMS app."
      }
    }
  }

  companion object { const val PAGE = 100 }
}

private data class ThreadQuery(val filter: InboxFilter, val query: String, val limit: Int)
