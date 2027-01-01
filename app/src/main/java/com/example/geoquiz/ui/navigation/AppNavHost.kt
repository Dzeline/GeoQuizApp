package com.example.geoquiz.ui.navigation

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.geoquiz.R
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.ui.chat.ChatScreen
import com.example.geoquiz.ui.chat.ChatViewModel
import com.example.geoquiz.ui.chats.ChatsScreen
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.history.HistoryScreen
import com.example.geoquiz.ui.map.MapScreen
import com.example.geoquiz.ui.request.RequestRideScreen
import com.example.geoquiz.ui.request.RequestRideViewModel
import com.example.geoquiz.ui.requests.RequestsScreen
import com.example.geoquiz.ui.riders.RidersScreen
import com.example.geoquiz.ui.role.RoleChooserScreen
import com.example.geoquiz.util.AppPermissions

object Routes {
    const val ROLE = "role"
    const val RIDERS = "riders"
    const val REQUESTS = "requests"
    const val CHATS = "chats"
    const val MAP = "map"
    const val HISTORY = "history"
    const val CHAT = "chat/{${ChatViewModel.ARG_PHONE}}"
    const val REQUEST_RIDE = "request/{${RequestRideViewModel.ARG_PHONE}}"

    fun chat(phone: String) = "chat/${Uri.encode(phone)}"
    fun requestRide(phone: String) = "request/${Uri.encode(phone)}"
}

/** A bottom-bar tab. */
enum class Tab(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    RIDERS(Routes.RIDERS, R.string.tab_riders, R.drawable.icn_riders),
    REQUESTS(Routes.REQUESTS, R.string.tab_requests, R.drawable.icn_requests),
    CHATS(Routes.CHATS, R.string.tab_chats, R.drawable.icn_chat),
    MAP(Routes.MAP, R.string.tab_map, R.drawable.icn_pin),
    HISTORY(Routes.HISTORY, R.string.tab_history, R.drawable.icn_history),
}

fun tabsFor(role: Role): List<Tab> = when (role) {
    Role.USER -> listOf(Tab.RIDERS, Tab.CHATS, Tab.MAP, Tab.HISTORY)
    Role.RIDER -> listOf(Tab.REQUESTS, Tab.CHATS, Tab.MAP, Tab.HISTORY)
}

fun homeRouteFor(role: Role): String = tabsFor(role).first().route

@Composable
fun AppNavHost(
    initialRole: Role?,
    role: Role?,
    unreadCount: Int,
    onRoleChosen: (Role) -> Unit,
) {
    val navController = rememberNavController()
    val startDestination = remember { initialRole?.let { homeRouteFor(it) } ?: Routes.ROLE }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val tabs = role?.let { tabsFor(it) }.orEmpty()
    val showBottomBar = tabs.any { it.route == currentRoute }

    // Ask once for SMS permissions: without RECEIVE_SMS, replies and ride requests never arrive.
    val permissions = rememberPermissionGate()
    LaunchedEffect(role) {
        if (role != null) permissions.run(AppPermissions.SMS, R.string.permission_sms_needed) {}
    }

    val switchRole: () -> Unit = {
        navController.navigate(Routes.ROLE) {
            popUpTo(navController.graph.id) { inclusive = true }
        }
    }
    val openChat: (String) -> Unit = { phone -> navController.navigate(Routes.chat(phone)) }
    val openMap: () -> Unit = { navController.navigateToTab(Tab.MAP, role) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.navigateToTab(tab, role) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (tab == Tab.CHATS && unreadCount > 0) {
                                            Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
                                        }
                                    },
                                ) {
                                    AppIcon(tab.icon, null, tint = androidx.compose.material3.LocalContentColor.current)
                                }
                            },
                            label = { Text(stringResource(tab.label)) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.ROLE) {
                RoleChooserScreen(onRoleChosen = { chosen ->
                    onRoleChosen(chosen)
                    navController.navigate(homeRouteFor(chosen)) {
                        popUpTo(Routes.ROLE) { inclusive = true }
                    }
                })
            }
            composable(Routes.RIDERS) {
                RidersScreen(onOpenChat = openChat, onSwitchRole = switchRole)
            }
            composable(Routes.REQUESTS) {
                RequestsScreen(onReply = openChat, onOpenMap = openMap, onSwitchRole = switchRole)
            }
            composable(Routes.CHATS) {
                ChatsScreen(onOpenChat = openChat)
            }
            composable(Routes.MAP) {
                MapScreen()
            }
            composable(Routes.HISTORY) {
                HistoryScreen(onOpenMap = openMap)
            }
            composable(
                route = Routes.CHAT,
                arguments = listOf(navArgument(ChatViewModel.ARG_PHONE) { type = NavType.StringType }),
            ) {
                ChatScreen(
                    onBack = { navController.popBackStack() },
                    onRequestRide = { phone -> navController.navigate(Routes.requestRide(phone)) },
                    onOpenMap = openMap,
                )
            }
            composable(
                route = Routes.REQUEST_RIDE,
                arguments = listOf(navArgument(RequestRideViewModel.ARG_PHONE) { type = NavType.StringType }),
            ) {
                RequestRideScreen(onClose = { navController.popBackStack() })
            }
        }
    }
}

/** Switches tabs the standard way: one copy of each tab, each keeping its own state. */
private fun NavHostController.navigateToTab(tab: Tab, role: Role?) {
    val home = role?.let { homeRouteFor(it) } ?: return
    navigate(tab.route) {
        popUpTo(home) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
