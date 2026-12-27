package com.inboxsorter.app.data.db

import android.content.Context
import android.provider.Telephony.Sms
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LargeInboxTest {
  @Test
  fun pagesTwentyThousandMessagesAndAppliesSenderRules() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    try {
      val messages = database.messages()
      for (start in 0 until 20_000 step 500) {
        messages.upsert((start until start + 500).map { index ->
          val key = "sender-${index % 2_000}"
          MessageEntity(
            providerId = index.toLong(), threadId = (index % 2_000).toLong(), address = key,
            normalizedAddress = key, body = "Fixture $index", dateMillis = index.toLong(),
            type = Sms.MESSAGE_TYPE_INBOX, read = false, subId = null, category = "PERSONAL",
            isOtp = false, otpCode = null, starred = false, parserVersion = 3,
          )
        })
      }
      val first = messages.threads("PERSONAL", false, "", emptyList(), 100).first()
      val second = messages.threads("PERSONAL", false, "", emptyList(), 200).first()
      assertEquals(100, first.size)
      assertEquals(200, second.size)
      assertEquals(first, second.take(100))
      assertEquals("Fixture 19999", first.first().body)

      val key = first.first().normalizedAddress
      messages.starConversation(key, true)
      assertEquals(key, messages.threads("", true, "", emptyList(), 100).first().single().normalizedAddress)
      database.senderRules().block(BlockedSender(key, 1))
      assertTrue(messages.threads("", true, "", emptyList(), 100).first().isEmpty())
      // Blocked senders leave the inbox, but their messages stay readable from the Blocked list.
      assertEquals(10, messages.conversation(key, 100).first().size)
    } finally {
      database.close()
    }
  }
}
