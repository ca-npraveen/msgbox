package com.inboxsorter.app.domain.reminders

import java.time.LocalDate
import java.time.Month
import java.util.Locale

object DateTextParser {
  private const val MONTH =
    "Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|June?|July?|Aug(?:ust)?|Sept?(?:ember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?"
  private val iso = Regex("""(?<!\d)(\d{4})-(\d{2})-(\d{2})(?!\d)""")
  private val numeric = Regex("""(?<!\d)(\d{1,2})([-/])(\d{1,2})\2(\d{4}|\d{2})(?!\d)""")
  private val dayFirst = Regex(
    """(?<!\w)(\d{1,2})(?:st|nd|rd|th)?[-\s/]?($MONTH)(?:[-\s,/']{0,2}(\d{4}|\d{2})(?![\d:]))?(?!\w)""", RegexOption.IGNORE_CASE,
  )
  private val monthFirst = Regex("""\b($MONTH)\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})\b""", RegexOption.IGNORE_CASE)
  private val months = Month.entries.associateBy { it.name.take(3).lowercase(Locale.ROOT) }

  fun find(text: String, smsDate: LocalDate): LocalDate? {
    val found = iso.findAll(text).map {
      it.range.first to date(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
    } + numeric.findAll(text).map {
      it.range.first to date(year(it.groupValues[4]), it.groupValues[3].toInt(), it.groupValues[1].toInt())
    } + dayFirst.findAll(text).map {
      it.range.first to named(it.groupValues[1], it.groupValues[2], it.groupValues[3], smsDate)
    } + monthFirst.findAll(text).map {
      it.range.first to named(it.groupValues[2], it.groupValues[1], it.groupValues[3], smsDate)
    }
    return found.filter { it.second != null }.minByOrNull { it.first }?.second
  }

  private fun named(dayText: String, monthText: String, yearText: String, smsDate: LocalDate): LocalDate? {
    val month = months[monthText.take(3).lowercase(Locale.ROOT)]?.value ?: return null
    val day = dayText.toInt()
    if (yearText.isNotEmpty()) return date(year(yearText), month, day)
    return (smsDate.year..smsDate.year + 8).firstNotNullOfOrNull { candidate ->
      date(candidate, month, day)?.takeUnless { it.isBefore(smsDate) }
    }
  }

  private fun year(text: String): Int = text.toInt() + if (text.length == 2) 2000 else 0
  private fun date(year: Int, month: Int, day: Int) = runCatching { LocalDate.of(year, month, day) }.getOrNull()
}
