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
  private const val MAX_AMOUNT_DISTANCE = 60
  private const val NUMBER = """[0-9][0-9,]*(?:\.[0-9]{1,2})?"""

  private val debit = rule("""\b(?:debited|spent|withdrawn|paid|sent|purchase|deducted)\b""")
  private val credit = rule("""\b(?:credited|received|deposited|refund(?:ed)?|reversed)\b""")
  private val strong = rule("""\b(?:debited|credited|spent|withdrawn|deducted|deposited|refunded|reversed)\b""")
  private val notYet = rule("""\b(?:will|to|would|shall|may)\s+be\s+(?:auto[- ]?)?(?:debited|credited|deducted|refunded)\b|\brequested\s+(?:money|payment|rs|inr)""")
  private val failed = rule("""\b(?:declined|failed|unsuccessful)\b|\bnot\s+(?:been\s+)?(?:processed|completed|debited|credited)\b""")
  private val returned = rule("""\b(?:refunded|reversed)\b""")
  private val account = rule(
    """\b(?:a/?c|acct|account|card)\b.{0,20}?(?:(?<![a-z0-9])\d{0,6}[x*]+[\s-]?(\d{3,6})(?!\d)|\bending\s+(?:with\s+|in\s+)?(\d{3,6})(?!\d))""",
  )
  private val balance = rule(
    """(?:\b(?:avl|avbl|avlbl|available|aval|clr)\.?\s*(?:balance|bal|limit|lmt)\b[^0-9]{0,20}|\bbal(?:ance)?\b\s*(?:is|:|-)?\s*(?:rs\.?|inr|₹)\s*)($NUMBER)(?![0-9,.]\d|\d)""",
  )
  private val bareAmount = rule("""^\s*(?:by|for|with)?\s*($NUMBER)(?![0-9,./-]?\d)""")
  private val vpa = rule("""\b([a-z0-9._-]+@[a-z]+)\b""")
  private val payee = rule("""(?:\bat\s+|\bto\s+|\binfo:\s*|\btowards\s+)([^.,;!\r\n]{1,60})""")
  private val payer = rule("""(?:\bfrom\s+|\bby\s+(?!(?:neft|imps|rtgs|upi|cash)\b)|\binfo:\s*)([^.,;!\r\n]{1,60})""")
  private val otherSide = rule(""";\s*([^;.\r\n]{2,40}?)\s+credited\b""")
  private val partyEnd = rule("""\s+(?:on|ref(?:no|erence)?|upi|via|using|avl|dated?|from|thru|through|towards|not you|if not)\b.*$""")
  private val notAParty = rule("""^(?:your|you|a/?c|acct|account|the|block|report|rs|inr|₹|[x*]+\d|\d+(?:\s|$|\d*$)|neft|imps|rtgs|upi|cash|atm)""")
  private val modes = PaymentMode.entries.filterNot { it == PaymentMode.OTHER }.associateWith {
    rule("""\b${it.name.lowercase(Locale.ROOT)}\b""")
  }

  fun parse(address: String, body: String, labels: Map<String, String> = emptyMap()): ParsedTransaction? {
    if (notYet.containsMatchIn(body)) return null
    if (failed.containsMatchIn(body) && !returned.containsMatchIn(body)) return null
    val accountMatch = account.find(body)
    val (direction, keyword) = direction(body, accountMatch?.range) ?: return null

    val mode = modes.entries.firstOrNull { it.value.containsMatchIn(body) }?.key ?: PaymentMode.OTHER
    val vpaMatch = vpa.find(body)
    val looksLikeMoneyMovement = strong.containsMatchIn(body) || accountMatch != null || vpaMatch != null ||
      mode != PaymentMode.OTHER
    if (!looksLikeMoneyMovement) return null

    val balances = balance.findAll(body).toList()
    val amount = amount(body, keyword, balances.map { it.range }) ?: return null
    val core = SenderHeaderParser.parse(address).normalized
    val last4 = accountMatch?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }?.takeLast(4)
    return ParsedTransaction(
      "$core:${last4 ?: "?"}", labels[core] ?: core, last4, direction, amount,
      balances.firstOrNull()?.groupValues?.get(1)?.let(AmountParser::parse),
      vpaMatch?.groupValues?.get(1) ?: party(body, direction), mode,
    )
  }

  /** With both debit and credit words, the one closest to the user's own account describes their side. */
  private fun direction(body: String, account: IntRange?): Pair<Direction, IntRange>? {
    val debits = debit.findAll(body).map { it.range }.toList()
    val credits = credit.findAll(body).map { it.range }.toList()
    if (debits.isEmpty() && credits.isEmpty()) return null
    if (credits.isEmpty()) return Direction.DEBIT to debits.first()
    if (debits.isEmpty()) return Direction.CREDIT to credits.first()
    if (account == null) return null
    val nearestDebit = debits.minBy { distance(it, account) }
    val nearestCredit = credits.minBy { distance(it, account) }
    val debitDistance = distance(nearestDebit, account)
    val creditDistance = distance(nearestCredit, account)
    return when {
      debitDistance < creditDistance -> Direction.DEBIT to nearestDebit
      creditDistance < debitDistance -> Direction.CREDIT to nearestCredit
      else -> null
    }
  }

  private fun amount(body: String, keyword: IntRange, balances: List<IntRange>): Long? {
    val amounts = AmountParser.currencyAmount.findAll(body)
      .filter { match -> balances.none { distance(it, match.range) == 0 } }
      .mapNotNull { match -> AmountParser.parse(match.groupValues[1])?.let { match.range to it } }.toList()
    amounts.map { it.second }.distinct().singleOrNull()?.let { return it }
    if (amounts.isEmpty()) {
      return bareAmount.find(body.substring(keyword.last + 1))?.groupValues?.get(1)?.let(AmountParser::parse)
    }
    val nearest = amounts.groupBy { distance(it.first, keyword) }.minBy { it.key }
    if (nearest.key > MAX_AMOUNT_DISTANCE) return null
    return nearest.value.map { it.second }.distinct().singleOrNull()
  }

  private fun party(body: String, direction: Direction): String? {
    val candidates = if (direction == Direction.DEBIT) otherSide.findAll(body) + payee.findAll(body) else payer.findAll(body)
    return candidates.map { it.groupValues[1].trim().replace(partyEnd, "").trim().take(40) }
      .firstOrNull { it.length >= 2 && !notAParty.containsMatchIn(it) }
  }

  private fun distance(a: IntRange, b: IntRange) = maxOf(0, a.first - b.last, b.first - a.last)

  private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
