package com.inboxsorter.app.domain.classify

object OtpExtractor {
  private val keyword = Regex(
    """\b(?:otp|one[ -]time (?:password|pin|code)|verification (?:code|pin)|security code|passcode|login code|activation code|your code|code is|auth(?:entication)? code)\b""",
    RegexOption.IGNORE_CASE,
  )
  private val candidate = Regex("""(?<![\p{L}\d*])(?:\d{4,8}|\d{3}-\d{3})(?![\p{L}\d]|-\d)""")
  private val excluded = Regex(
    """(?:\b(?:Rs\.?|INR)|₹)\s*\d[\d,]*(?:\.\d+)?|[x*]+\s*\d+|\b\d{1,4}[-/]\d{1,2}[-/]\d{2,4}\b|\b\d{1,2}[- ]?[a-z]{3}[- ]?\d{2,4}\b|\+?\d(?:[ -]?\d){9,}""",
    RegexOption.IGNORE_CASE,
  )
  private val warning = Regex(
    """\b(?:do not|don't|don’t|never|pls don't)\b[^.!\r\n]{0,25}\bshare\b[^.!\r\n]*|\bnever (?:asks?|calls?)\b[^.!\r\n]*""",
    RegexOption.IGNORE_CASE,
  )
  private val moneyMoved = Regex("""\b(?:debited|credited|withdrawn|spent|deposited)\b""", RegexOption.IGNORE_CASE)

  fun extract(body: String): String? {
    // Bank alerts end with "never share your OTP". That warning must not turn a payment into an OTP.
    val warned = warning.findAll(body).map { it.range }.toList()
    val all = keyword.findAll(body).map { it.range }.toList()
    val genuine = all.filter { range -> warned.none { range.first in it } }
    val keywords = if (genuine.isEmpty() && !moneyMoved.containsMatchIn(body)) all else genuine
    if (keywords.isEmpty()) return null
    val excludedRanges = excluded.findAll(body).map { it.range }.toList()
    return candidate.findAll(body)
      .filter { match -> excludedRanges.none { match.range.first <= it.last && it.first <= match.range.last } }
      .minByOrNull { match ->
        keywords.minOf { maxOf(0, it.first - match.range.last, match.range.first - it.last) }
      }
      ?.value?.replace("-", "")
  }
}
