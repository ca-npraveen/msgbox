package com.inboxsorter.app.domain.classify

object OtpExtractor {
  private val keyword = Regex(
    """\b(?:otp|one[ -]time password|verification code|security code|passcode|code is|auth code)\b""",
    RegexOption.IGNORE_CASE,
  )
  private val candidate = Regex("""(?<![\p{L}\d*])\d{4,8}(?![\p{L}\d])""")
  private val excluded = Regex(
    """(?:\b(?:Rs\.?|INR)|₹)\s*\d[\d,]*(?:\.\d+)?|[x*]+\s*\d+|\b\d{1,4}[-/]\d{1,2}[-/]\d{2,4}\b|\b\d{1,2}[- ]?[a-z]{3}[- ]?\d{2,4}\b|\+?\d(?:[ -]?\d){9,}""",
    RegexOption.IGNORE_CASE,
  )

  fun extract(body: String): String? {
    val keywords = keyword.findAll(body).toList()
    if (keywords.isEmpty()) return null
    val excludedRanges = excluded.findAll(body).map { it.range }.toList()
    return candidate.findAll(body)
      .filter { match -> excludedRanges.none { match.range.first <= it.last && it.first <= match.range.last } }
      .minByOrNull { match ->
        keywords.minOf { maxOf(0, it.range.first - match.range.last, match.range.first - it.range.last) }
      }
      ?.value
  }
}
