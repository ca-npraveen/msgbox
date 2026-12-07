package com.inboxsorter.app.domain.reminders

import com.inboxsorter.app.domain.finance.AmountParser
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

enum class ReminderKind { BILL, TRAIN, FLIGHT, CUSTOM }

data class ParsedReminder(
  val kind: ReminderKind,
  val key: String,
  val title: String,
  val date: LocalDate,
  val time: LocalTime? = null,
  val amountPaise: Long? = null,
)

object BillParser {
  private val due = Regex("""\b(?:due date|due on|pay by|payment due|last date)\b""", RegexOption.IGNORE_CASE)
  private val amountLabel = Regex("""\btotal\s+(?:amt|amount)\s+due\b""", RegexOption.IGNORE_CASE)
  private val minimum = Regex("""\bmin(?:imum)?\s+(?:amt|amount)\s+due\b""", RegexOption.IGNORE_CASE)
  private val account = Regex("""\b(?:a/c|acct|account|card)\s*[x*]+\s*(\d{3,6})\b""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate, senderKey: String, label: String): ParsedReminder? {
    val match = due.find(body)
    val date = when {
      match != null -> DateTextParser.find(body.substring(match.range.last + 1), smsDate)
      amountLabel.containsMatchIn(body) || minimum.containsMatchIn(body) -> DateTextParser.find(body, smsDate)
      else -> null
    } ?: return null
    val amount = amountLabel.find(body)?.let {
      AmountParser.currencyAmount.find(body.substring(it.range.last + 1).take(32))
        ?.groupValues?.get(1)?.let(AmountParser::parse)
    }
    val lastDigits = account.find(body)?.groupValues?.get(1)?.takeLast(4) ?: "?"
    return ParsedReminder(ReminderKind.BILL, "$senderKey:$lastDigits:$date", "$label bill due", date, amountPaise = amount)
  }
}

object TravelParser {
  private val train = Regex("""\bPNR\s*[:#-]?\s*(\d{10})\b""", RegexOption.IGNORE_CASE)
  private val flight = Regex("""\b(?:PNR|booking ref(?:erence)?)\s*[:#-]?\s*([A-Z0-9]{6})\b""", RegexOption.IGNORE_CASE)
  private val flightNumber = Regex("""\b([A-Z][A-Z0-9]|[0-9][A-Z])\s?\d{2,4}\b""", RegexOption.IGNORE_CASE)
  private val journey = Regex("""\b(?:DOJ|journey date|depart(?:ure)? date)\s*[: -]*""", RegexOption.IGNORE_CASE)
  private val clock = Regex("""\b(\d{1,2}):(\d{2})(?:\s*(AM|PM)\b)?""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate): ParsedReminder? {
    val trainMatch = train.find(body)
    val flightMatch = flight.find(body)
    val kind = when {
      trainMatch != null -> ReminderKind.TRAIN
      flightMatch != null && flightNumber.containsMatchIn(body.replaceRange(flightMatch.range, "")) -> ReminderKind.FLIGHT
      else -> return null
    }
    val reference = (trainMatch ?: flightMatch)?.groupValues?.get(1)?.uppercase(Locale.ROOT) ?: return null
    val dateText = journey.find(body)?.let { body.substring(it.range.last + 1) } ?: body
    val date = DateTextParser.find(dateText, smsDate) ?: return null
    val time = clock.find(dateText)?.let {
      val hour = it.groupValues[1].toInt()
      val minute = it.groupValues[2].toInt()
      val period = it.groupValues[3].uppercase(Locale.ROOT)
      val adjusted = when {
        period.isEmpty() -> hour
        hour !in 1..12 -> return@let null
        period == "PM" -> hour % 12 + 12
        else -> hour % 12
      }
      runCatching { LocalTime.of(adjusted, minute) }.getOrNull()
    }
    val title = if (kind == ReminderKind.TRAIN) "Train journey" else "Flight"
    return ParsedReminder(kind, reference, title, date, time)
  }
}
