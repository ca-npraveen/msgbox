package com.inboxsorter.app.domain.reminders

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object AutoReminderAge {
  fun cutoffMillis(now: Instant): Long = now.minus(1, ChronoUnit.DAYS).toEpochMilli()

  fun dueIfRecent(reminder: ParsedReminder, zone: ZoneId, now: Instant) =
    reminder.date.atTime(reminder.time ?: LocalTime.of(9, 0)).atZone(zone)
      .takeIf { it.toInstant().toEpochMilli() >= cutoffMillis(now) }
}
