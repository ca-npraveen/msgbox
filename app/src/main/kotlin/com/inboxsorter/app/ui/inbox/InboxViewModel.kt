package com.inboxsorter.app.ui.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.data.db.ThreadRow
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

enum class InboxFilter(val title: String, val category: String) {
  PERSONAL("Personal", Category.PERSONAL.name),
  TRANSACTIONS("Transactions", Category.TRANSACTION.name),
  PROMOTIONS("Promotions", Category.PROMOTION.name),
  STARRED("Starred", "STARRED"),
}

data class DisplayThread(val row: ThreadRow, val title: String, val contact: Contact?)
data class InboxUiState(
  val threads: List<DisplayThread> = emptyList(),
  val unread: Set<String> = emptySet(),
  val sync: SyncStatus = SyncStatus(),
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class InboxViewModel(private val container: AppContainer) : ViewModel() {
  val filter = MutableStateFlow(InboxFilter.PERSONAL)
  val search = MutableStateFlow("")
  val actionError = MutableStateFlow<String?>(null)
  private val limit = MutableStateFlow(100)
  private val threads = combine(filter, search.debounce(200), limit) { selected, query, size ->
    Triple(selected, query.trim(), size)
  }.flatMapLatest { (selected, query, size) ->
    val matches = container.contacts.search(query)
    val category = selected.category.takeIf { query.isEmpty() && selected != InboxFilter.STARRED }.orEmpty()
    container.messages.threads(category, selected == InboxFilter.STARRED, query, matches, size)
  }.map { rows ->
    rows.map { row ->
      val contact = container.contacts.find(row.address)
      val title = contact?.name?.takeIf(String::isNotBlank) ?: container.messages.label(row.address)
      DisplayThread(row, title.ifBlank { "Unknown sender" }, contact)
    }
  }.flowOn(Dispatchers.IO)

  val uiState = combine(threads, container.messages.unreadCategories, container.messages.syncStatus) { rows, unread, sync ->
    InboxUiState(rows, unread.toSet(), sync)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState())

  fun loadMore() { limit.value += 100 }
  fun refresh() = container.messages.refresh()
  fun star(row: ThreadRow) = action { container.messages.starConversation(row.normalizedAddress, !row.starred) }
  fun move(row: ThreadRow, category: Category) = action { container.messages.move(row.normalizedAddress, category) }
  fun block(row: ThreadRow) = action { container.messages.block(row.normalizedAddress) }
  fun mark(row: ThreadRow) = action {
    container.writer.markRead(container.messages.conversationIds(row.normalizedAddress), row.unread > 0)
    refresh()
  }
  fun delete(row: ThreadRow) = action {
    container.writer.delete(container.messages.conversationIds(row.normalizedAddress))
    refresh()
  }

  private fun action(block: suspend () -> Unit) {
    viewModelScope.launch {
      actionError.value = null
      try {
        block()
      } catch (_: RuntimeException) {
        actionError.value = "Couldn’t update the conversation"
      }
    }
  }
}
