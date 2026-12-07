package com.inboxsorter.app.domain.reminders

import java.time.LocalDate
import java.time.Month
import java.util.Locale

object DateTextParser {
  private val numeric = Regex("""(?<!\d)(\d{1,2})([-/])(\d{2})\2(\d{4}|\d{2})(?!\d)""")
  private val named = Regex("""(?<!\w)(\d{1,2})[- ]?(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)(?:[- ]?(\d{4}|\d{2})(?!\d))?(?!\w)""", RegexOption.IGNORE_CASE)
  private val months = Month.entries.associateBy { it.name.take(3).lowercase(Locale.ROOT) }

  fun find(text: String, smsDate: LocalDate): LocalDate? {
    val numbers = numeric.findAll(text).mapNotNull {
      date(year(it.groupValues[4]), it.groupValues[3].toInt(), it.groupValues[1].toInt())
        ?.let { value -> it.range.first to value }
    }
    val names = named.findAll(text).mapNotNull {
      val month = months[it.groupValues[2].lowercase(Locale.ROOT)]?.value ?: return@mapNotNull null
      val day = it.groupValues[1].toInt()
      val year = it.groupValues[3]
      val value = if (year.isNotEmpty()) date(year(year), month, day) else {
        (smsDate.year..smsDate.year + 8).firstNotNullOfOrNull { candidate ->
          date(candidate, month, day)?.takeUnless { value -> value.isBefore(smsDate) }
        }
      }
      value?.let { value -> it.range.first to value }
    }
    return (numbers + names).minByOrNull { it.first }?.second
  }

  private fun year(text: String): Int = text.toInt() + if (text.length == 2) 2000 else 0
  private fun date(year: Int, month: Int, day: Int) = runCatching { LocalDate.of(year, month, day) }.getOrNull()
}
