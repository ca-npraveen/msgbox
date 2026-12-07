package com.inboxsorter.app.domain

import com.inboxsorter.app.domain.backup.BackupSms
import com.inboxsorter.app.domain.backup.InboxBackup
import com.inboxsorter.app.domain.backup.RestoreIndex
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupRestoreTest {
  @Test fun preservesSchemaAndDedupesAgainstExistingAndNewlyInsertedMessages() = runTest {
    val original = BackupSms(5, "+919876543210", "Hi", 1000L, 0L, 1, false, true)
    val new = original.copy(id = 6, date = 2000)
    val backup = InboxBackup(1, listOf(original, new), emptyList(), emptyList(), emptyList())
    val json = Json.encodeToString(InboxBackup.serializer(), backup)
    assertEquals(backup, Json.decodeFromString(InboxBackup.serializer(), json))

    val index = RestoreIndex(mutableMapOf(original.key() to 18))
    var writes = 0
    assertEquals(18L, index.resolve(backup.messages[0]) { error("existing SMS must never be inserted") })
    assertEquals(19L, index.resolve(backup.messages[1]) { writes++; 19L })
    assertEquals(19L, index.resolve(new.copy(id = 9)) { error("newly inserted SMS must not be duplicated") })
    assertEquals(1, writes)
  }
}
