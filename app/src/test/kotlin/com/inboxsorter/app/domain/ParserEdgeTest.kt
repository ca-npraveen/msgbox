package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.MessageClassifier
import com.inboxsorter.app.domain.classify.OtpExtractor
import com.inboxsorter.app.domain.classify.SenderHeader
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.domain.finance.AmountParser
import com.inboxsorter.app.domain.finance.TransactionParser
import com.inboxsorter.app.domain.offers.OfferParser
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

  @Test fun namesThePersonOrShopOnTheOtherSide() {
    fun party(body: String) = TransactionParser.parse("AB-NAME-T", body)?.counterparty
    assertEquals("DEMO EMPLOYER", party("Rs.25,000.00 credited to A/c XX1234 on 27-12-26 by NEFT from DEMO EMPLOYER. Avl bal Rs.37,550.00"))
    assertEquals("CORNER STORE", party("A/C X1234 debited by 500.0 on date 02Nov26 trf to CORNER STORE Refno 6307"))
    assertEquals("RAVI KUMAR", party("Acct XX123 debited for Rs 500 on 02-Nov-26; RAVI KUMAR credited. UPI:6307"))
    assertEquals("CITY PHARMACY", party("Sent Rs.250 From Sample Bank A/C *1234 To CITY PHARMACY On 02/11/26"))
    assertEquals("BOOK WORLD", party("INR 1,499 spent on Card XX4321 on 02-Nov-26 at BOOK WORLD. Avl Lmt: INR 85,000"))
  }

  @Test fun picksTheAmountNextToTheActionWhenSeveralArePresent() {
    val parsed = TransactionParser.parse("AB-NAME-T", "Rs.500 debited from A/c XX1234. A charge of Rs.5 applies next month on your plan.")
    assertEquals(50000L, parsed?.amountPaise)
  }

  @Test fun refundOfAFailedPaymentIsACredit() {
    val parsed = TransactionParser.parse("AB-NAME-T", "Rs.500 refunded to A/c XX1234 for your failed UPI payment.")
    assertEquals("CREDIT", parsed?.direction?.name)
  }

  @Test fun datesSupportLongNamesAndSingleDigits() {
    val source = LocalDate.of(2026, 1, 1)
    val cases = mapOf(
      "15 December 2026" to LocalDate.of(2026, 12, 15), "5 Sept 26" to LocalDate.of(2026, 9, 5),
      "5/1/26" to LocalDate.of(2026, 1, 5), "05-1-2026" to LocalDate.of(2026, 1, 5),
      "2026-03-09" to LocalDate.of(2026, 3, 9), "December 15, 2026" to LocalDate.of(2026, 12, 15),
      "3rd March 2026" to LocalDate.of(2026, 3, 3), "20 Dec 10:30" to LocalDate.of(2026, 12, 20),
    )
    cases.forEach { (text, expected) -> assertEquals(text, expected, DateTextParser.find(text, source)) }
  }

  @Test fun travelPrefersTheJourneyDateAndDepartureTime() {
    val source = LocalDate.of(2026, 12, 1)
    val flight = TravelParser.parse("Booked 01-12-26 09:00. PNR ABC123, 6E 205 travel on 15 Dec 26, arrives 21:00, departs 19:05", source)
    assertEquals(LocalDate.of(2026, 12, 15), flight?.date)
    assertEquals(LocalTime.of(19, 5), flight?.time)
    assertNull(TravelParser.parse("Check PNR status for train on 15 Dec 26 at RS 500", source))
  }

  @Test fun offersNeedACodeOrADiscount() {
    val source = LocalDate.of(2026, 12, 1)
    val offer = OfferParser.parse("Flat 60% off on shoes! Use code SAVE60. Valid till 31 Dec 2026. T&C apply", source)
    assertEquals("SAVE60", offer?.code)
    assertEquals("Flat 60% off", offer?.headline)
    assertEquals(LocalDate.of(2026, 12, 31), offer?.expires)
    assertEquals("₹200 off", OfferParser.parse("Get ₹200 off today", source)?.headline)
    assertNull(OfferParser.parse("Our new store is open. Use code to enter", source))
  }

  @Test fun otpIgnoresSafetyWarningsButKeepsRealCodes() {
    assertNull(OtpExtractor.extract("Rs.750 debited. Ref 45678901. Do not share your OTP with anyone."))
    assertEquals("123456", OtpExtractor.extract("Do not share OTP 123456 with anyone."))
    assertEquals("482913", OtpExtractor.extract("482913 is your OTP. Never share it."))
  }
}
