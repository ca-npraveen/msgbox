package com.inboxsorter.app.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.inboxsorter.app.R

private enum class InboxTab(val route: String, val label: Int, val icon: ImageVector) {
  Messages("messages", R.string.tab_messages, Icons.AutoMirrored.Outlined.Chat),
  Reminders("reminders", R.string.tab_reminders, Icons.Outlined.Event),
  Finance("finance", R.string.tab_finance, Icons.Outlined.AccountBalanceWallet),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxNavigation() {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val selectedTab = InboxTab.entries.firstOrNull { it.route == backStackEntry?.destination?.route }
    ?: InboxTab.Messages

  Scaffold(
    topBar = { TopAppBar(title = { Text(stringResource(selectedTab.label)) }) },
    bottomBar = {
      NavigationBar {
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
        composable(tab.route) { Box(Modifier.fillMaxSize()) }
      }
    }
  }
}
