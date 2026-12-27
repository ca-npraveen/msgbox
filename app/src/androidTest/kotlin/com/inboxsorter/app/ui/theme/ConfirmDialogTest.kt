package com.inboxsorter.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConfirmDialogTest {
  @get:Rule val compose = createComposeRule()

  /** Closing first would clear the selection, and "Delete" would then delete nothing. */
  @Test
  fun actionRunsBeforeTheSelectionIsCleared() {
    var selection by mutableStateOf(setOf("sender"))
    var deleted = emptySet<String>()
    compose.setContent {
      if (selection.isNotEmpty()) ConfirmDialog("Title", "Text", "Delete", { selection = emptySet() }) { deleted = selection }
    }
    compose.onNodeWithText("Delete").performClick()
    compose.waitForIdle()
    assertEquals(setOf("sender"), deleted)
    assertTrue(selection.isEmpty())
  }
}
