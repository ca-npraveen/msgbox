package com.inboxsorter.app.data.telephony

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IncomingSmsInsertTest {
  @Test fun successfulInsertIsNotRepeated() = runTest {
    var attempts = 0
    assertEquals(14L, insertIncomingWithRetry { attempts++; 14L })
    assertEquals(1, attempts)
  }

  @Test fun retriesOnceOnNullOrRuntimeFailure() = runTest {
    var attempts = 0
    assertEquals(14L, insertIncomingWithRetry { if (++attempts == 1) null else 14L })
    attempts = 0
    assertEquals(14L, insertIncomingWithRetry { if (++attempts == 1) error("provider failed") else 14L })
    attempts = 0
    assertNull(insertIncomingWithRetry { attempts++; error("provider failed") })
    assertEquals(2, attempts)
  }

  @Test fun cancellationDoesNotTriggerAnotherWrite() = runTest {
    var attempts = 0
    val result = runCatching {
      insertIncomingWithRetry {
        attempts++
        throw CancellationException()
      }
    }
    assertEquals(1, attempts)
    assertEquals(CancellationException::class, result.exceptionOrNull()?.let { it::class })
  }
}
