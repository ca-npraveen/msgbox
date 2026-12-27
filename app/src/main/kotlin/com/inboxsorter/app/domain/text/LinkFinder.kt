package com.inboxsorter.app.domain.text

data class TextLink(val range: IntRange, val target: String)

/** Finds web addresses and phone numbers. Long reference numbers and account digits are left alone. */
object LinkFinder {
  private val web = Regex("""\b(?:https?://|www\.)[^\s<>"']+|\b(?:[a-z0-9-]+\.)+[a-z]{2,6}/[^\s<>"']+""", RegexOption.IGNORE_CASE)
  private val phone = Regex("""(?<![\w./@-])(?:\+?91[- ]?)?[6-9]\d{4}[ -]?\d{5}(?![\w@]|-\d)|(?<![\w./-])1[89]00[ -]?\d{3}[ -]?\d{3,4}(?!\d)""")

  fun find(text: String): List<TextLink> {
    val links = web.findAll(text).map { match ->
      val address = match.value.trimEnd('.', ',', ')', ';', ':', '!', '?')
      TextLink(match.range.first until match.range.first + address.length,
        if (address.startsWith("http", ignoreCase = true)) address else "https://$address")
    }.toList()
    val numbers = phone.findAll(text)
      .filter { match -> links.none { match.range.first <= it.range.last && it.range.first <= match.range.last } }
      .map { match -> TextLink(match.range, "tel:" + match.value.filter { it.isDigit() || it == '+' }) }
    return (links + numbers).sortedBy { it.range.first }
  }
}
