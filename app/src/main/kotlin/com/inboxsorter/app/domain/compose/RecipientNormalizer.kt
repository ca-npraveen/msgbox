package com.inboxsorter.app.domain.compose

object RecipientNormalizer {
  private val phoneNumber = Regex("""\+?[0-9]{3,15}""")

  fun normalize(input: String): String? {
    val compact = input.filterNot { it.isWhitespace() || it in "()[]{}.-" }
    return compact.takeIf(phoneNumber::matches)
  }

  /** Splits a list separated by commas or semicolons, skipping anything that is not a number. */
  fun all(input: String): List<String> = input.split(',', ';').mapNotNull(::normalize).distinct()
}
