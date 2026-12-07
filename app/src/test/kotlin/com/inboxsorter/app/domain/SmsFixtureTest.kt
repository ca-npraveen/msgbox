package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.classify.Category
import com.inboxsorter.app.domain.classify.MessageClassifier
import com.inboxsorter.app.domain.classify.SenderHeaderParser
import com.inboxsorter.app.domain.finance.AmountParser
import com.inboxsorter.app.domain.finance.TransactionParser
import com.inboxsorter.app.domain.reminders.BillParser
import com.inboxsorter.app.domain.reminders.TravelParser
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class SmsFixtureTest(private val case: SmsCase) {
  @Test
  fun matchesAllExpectations() {
    val sender = case.fields.getValue("sender")
    val body = case.fields.getValue("body")
    val classification = MessageClassifier.classify(sender, body)
    val date = case.fields["date"]?.let(LocalDate::parse) ?: LocalDate.of(2026, 11, 1)
    val transaction = if (classification.category == Category.TRANSACTION && classification.otpCode == null) {
      TransactionParser.parse(sender, body)
    } else null
    val core = SenderHeaderParser.parse(sender).normalized
    val reminder = TravelParser.parse(body, date) ?: BillParser.parse(body, date, core, core)

    for ((key, expected) in case.fields.filterKeys { it.startsWith("expect.") }) {
      when (key) {
        "expect.category" -> assertEquals(key, expected, classification.category.name)
        "expect.otp" -> assertEquals(key, expected, classification.otpCode ?: "none")
        "expect.txn" -> if (expected == "none") {
          assertEquals(key, null, transaction)
        } else {
          val (direction, amount, last4, balance) = expected.split(' ')
          requireNotNull(transaction) { "Expected a transaction" }
          assertEquals(key, direction, transaction.direction.name)
          assertEquals(key, AmountParser.parse(amount), transaction.amountPaise)
          assertEquals(key, last4.substringAfter('=').takeUnless { it == "none" }, transaction.last4)
          assertEquals(key, AmountParser.parse(balance.substringAfter('=')), transaction.balancePaise)
        }
        "expect.reminder" -> if (expected == "none") {
          assertEquals(key, null, reminder)
        } else {
          val fields = expected.split(' ')
          requireNotNull(reminder) { "Expected a reminder" }
          assertEquals(key, fields[0], reminder.kind.name)
          assertEquals(key, LocalDate.parse(fields[1]), reminder.date)
          fields.getOrNull(2)?.let { assertEquals(key, AmountParser.parse(it.substringAfter('=')), reminder.amountPaise) }
        }
        else -> error("Unknown expectation $key")
      }
    }
  }

  data class SmsCase(val name: String, val fields: Map<String, String>) {
    override fun toString() = name
  }

  companion object {
    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun cases(): List<Array<Any>> {
      val resource = requireNotNull(SmsFixtureTest::class.java.getResource("/fixtures"))
      val files = File(resource.toURI()).listFiles { file -> file.extension == "txt" }.orEmpty()
      val cases = files.sortedBy { it.name }.flatMap { file ->
        val rows = file.readLines()
        val starts = rows.indices.filter { rows[it].startsWith("### case:") }
        starts.mapIndexed { index, start ->
          val name = rows[start].substringAfter(':').trim()
          val end = starts.getOrElse(index + 1) { rows.size }
          val fields = linkedMapOf<String, String>()
          var key: String? = null
          for (line in rows.subList(start + 1, end)) {
            val field = line.substringBefore(':')
            when {
              line.isBlank() || line.startsWith('#') -> Unit
              line.contains(':') && (field in setOf("sender", "body", "date") || field.startsWith("expect.")) -> {
                key = field
                val value = line.substringAfter(':').removePrefix(" ")
                fields[field] = if (field.startsWith("expect.")) value.substringBefore(" #").trim() else value
              }
              key == "body" -> fields["body"] = fields.getValue("body") + "\n" + line
              else -> error("Invalid fixture line in $name")
            }
          }
          require(fields.keys.any { it.startsWith("expect.") }) { "No expectations in $name" }
          arrayOf<Any>(SmsCase(name, fields))
        }
      }
      require(cases.isNotEmpty()) { "No SMS fixtures found" }
      return cases
    }
  }
}
