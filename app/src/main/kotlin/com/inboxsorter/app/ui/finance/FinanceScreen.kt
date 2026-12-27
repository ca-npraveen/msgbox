package com.inboxsorter.app.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.inboxsorter.app.data.db.FinanceAccount
import com.inboxsorter.app.data.db.MonthlyTotals
import com.inboxsorter.app.data.repo.FinanceRepository
import com.inboxsorter.app.domain.finance.Direction
import com.inboxsorter.app.ui.theme.EmptyState
import com.inboxsorter.app.ui.theme.creditGreen
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class FinanceUiState(
  val accounts: List<FinanceAccount> = emptyList(), val totals: MonthlyTotals = MonthlyTotals(0, 0),
  val month: YearMonth = YearMonth.now(), val loaded: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(repository: FinanceRepository) : ViewModel() {
  private val month = MutableStateFlow(YearMonth.now())
  val uiState = combine(repository.accounts, month.flatMapLatest { repository.totals(it) }, month) { accounts, totals, shown ->
    FinanceUiState(accounts, totals, shown, true)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceUiState())
  fun changeMonth(by: Long) { month.value = month.value.plusMonths(by) }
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
  if (state.loaded && state.accounts.isEmpty()) {
    EmptyState(Icons.Outlined.AccountBalance, "No bank activity yet", "Balances and spending are read from your bank’s SMS alerts, on this phone only.")
    return
  }
  LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
    item {
      Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { model.changeMonth(-1) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month") }
        Text(state.month.format(DateTimeFormatter.ofPattern("MMMM uuuu")), style = MaterialTheme.typography.titleMedium)
        IconButton(enabled = state.month < YearMonth.now(), onClick = { model.changeMonth(1) }) {
          Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next month")
        }
      }
      Row(Modifier.fillMaxWidth().padding(20.dp, 4.dp, 20.dp, 20.dp)) {
        Total("Spent", state.totals.spent, Modifier.weight(1f))
        Total("Received", state.totals.received, Modifier.weight(1f))
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text("Accounts", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
    items(state.accounts, key = { it.accountKey }) { account ->
      Row(Modifier.fillMaxWidth().clickable { open(account.accountKey) }.padding(20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(account.bankLabel, style = MaterialTheme.typography.titleMedium)
          Text(account.last4?.let { "Ending $it" } ?: "Account number not given", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (account.balancePaise != null && account.balanceDate != null) Column(horizontalAlignment = Alignment.End) {
          Text(rupees(account.balancePaise), style = MaterialTheme.typography.titleMedium)
          Text("on ${financeDate(account.balanceDate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 8.dp), tint = MaterialTheme.colorScheme.outline)
      }
    }
    item {
      Text("Worked out from SMS alerts, so it can miss activity. Check your bank for exact figures.", Modifier.padding(20.dp, 16.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
private fun Total(label: String, paise: Long, modifier: Modifier) = Column(modifier) {
  Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  Text(rupees(paise), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
}

@Composable
fun AccountScreen(model: AccountViewModel, openMessage: (String) -> Unit) {
  val entries by model.uiState.collectAsStateWithLifecycle()
  LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
    items(entries, key = { it.messageId }) { entry ->
      val debit = entry.direction == Direction.DEBIT.name
      Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open message") { openMessage(entry.normalizedAddress) }.padding(20.dp, 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(entry.counterparty ?: if (entry.mode == "OTHER") (if (debit) "Payment" else "Money in") else entry.mode, style = MaterialTheme.typography.bodyLarge)
          Text(financeDate(entry.dateMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text((if (debit) "−" else "+") + rupees(entry.amountPaise), style = MaterialTheme.typography.titleMedium,
          color = if (debit) MaterialTheme.colorScheme.onSurface else creditGreen)
      }
    }
    if (entries.isNotEmpty() && entries.size % 100 == 0) {
      item { TextButton(onClick = model::more, Modifier.fillMaxWidth()) { Text("Show older transactions") } }
    }
  }
}

fun rupees(paise: Long): String =
  NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN")).format(BigDecimal.valueOf(paise, 2))

private fun financeDate(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
  .format(DateTimeFormatter.ofPattern("d MMM uuuu", Locale.getDefault()))
