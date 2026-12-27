package com.inboxsorter.app.data.telephony

import kotlinx.coroutines.CancellationException

internal suspend fun insertIncomingWithRetry(insert: suspend () -> Long?): Long? {
  repeat(2) {
    val id = try {
      insert()
    } catch (error: CancellationException) {
      throw error
    } catch (_: RuntimeException) {
      null
    }
    if (id != null) return id
  }
  return null
}
