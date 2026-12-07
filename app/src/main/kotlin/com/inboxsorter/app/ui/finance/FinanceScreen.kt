package com.inboxsorter.app.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.data.db.FinanceAccount
import com.inboxsorter.app.data.db.MonthlyTotals
import com.inboxsorter.app.data.repo.FinanceRepository
import com.inboxsorter.app.domain.finance.Direction
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class FinanceUiState(val accounts: List<FinanceAccount> = emptyList(), val totals: MonthlyTotals = MonthlyTotals(0, 0))

class FinanceViewModel(repository: FinanceRepository) : ViewModel() {
  val uiState = combine(repository.accounts, repository.totals(), ::FinanceUiState)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceUiState())
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(key: String, repository: FinanceRepository) : ViewModel() {
  private val limit = MutableStateFlow(100)
  val uiState = limit.flatMapLatest { repository.entries(key, it) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  fun more() { limit.value += 100 }
}

@Composable
fun FinanceScreen(model: FinanceViewModel, open: (String) -> Unit) {
  val state by model.uiState.collectAsStateWithLifecycle()
  LazyColumn {
    item {
      Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("This month", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Spent ${rupees(state.totals.spent)}")
          Text("Received ${rupees(state.totals.received)}")
        }
        if (state.accounts.isEmpty()) Text("No account activity found in your SMS.")
      }
      HorizontalDivider()
    }
    items(state.accounts, key = { it.accountKey }) { account ->
      Column(Modifier.fillMaxWidth().clickable { open(account.accountKey) }.padding(16.dp)) {
        Text(account.bankLabel + account.last4?.let { " ••$it" }.orEmpty(), style = MaterialTheme.typography.titleMedium)
        if (account.balancePaise != null && account.balanceDate != null) {
          Text("${rupees(account.balancePaise)} as of ${financeDate(account.balanceDate)}")
        } else Text("No balance reported")
      }
      HorizontalDivider()
    }
  }
}

@Composable
fun AccountScreen(model: AccountViewModel) {
  val entries by model.uiState.collectAsStateWithLifecycle()
  LazyColumn {
    items(entries, key = { it.messageId }) { entry ->
      val debit = entry.direction == Direction.DEBIT.name
      Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
          Text(entry.counterparty ?: entry.mode)
          Text(financeDate(entry.dateMillis), style = MaterialTheme.typography.bodySmall)
        }
        Text(
          (if (debit) "−" else "+") + rupees(entry.amountPaise),
          color = if (debit) MaterialTheme.colorScheme.error else Color(0xFF438A58),
        )
      }
      HorizontalDivider()
    }
    if (entries.isNotEmpty() && entries.size % 100 == 0) {
      item { TextButton(onClick = model::more) { Text("Show older transactions") } }
    }
  }
}

fun rupees(paise: Long): String =
  NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN")).format(BigDecimal.valueOf(paise, 2))

private fun financeDate(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
  .format(DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.getDefault()))
