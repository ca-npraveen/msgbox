package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.compose.RecipientNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipientNormalizerTest {
  @Test fun normalizesFormattedPhoneNumbers() {
    val cases = mapOf(
      "+91 98765 43210" to "+919876543210",
      "(098765) 43210" to "09876543210",
      "98765-43210" to "9876543210",
      "9876543210" to "9876543210",
      "+919876543210" to "+919876543210",
      "[98765].43210" to "9876543210",
    )
    cases.forEach { (input, expected) -> assertEquals(input, expected, RecipientNormalizer.normalize(input)) }
  }

  @Test fun rejectsInvalidNumbers() {
    for (recipient in listOf("", "+", "98765+43210", "5555,6666", "5555x6", "*123#", "12")) {
      assertNull(recipient, RecipientNormalizer.normalize(recipient))
    }
  }

  @Test fun readsEveryRecipientFromALinkOnce() {
    assertEquals(listOf("+919876543210", "5556"), RecipientNormalizer.all("+91 98765 43210,5556"))
    assertEquals(listOf("09876543210", "5556"), RecipientNormalizer.all("(098765) 43210;5556; 5556;"))
    assertEquals(listOf("5556"), RecipientNormalizer.all("invalid;5556"))
    assertEquals(emptyList<String>(), RecipientNormalizer.all(""))
  }
}
