package com.inboxsorter.app.ui.nav

import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.inboxsorter.app.App
import com.inboxsorter.app.AppContainer
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.ui.conversation.ConversationScreen
import com.inboxsorter.app.ui.conversation.ConversationViewModel
import com.inboxsorter.app.ui.finance.*
import com.inboxsorter.app.ui.inbox.InboxScreen
import com.inboxsorter.app.ui.inbox.InboxViewModel
import com.inboxsorter.app.ui.offers.OffersScreen
import com.inboxsorter.app.ui.onboarding.WelcomeScreen
import com.inboxsorter.app.ui.onboarding.missingPermissions
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import com.inboxsorter.app.ui.reminders.ReminderViewModel
import com.inboxsorter.app.ui.reminders.RemindersScreen
import com.inboxsorter.app.ui.scheduled.ScheduledScreen
import com.inboxsorter.app.ui.settings.AboutScreen
import com.inboxsorter.app.ui.settings.BlockedScreen
import com.inboxsorter.app.ui.settings.SettingsScreen
import com.inboxsorter.app.ui.theme.ScreenBar
import java.io.IOException
import kotlinx.coroutines.launch

private enum class InboxTab(val route: String, val label: String, val icon: ImageVector) {
  Messages("messages", "Messages", Icons.AutoMirrored.Outlined.Message),
  Reminders("reminders", "Reminders", Icons.Outlined.Event),
  Finance("finance", "Finance", Icons.Outlined.AccountBalanceWallet),
}

@Composable
fun InboxNavigation(openedAddress: String? = null, onAddressConsumed: () -> Unit = {}) {
  val container = (LocalContext.current.applicationContext as App).container
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    // Google Play allows SMS access only while MsgBox is the default SMS app, so nothing is shown before that.
    if (rememberSmsRole(container)) MainScreens(container, openedAddress, onAddressConsumed)
    else Box(Modifier.safeDrawingPadding()) { WelcomeScreen(container) }
  }
}

@Composable
private fun MainScreens(container: AppContainer, openedAddress: String?, onAddressConsumed: () -> Unit) {
  val context = LocalContext.current
  val window = LocalActivity.current?.window
  val inbox: InboxViewModel = viewModel { InboxViewModel(container) }
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val route = backStackEntry?.destination?.route ?: InboxTab.Messages.route
  val onTab = InboxTab.entries.any { it.route == route }
  val selection by inbox.selected.collectAsStateWithLifecycle()
  val preferences by container.settings.config.collectAsStateWithLifecycle(initialValue = null)
  val scope = rememberCoroutineScope()
  var askedPermissions by rememberSaveable { mutableStateOf(false) }
  val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { inbox.refresh() }
  LaunchedEffect(Unit) {
    val missing = missingPermissions(context)
    if (!askedPermissions && missing.isNotEmpty()) permissions.launch(missing)
    askedPermissions = true
  }

  val financeVisible = route == "finance" || route == "finance/{account}"
  var financeUnlocked by remember { mutableStateOf(false) }
  var authenticationFailed by remember { mutableStateOf(false) }
  var financePromptPending by rememberSaveable { mutableStateOf(false) }
  var pendingLockChange by rememberSaveable { mutableStateOf<Boolean?>(null) }
  var lockChangeError by remember { mutableStateOf<String?>(null) }
  val authenticate = rememberFinanceAuthentication { success ->
    financePromptPending = false
    val desiredLock = pendingLockChange
    pendingLockChange = null
    if (desiredLock != null) {
      if (success) scope.launch {
        try {
          container.settings.setFinanceLock(desiredLock)
        } catch (_: IOException) {
          lockChangeError = "Couldn’t save the Finance lock setting."
        }
      } else lockChangeError = "Authentication did not complete. Set up a screen lock or biometrics and try again."
    } else if (financeVisible) {
      financeUnlocked = success
      authenticationFailed = !success
    }
  }
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { financeUnlocked = false }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { inbox.refresh() }
  LaunchedEffect(financeVisible) {
    if (!financeVisible) {
      financeUnlocked = false
      authenticationFailed = false
    }
  }
  DisposableEffect(window, financeVisible, preferences?.financeLock) {
    val secure = financeVisible && preferences?.financeLock != false
    if (secure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    onDispose { if (secure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
  }
  val financeAllowed = preferences?.let { !it.financeLock || financeUnlocked } == true
  val requestFinance: () -> Unit = {
    if (!financePromptPending) {
      financePromptPending = true
      authenticationFailed = false
      authenticate()
    }
  }
  val changeFinanceLock: (Boolean) -> Unit = { enabled ->
    if (!financePromptPending) {
      pendingLockChange = enabled
      financePromptPending = true
      lockChangeError = null
      authenticate()
    }
  }
  fun openTab(tab: InboxTab) {
    navController.navigate(tab.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }
  fun open(screen: String) { navController.navigate(screen) { launchSingleTop = true } }
  fun conversation(address: String) = open("conversation/${Uri.encode(address)}")
  val back: () -> Unit = { navController.popBackStack() }
  LaunchedEffect(openedAddress) {
    if (!openedAddress.isNullOrBlank()) {
      // A chat opened from a notification replaces the one on screen instead of stacking on it.
      navController.popBackStack(InboxTab.Messages.route, inclusive = false)
      conversation(openedAddress)
      onAddressConsumed()
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    floatingActionButton = {
      if (route == InboxTab.Messages.route && selection.isEmpty()) FloatingActionButton(
        onClick = { context.startActivity(Intent(context, ComposeActivity::class.java)) },
        containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
      ) { Icon(Icons.Outlined.Edit, "New message") }
    },
    bottomBar = {
      if (onTab) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        InboxTab.entries.forEach { tab ->
          NavigationBarItem(route == tab.route, onClick = { if (route != tab.route) openTab(tab) },
            icon = { Icon(tab.icon, null) }, label = { Text(tab.label) })
        }
      }
    },
  ) { padding ->
    val bottom = if (onTab) Modifier else Modifier.navigationBarsPadding()
    NavHost(navController, InboxTab.Messages.route, Modifier.padding(padding).consumeWindowInsets(padding).then(bottom)) {
      composable(InboxTab.Messages.route) {
        InboxScreen(inbox, ::conversation, { open("offers") }, { open("scheduled") }, { open("blocked") }, { open("settings") })
      }
      composable(InboxTab.Reminders.route) {
        val reminders: ReminderViewModel = viewModel { ReminderViewModel(container.reminders) }
        RemindersScreen(reminders, ::conversation)
      }
      composable(InboxTab.Finance.route) {
        Column {
          ScreenBar("Finance")
          if (financeAllowed) {
            val finance: FinanceViewModel = viewModel { FinanceViewModel(container.finance) }
            FinanceScreen(finance) { open("finance/${Uri.encode(it)}") }
          } else if (preferences != null) FinanceLocked(requestFinance, authenticationFailed)
        }
      }
      composable("finance/{account}") { entry ->
        val key = entry.arguments?.getString("account") ?: return@composable
        Column {
          ScreenBar("Account activity", back)
          if (financeAllowed) {
            val account: AccountViewModel = viewModel { AccountViewModel(key, container.finance) }
            AccountScreen(account, ::conversation)
          } else if (preferences != null) FinanceLocked(requestFinance, authenticationFailed)
        }
      }
      composable("conversation/{address}") { entry ->
        val key = entry.arguments?.getString("address") ?: return@composable
        val model: ConversationViewModel = viewModel { ConversationViewModel(key, container) }
        ConversationScreen(model, container, back) { open("scheduled") }
      }
      composable("offers") { OffersScreen(container.offers, back, ::conversation) }
      composable("scheduled") { ScheduledScreen(container, back) }
      composable("blocked") { BlockedScreen(container, back, ::conversation) }
      composable("settings") {
        SettingsScreen(container, lockChangeError, back, { open("blocked") }, { open("about") }, changeFinanceLock)
      }
      composable("about") { AboutScreen(back) }
    }
  }
}

@Composable
private fun FinanceLocked(authenticate: () -> Unit, failed: Boolean) {
  Column(Modifier.fillMaxSize().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
    Icon(Icons.Outlined.Lock, null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.outline)
    Button(onClick = authenticate) { Text("Unlock Finance") }
    if (failed) Text("That didn’t unlock. Try again with your screen lock or fingerprint.", textAlign = TextAlign.Center)
  }
}
