package com.inboxsorter.app.domain.reminders

import com.inboxsorter.app.domain.finance.AmountParser
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

enum class ReminderKind { BILL, TRAIN, FLIGHT, BUS, MOVIE, BOOKING, CUSTOM }

data class ParsedReminder(
  val kind: ReminderKind,
  val key: String,
  val title: String,
  val date: LocalDate,
  val time: LocalTime? = null,
  val amountPaise: Long? = null,
)

/** Tries every automatic reminder, most specific first. */
object ReminderFinder {
  fun find(body: String, smsDate: LocalDate, senderKey: String, label: String): ParsedReminder? =
    TravelParser.parse(body, smsDate)
      ?: BillParser.parse(body, smsDate, senderKey, label)
      ?: BookingParser.parse(body, smsDate, senderKey, label)
}

internal val cancelled = Regex("""\b(?:cancell?ed|cancellation)\b""", RegexOption.IGNORE_CASE)

internal object ClockParser {
  private val clock = Regex("""\b(\d{1,2})[:.](\d{2})\s*(?:hrs\b|(AM|PM)\b)?""", RegexOption.IGNORE_CASE)
  private val hourOnly = Regex("""\b(\d{1,2})\s*(AM|PM)\b""", RegexOption.IGNORE_CASE)

  fun find(text: String): LocalTime? =
    clock.findAll(text).firstNotNullOfOrNull { time(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
      ?: hourOnly.findAll(text).firstNotNullOfOrNull { time(it.groupValues[1], "0", it.groupValues[2]) }

  private fun time(hourText: String, minuteText: String, period: String): LocalTime? {
    val hour = hourText.toInt()
    val adjusted = when {
      period.isEmpty() -> hour
      hour !in 1..12 -> return null
      period.equals("PM", ignoreCase = true) -> hour % 12 + 12
      else -> hour % 12
    }
    return runCatching { LocalTime.of(adjusted, minuteText.toInt()) }.getOrNull()
  }
}

object BillParser {
  private val due = Regex("""\b(?:due date|due on|due by|pay by|payment due|last date)\b""", RegexOption.IGNORE_CASE)
  private val amountLabel = Regex("""\btotal\s+(?:(?:amt|amount|payment)\s+)?due\b""", RegexOption.IGNORE_CASE)
  private val minimum = Regex("""\bmin(?:imum)?\s+(?:(?:amt|amount|payment)\s+)?due\b""", RegexOption.IGNORE_CASE)
  private val alreadyPaid = Regex("""\bpayment\b.{0,40}\b(?:received|successful)\b|\bthank you for\b.{0,20}\bpayment\b""", RegexOption.IGNORE_CASE)
  private val account = Regex("""\b(?:a/?c|acct|account|card)\b.{0,20}?(?<![a-z0-9])[x*]+\s*(\d{3,6})\b""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate, senderKey: String, label: String): ParsedReminder? {
    if (alreadyPaid.containsMatchIn(body)) return null
    val match = due.find(body)
    val date = when {
      match != null -> DateTextParser.find(body.substring(match.range.last + 1), smsDate)
      amountLabel.containsMatchIn(body) || minimum.containsMatchIn(body) -> DateTextParser.find(body, smsDate)
      else -> null
    } ?: return null
    val labelled = amountLabel.find(body)?.let {
      AmountParser.currencyAmount.find(body.substring(it.range.last + 1).take(32))
        ?.groupValues?.get(1)?.let(AmountParser::parse)
    }
    val only = AmountParser.currencyAmount.findAll(body).mapNotNull { AmountParser.parse(it.groupValues[1]) }
      .distinct().toList().singleOrNull()
    val lastDigits = account.find(body)?.groupValues?.get(1)?.takeLast(4) ?: "?"
    return ParsedReminder(
      ReminderKind.BILL, "$senderKey:$lastDigits:$date", "$label bill due", date, amountPaise = labelled ?: only,
    )
  }
}

object TravelParser {
  private val train = Regex("""\bPNR\s*(?:no\.?)?\s*[:#-]?\s*(\d{10})\b""", RegexOption.IGNORE_CASE)
  // The reference itself must be upper case, otherwise "PNR status" reads as a booking.
  private val flight = Regex("""\b(?i:PNR|booking ref(?:erence)?)\s*(?i:no\.?|is)?\s*[:#-]?\s*([A-Z0-9]{6})\b""")
  private val flightNumber = Regex("""\b([A-Z][A-Z0-9]|[0-9][A-Z])[\s-]?\d{2,4}\b""")
  private val notAnAirline = setOf("RS", "NO", "ON", "AT", "AM", "PM", "TO", "BY", "ID", "IN", "OF", "OR")
  private val journey = Regex("""\b(?:DOJ|journey date|date of journey|depart(?:ure)? date)\s*[: -]*""", RegexOption.IGNORE_CASE)
  private val travelWord = Regex("""\b(?:journey|travel|departure|departs|departing|dep|on)\b""", RegexOption.IGNORE_CASE)
  private val departs = Regex("""\b(?:dep(?:arture|arts|arting)?|leaves)\b""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate): ParsedReminder? {
    if (cancelled.containsMatchIn(body)) return null
    val trainMatch = train.find(body)
    val flightMatch = flight.find(body)
    val kind = when {
      trainMatch != null -> ReminderKind.TRAIN
      flightMatch != null && hasFlightNumber(body.replaceRange(flightMatch.range, " ")) -> ReminderKind.FLIGHT
      else -> return null
    }
    val reference = (trainMatch ?: flightMatch)?.groupValues?.get(1)?.uppercase(Locale.ROOT) ?: return null
    val tails = (journey.findAll(body) + travelWord.findAll(body)).map { body.substring(it.range.last + 1) } + body
    val dateText = tails.firstOrNull { DateTextParser.find(it, smsDate) != null } ?: return null
    val date = DateTextParser.find(dateText, smsDate) ?: return null
    val time = departs.findAll(body).firstNotNullOfOrNull { ClockParser.find(body.substring(it.range.last + 1)) }
      ?: ClockParser.find(dateText)
    val title = if (kind == ReminderKind.TRAIN) "Train journey" else "Flight"
    return ParsedReminder(kind, reference, title, date, time)
  }

  private fun hasFlightNumber(text: String) = flightNumber.findAll(text).any { it.groupValues[1] !in notAnAirline }
}

/** Movies, buses, and other dated bookings. Needs a confirmation word and a date, so chatter is ignored. */
object BookingParser {
  private val confirmed = Regex("""\b(?:confirmed|confirmation|booked|scheduled|reserved|booking id|ticket)\b""", RegexOption.IGNORE_CASE)
  private val bus = Regex("""\bbus\b|\bboarding point\b""", RegexOption.IGNORE_CASE)
  private val movie = Regex("""\b(?:movie|cinemas?|showtime|show time|screen|audi)\b""", RegexOption.IGNORE_CASE)
  private val booking = Regex("""\b(?:appointment|reservation|check-?in|table for|consultation)\b""", RegexOption.IGNORE_CASE)

  fun parse(body: String, smsDate: LocalDate, senderKey: String, label: String): ParsedReminder? {
    if (!confirmed.containsMatchIn(body) || cancelled.containsMatchIn(body)) return null
    val (kind, title) = when {
      bus.containsMatchIn(body) -> ReminderKind.BUS to "Bus journey"
      movie.containsMatchIn(body) -> ReminderKind.MOVIE to "Movie"
      booking.containsMatchIn(body) -> ReminderKind.BOOKING to "Booking with $label"
      else -> return null
    }
    val date = DateTextParser.find(body, smsDate) ?: return null
    val time = ClockParser.find(body)
    return ParsedReminder(kind, "$senderKey:$date:${time ?: "?"}", title, date, time)
  }
}
