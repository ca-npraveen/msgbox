package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.reminders.AutoReminderAge
import com.inboxsorter.app.domain.reminders.BillParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoReminderAgeTest {
  private val now = Instant.parse("2026-12-07T03:30:00Z")
  private val zone = ZoneId.of("Asia/Kolkata")

  @Test fun oldBillDoesNotGenerateAReminder() {
    val bill = requireNotNull(BillParser.parse(
      "Payment due date 15-Dec-24", LocalDate.of(2024, 12, 7), "BILLER", "Biller",
    ))
    assertNull(AutoReminderAge.dueIfRecent(bill, zone, now))
  }

  @Test fun billDueNextWeekStillGeneratesAReminder() {
    val bill = requireNotNull(BillParser.parse(
      "Payment due date 14-Dec-26", LocalDate.of(2026, 12, 7), "BILLER", "Biller",
    ))
    assertEquals(LocalDate.of(2026, 12, 14), AutoReminderAge.dueIfRecent(bill, zone, now)?.toLocalDate())
  }
}
