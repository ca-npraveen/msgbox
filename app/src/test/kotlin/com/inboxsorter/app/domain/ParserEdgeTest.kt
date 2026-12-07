package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.MessageClassifier
import com.inboxsorter.app.domain.classify.OtpExtractor
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.domain.finance.AmountParser
import com.inboxsorter.app.domain.finance.TransactionParser
import com.inboxsorter.app.domain.reminders.DateTextParser
import com.inboxsorter.app.domain.reminders.ReminderKind
import com.inboxsorter.app.domain.reminders.TravelParser
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParserEdgeTest {
  @Test fun normalizesNumbersAndGroupsCommercialSenders() {
    val phone = SenderHeader.PhoneNumber("+919876543210")
    for (number in listOf("09876-543210", "+91 98765 43210", "919876543210", "9876543210")) {
      assertEquals(phone, SenderHeaderParser.parse(number))
    }
    assertEquals("KVBANK", SenderHeaderParser.parse("jd-kvbank-t").normalized)
    assertEquals(SenderHeader.ShortCode("12345"), SenderHeaderParser.parse("12345"))
    assertEquals(SenderHeader.Unknown("#"), SenderHeaderParser.parse("#"))
  }

  @Test fun categoriesUseSuffixScoresAndExplicitOverrides() {
    assertEquals(Category.TRANSACTION, MessageClassifier.classify("AB-NAME-G", "Offer").category)
    assertEquals(Category.TRANSACTION, MessageClassifier.classify("12345", "Offer for order").category)
    assertEquals(Category.PERSONAL, MessageClassifier.classify("AB-NAME-P", "Sale", Category.PERSONAL).category)
  }

  @Test fun otpRejectsDatesMaskedAccountsAmountsAndPhoneNumbers() {
    assertNull(OtpExtractor.extract("OTP details: INR 123456, XX12345, 01/11/2026, +91 98765 43210."))
    assertEquals("001234", OtpExtractor.extract("Date 15 DEC 2026. Security code: 001234"))
    assertNull(OtpExtractor.extract("Reference 123456"))
  }

  @Test fun amountsAreExactAndAmbiguousTransactionsAreRejected() {
    assertEquals(50000000L, AmountParser.parse("5,00,000"))
    assertNull(AmountParser.parse("12.999"))
    assertNull(AmountParser.parse("5000000000000000000.99"))
    assertNull(TransactionParser.parse("AB-NAME-T", "Rs.500 debited and INR 500 credited"))
    assertNull(TransactionParser.parse("AB-NAME-T", "Debited. Available balance Rs.500"))
    assertEquals("team@bank", TransactionParser.parse("AB-NAME-T", "₹500 paid via UPI to team@bank")?.counterparty)
  }

  @Test fun datesSupportAllFormatsAndRollOver() {
    val source = LocalDate.of(2026, 12, 7)
    for (date in listOf("05-12-2026", "05/12/2026", "05-12-26", "05/12/26", "05-Dec-26", "05-dec-2026", "05 DEC 2026", "05DEC26")) {
      assertEquals(date, LocalDate.of(2026, 12, 5), DateTextParser.find(date, source))
    }
    assertEquals(LocalDate.of(2027, 12, 5), DateTextParser.find("05 DEC", source))
    assertEquals(LocalDate.of(2028, 2, 29), DateTextParser.find("29 Feb", source))
    assertNull(DateTextParser.find("31-02-26", source))
  }

  @Test fun flightNeedsReferenceNumberAndDate() {
    val source = LocalDate.of(2026, 12, 7)
    val flight = TravelParser.parse("Booking ref: ABC123, flight 6E 205, 15-Dec-26 7:05 PM", source)
    assertEquals(ReminderKind.FLIGHT, flight?.kind)
    assertEquals(LocalTime.of(19, 5), flight?.time)
    assertNull(TravelParser.parse("Booking ref: ABC123, 15-Dec-26", source))
  }
}
