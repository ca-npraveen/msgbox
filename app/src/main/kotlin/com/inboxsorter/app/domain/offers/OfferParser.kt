package com.inboxsorter.app.domain.offers

import com.inboxsorter.app.domain.reminders.DateTextParser
import java.time.LocalDate

data class ParsedOffer(val headline: String?, val code: String?, val expires: LocalDate?)

/** Finds coupon codes and discounts inside promotional SMS that are already on the phone. */
object OfferParser {
  // Codes are matched in upper case only, so "use code to" does not turn "to" into a coupon.
  private val labelledCode = Regex("""\b(?i:code|coupon|voucher)\b\s*(?i:is\b)?\s*[:\-]?\s*["'“‘]?([A-Z0-9]{3,15})\b""")
  private val useCode = Regex("""\b(?i:use|apply)\s+["'“‘]?([A-Z][A-Z0-9]{3,14})\b""")
  private val discount = Regex(
    """\b(?:(?:flat|upto|up to|extra|min\.?)\s+)?(?:\d{1,2}\s?%|(?:rs\.?|inr|₹)\s?[0-9][0-9,]*)\s*(?:instant\s+)?(?:off|discount|cashback)\b""",
    RegexOption.IGNORE_CASE,
  )
  private val symbolDiscount = Regex("""₹\s?[0-9][0-9,]*\s*(?:off|discount|cashback)\b""", RegexOption.IGNORE_CASE)
  private val expiry = Regex("""\b(?:valid\s+(?:till|until|upto|up to)|expires?(?:\s+on)?|ends?(?:\s+on)?|till|until|before)\b""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate): ParsedOffer? {
    val code = (labelledCode.findAll(body) + useCode.findAll(body)).map { it.groupValues[1] }
      .firstOrNull { candidate -> candidate.any(Char::isLetter) }
    val headline = (discount.find(body) ?: symbolDiscount.find(body))?.value?.trim()
    if (code == null && headline == null) return null
    val expires = expiry.findAll(body)
      .firstNotNullOfOrNull { DateTextParser.find(body.substring(it.range.last + 1).take(30), smsDate) }
    return ParsedOffer(headline, code, expires)
  }
}
