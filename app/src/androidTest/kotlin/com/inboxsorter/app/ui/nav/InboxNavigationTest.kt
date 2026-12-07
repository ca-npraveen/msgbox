package com.inboxsorter.app.ui.nav

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.inboxsorter.app.MainActivity
import org.junit.Rule
import org.junit.Test

class InboxNavigationTest {
  @get:Rule val compose = createAndroidComposeRule<MainActivity>()

  @Test
  fun opensMessagesAndSwitchesTabs() {
    compose.onNode(hasText("Messages") and hasClickAction()).assertIsSelected()

    for (label in listOf("Reminders", "Finance", "Messages")) {
      val tab = compose.onNode(hasText(label) and hasClickAction())
      tab.performClick()
      tab.assertIsSelected()
    }
  }
}
