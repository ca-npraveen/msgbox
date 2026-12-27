package com.inboxsorter.app.ui.nav

import android.app.role.RoleManager
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.MainActivity
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class InboxNavigationTest {
  @get:Rule val compose = createAndroidComposeRule<MainActivity>()

  /** Without the default-SMS role only the welcome screen may show; with it, every tab opens. */
  @Test
  fun showsWelcomeUntilDefaultThenSwitchesTabs() {
    val isDefault = compose.activity.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_SMS)
    if (!isDefault) {
      compose.onNode(hasText("Set as default SMS app") and hasClickAction()).assertExists()
      compose.onNode(hasText("Finance") and hasClickAction()).assertDoesNotExist()
      return
    }
    val selected = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
    for (label in listOf("Reminders", "Finance", "Messages")) {
      compose.onNode(hasText(label) and hasClickAction()).performClick()
      compose.onNode(hasText(label) and selected).assertIsSelected()
    }
  }

  @Test
  fun mainActivityCanLaunchAnActivityResultContract() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val monitor = instrumentation.addMonitor(ComposeActivity::class.java.name, null, false)
    val launcher = compose.runOnUiThread {
      compose.activity.activityResultRegistry.register(
        "compose-launch-regression",
        ActivityResultContracts.StartActivityForResult(),
      ) {}
    }
    try {
      compose.runOnUiThread {
        launcher.launch(Intent(compose.activity, ComposeActivity::class.java))
      }
      val launched = instrumentation.waitForMonitorWithTimeout(monitor, 10_000)
      assertNotNull("The activity-result launch should open ComposeActivity", launched)
      compose.runOnUiThread { launched?.finish() }
    } finally {
      instrumentation.removeMonitor(monitor)
      compose.runOnUiThread { launcher.unregister() }
    }
  }
}
