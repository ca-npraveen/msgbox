package com.inboxsorter.app.domain.classify

import java.util.Locale

sealed interface SenderHeader {
  val normalized: String
  data class PhoneNumber(override val normalized: String) : SenderHeader
  data class ShortCode(override val normalized: String) : SenderHeader
  data class Alphanumeric(val prefix: String?, val core: String, val suffix: String?) : SenderHeader {
    override val normalized = core
  }
  data class Unknown(override val normalized: String) : SenderHeader
}

object SenderHeaderParser {
  private val number = Regex("""\+?\d+""")
  private val header = Regex("""(?:([A-Z]{2})-)?([A-Z0-9]{2,11})(?:-([PSTG]))?""")

  fun parse(address: String): SenderHeader {
    val raw = address.trim()
    val compact = raw.filterNot { it.isWhitespace() || it == '-' }
    if (number.matches(compact)) {
      val digits = compact.trimStart('+')
      if (digits.length >= 10) {
        val normalized = when {
          compact.startsWith('+') -> compact
          digits.length == 10 -> "+91$digits"
          digits.length == 11 && digits.startsWith('0') -> "+91" + digits.drop(1)
          digits.length == 12 && digits.startsWith("91") -> "+$digits"
          else -> compact
        }
        return SenderHeader.PhoneNumber(normalized)
      }
      return if (!compact.startsWith('+') && digits.length in 3..8) {
        SenderHeader.ShortCode(digits)
      } else SenderHeader.Unknown(raw)
    }
    val match = header.matchEntire(raw.uppercase(Locale.ROOT))
    return if (match == null) SenderHeader.Unknown(raw) else SenderHeader.Alphanumeric(
      match.groups[1]?.value, match.groupValues[2], match.groups[3]?.value,
    )
  }
}
