package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.text.LinkFinder
import org.junit.Assert.assertEquals
import org.junit.Test

class LinkFinderTest {
  private fun targets(text: String) = LinkFinder.find(text).map { it.target }

  @Test fun findsWebAddressesWithoutTrailingPunctuation() {
    assertEquals(listOf("https://example.com/a?b=1"), targets("See https://example.com/a?b=1."))
    assertEquals(listOf("https://www.example.com"), targets("Visit www.example.com, today"))
    assertEquals(listOf("https://exmpl.in/x9"), targets("Track at exmpl.in/x9"))
  }

  @Test fun findsPhoneNumbersButNotReferencesOrAmounts() {
    assertEquals(listOf("tel:+919876543210", "tel:18001234567"), targets("Call +91 98765 43210 or 1800 123 4567"))
    assertEquals(emptyList<String>(), targets("Ref 630712345678, Rs.5000.00 on 02-11-26. Avl bal 10,432.55"))
    assertEquals(emptyList<String>(), targets("Paid to 9876543210@okbank"))
  }
}
