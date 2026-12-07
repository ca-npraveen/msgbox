package com.inboxsorter.app.domain.finance

import java.math.BigDecimal

object AmountParser {
  private val decimal = Regex("""(?:\d+|\d{1,3}(?:,\d{3})+|\d{1,2}(?:,\d{2})*,\d{3})(?:\.\d{1,2})?""")
  val currencyAmount = Regex(
    """(?<!\p{L})(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)(?![0-9,.]\d|\d)""",
    RegexOption.IGNORE_CASE,
  )

  fun parse(text: String): Long? {
    val value = text.trim()
    if (!decimal.matches(value)) return null
    return runCatching { BigDecimal(value.replace(",", "")).movePointRight(2).longValueExact() }.getOrNull()
  }
}
