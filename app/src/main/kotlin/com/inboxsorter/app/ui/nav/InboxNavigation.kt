package com.inboxsorter.app.ui.nav

import android.net.Uri
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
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
import com.inboxsorter.app.R
import com.inboxsorter.app.App
import com.inboxsorter.app.ComposeActivity
import com.inboxsorter.app.ui.conversation.ConversationScreen
import com.inboxsorter.app.ui.conversation.ConversationViewModel
import com.inboxsorter.app.ui.inbox.InboxScreen
import com.inboxsorter.app.ui.inbox.InboxViewModel
import com.inboxsorter.app.ui.onboarding.rememberSmsRole
import com.inboxsorter.app.ui.settings.SettingsScreen
import com.inboxsorter.app.ui.finance.AccountScreen
import com.inboxsorter.app.ui.finance.AccountViewModel
import com.inboxsorter.app.ui.finance.FinanceScreen
import com.inboxsorter.app.ui.finance.FinanceViewModel
import com.inboxsorter.app.ui.finance.rememberFinanceAuthentication
import com.inboxsorter.app.ui.reminders.ReminderViewModel
import com.inboxsorter.app.ui.reminders.RemindersScreen
import kotlinx.coroutines.launch

private enum class InboxTab(val route: String, val label: Int, val icon: ImageVector) {
  Messages("messages", R.string.tab_messages, Icons.AutoMirrored.Outlined.Chat),
  Reminders("reminders", R.string.tab_reminders, Icons.Outlined.Event),
  Finance("finance", R.string.tab_finance, Icons.Outlined.AccountBalanceWallet),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxNavigation(openedAddress: String? = null, onAddressConsumed: () -> Unit = {}) {
  val context = LocalContext.current
  val window = LocalActivity.current?.window
  val container = (context.applicationContext as App).container
  val defaultSms = rememberSmsRole(container)
  val inbox: InboxViewModel = viewModel { InboxViewModel(container) }
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  var searchOpen by rememberSaveable { mutableStateOf(false) }
  var menuOpen by rememberSaveable { mutableStateOf(false) }
  val address = backStackEntry?.arguments?.getString("address")
  val settings = backStackEntry?.destination?.route == "settings"
  val account = backStackEntry?.arguments?.getString("account")
  val detail = address != null || account != null || settings
  val selectedTab = InboxTab.entries.firstOrNull { it.route == backStackEntry?.destination?.route }
    ?: InboxTab.Messages
  val preferences by container.settings.config.collectAsStateWithLifecycle(initialValue = null)
  val financeVisible = account != null || !detail && selectedTab == InboxTab.Finance
  var financeUnlocked by remember { mutableStateOf(false) }
  var authenticationFailed by remember { mutableStateOf(false) }
  var financePromptPending by rememberSaveable { mutableStateOf(false) }
  var pendingLockChange by rememberSaveable { mutableStateOf<Boolean?>(null) }
  var lockChangeFailed by remember { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val authenticate = rememberFinanceAuthentication { success ->
    financePromptPending = false
    val desiredLock = pendingLockChange
    pendingLockChange = null
    if (desiredLock != null) {
      lockChangeFailed = !success
      if (success) scope.launch { container.settings.setFinanceLock(desiredLock) }
    } else if (financeVisible) {
      financeUnlocked = success
      authenticationFailed = !success
    }
  }
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
    financeUnlocked = false
  }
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
  LaunchedEffect(openedAddress) {
    if (!openedAddress.isNullOrBlank()) {
      navController.navigate("conversation/${Uri.encode(openedAddress)}") { launchSingleTop = true }
      onAddressConsumed()
    }
  }
  Scaffold(
    floatingActionButton = {
      if (defaultSms && !detail && selectedTab == InboxTab.Messages) {
        FloatingActionButton(onClick = { context.startActivity(Intent(context, ComposeActivity::class.java)) }) {
          Icon(Icons.Outlined.Edit, "Compose message")
        }
      }
    },
    topBar = {
      TopAppBar(
        title = { Text(address ?: if (settings) "Settings" else if (account != null) "Account activity" else stringResource(selectedTab.label)) },
        navigationIcon = {
          if (detail) IconButton(onClick = { navController.popBackStack() }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
          }
        },
        actions = {
          if (!detail && selectedTab == InboxTab.Messages) IconButton(onClick = {
            searchOpen = !searchOpen
            if (!searchOpen) inbox.search.value = ""
          }) {
            Icon(if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search, if (searchOpen) "Close search" else "Search")
          }
          if (!detail) {
            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, "More options") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
              DropdownMenuItem(text = { Text("Settings") }, onClick = {
                menuOpen = false
                navController.navigate("settings")
              })
            }
          }
        },
      )
    },
    bottomBar = {
      if (!detail) NavigationBar {
        InboxTab.entries.forEach { tab ->
          NavigationBarItem(
            selected = selectedTab == tab,
            onClick = {
              if (selectedTab != tab) {
                navController.navigate(tab.route) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              }
            },
            icon = { Icon(tab.icon, contentDescription = null) },
            label = { Text(stringResource(tab.label)) },
          )
        }
      }
    },
  ) { contentPadding ->
    NavHost(
      navController = navController,
      startDestination = InboxTab.Messages.route,
      modifier = Modifier.padding(contentPadding),
    ) {
      InboxTab.entries.forEach { tab ->
        composable(tab.route) {
          when (tab) {
            InboxTab.Messages -> InboxScreen(inbox, {
              navController.navigate("conversation/${Uri.encode(it)}")
            }, searchOpen, container, defaultSms)
            InboxTab.Finance -> {
              if (financeAllowed) {
                val finance: FinanceViewModel = viewModel { FinanceViewModel(container.finance) }
                FinanceScreen(finance) { navController.navigate("finance/${Uri.encode(it)}") }
              } else if (preferences != null) FinanceLocked(requestFinance, authenticationFailed)
            }
            InboxTab.Reminders -> {
              val reminders: ReminderViewModel = viewModel { ReminderViewModel(container.reminders) }
              RemindersScreen(reminders) { navController.navigate("conversation/${Uri.encode(it)}") }
            }
          }
        }
      }
      composable("conversation/{address}") { entry ->
        val key = entry.arguments?.getString("address") ?: return@composable
        val conversation: ConversationViewModel = viewModel { ConversationViewModel(key, container) }
        ConversationScreen(conversation, container, defaultSms)
      }
      composable("settings") {
        SettingsScreen(container, lockChangeFailed) { enabled ->
          if (!financePromptPending) {
            pendingLockChange = enabled
            financePromptPending = true
            lockChangeFailed = false
            authenticate()
          }
        }
      }
      composable("finance/{account}") { entry ->
        val key = entry.arguments?.getString("account") ?: return@composable
        if (financeAllowed) {
          val activity: AccountViewModel = viewModel { AccountViewModel(key, container.finance) }
          AccountScreen(activity)
        } else if (preferences != null) FinanceLocked(requestFinance, authenticationFailed)
      }
    }
  }
}

@Composable
private fun FinanceLocked(authenticate: () -> Unit, failed: Boolean) {
  Column(Modifier.padding(16.dp)) {
    Text("Finance is locked")
    Button(onClick = authenticate) { Text("Unlock Finance") }
    if (failed) Text("Authentication did not complete. Try again with your device screen lock or biometrics.")
  }
}
