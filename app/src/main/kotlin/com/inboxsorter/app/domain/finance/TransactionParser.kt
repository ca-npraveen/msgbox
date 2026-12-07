package com.inboxsorter.app.domain.finance

import com.inboxsorter.app.domain.classify.SenderHeaderParser
import java.util.Locale

enum class Direction { DEBIT, CREDIT }
enum class PaymentMode { UPI, CARD, ATM, NEFT, IMPS, RTGS, OTHER }

data class ParsedTransaction(
  val accountKey: String,
  val bankLabel: String,
  val last4: String?,
  val direction: Direction,
  val amountPaise: Long,
  val balancePaise: Long?,
  val counterparty: String?,
  val mode: PaymentMode,
)

object TransactionParser {
  private val debit = rule("""\b(?:debited|spent|withdrawn|paid|sent|purchase|deducted)\b""")
  private val credit = rule("""\b(?:credited|received|deposited|refund(?:ed)?)\b""")
  private val account = rule("""\b(?:a/c|acct|account|card)[^0-9x*]{0,15}[x*]+\s?(\d{3,6})(?!\d)""")
  private val balance = rule(
    """\b(?:avl|avbl|available|aval)\.?\s*(?:balance|bal|limit)\b[^0-9]{0,12}([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?![0-9,.]\d|\d)""",
  )
  private val vpa = rule("""\b([a-z0-9._-]+@[a-z]+)\b""")
  private val party = rule("""(?:\bat\s+|\bto\s+|\binfo:\s*)([^.,;!\r\n]{1,40})""")
  private val modes = PaymentMode.entries.filterNot { it == PaymentMode.OTHER }.associateWith {
    rule("""\b${it.name.lowercase(Locale.ROOT)}\b""")
  }

  fun parse(address: String, body: String, labels: Map<String, String> = emptyMap()): ParsedTransaction? {
    val hasDebit = debit.containsMatchIn(body)
    val hasCredit = credit.containsMatchIn(body)
    if (hasDebit == hasCredit) return null
    val balanceMatch = balance.find(body)
    val amounts = AmountParser.currencyAmount.findAll(body)
      .filter { balanceMatch == null || it.range.first !in balanceMatch.range }
      .mapNotNull { AmountParser.parse(it.groupValues[1]) }.distinct().toList()
    val amount = amounts.singleOrNull() ?: return null
    val core = SenderHeaderParser.parse(address).normalized
    val last4 = account.find(body)?.groupValues?.get(1)?.takeLast(4)
    return ParsedTransaction(
      "$core:${last4 ?: "?"}", labels[core] ?: core, last4,
      if (hasDebit) Direction.DEBIT else Direction.CREDIT,
      amount, balanceMatch?.groupValues?.get(1)?.let(AmountParser::parse),
      (vpa.find(body) ?: party.find(body))?.groupValues?.get(1)?.trim(),
      modes.entries.firstOrNull { it.value.containsMatchIn(body) }?.key ?: PaymentMode.OTHER,
    )
  }

  private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
