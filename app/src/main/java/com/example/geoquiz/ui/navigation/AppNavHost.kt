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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.geoquiz.R
import com.example.geoquiz.domain.model.LatLng
import com.example.geoquiz.domain.model.Role
import com.example.geoquiz.ui.chat.ChatScreen
import com.example.geoquiz.ui.chat.ChatViewModel
import com.example.geoquiz.ui.chats.ChatsScreen
import com.example.geoquiz.ui.common.rememberPermissionGate
import com.example.geoquiz.ui.components.AppIcon
import com.example.geoquiz.ui.history.HistoryScreen
import com.example.geoquiz.lab.LabScreen
import com.example.geoquiz.ui.map.MapScreen
import com.example.geoquiz.ui.picker.PickTarget
import com.example.geoquiz.ui.picker.PointPickerScreen
import com.example.geoquiz.ui.picker.PointPickerViewModel
import com.example.geoquiz.ui.places.PlaceEditScreen
import com.example.geoquiz.ui.places.PlaceEditViewModel
import com.example.geoquiz.ui.places.PlacesScreen
import com.example.geoquiz.ui.request.RequestRideScreen
import com.example.geoquiz.ui.request.RequestRideViewModel
import com.example.geoquiz.ui.requests.RequestsScreen
import com.example.geoquiz.ui.ride.RideSessionScreen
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
    const val PICK_POINT = "pick/{${PointPickerViewModel.ARG_TARGET}}?${PointPickerViewModel.ARG_AT}={${PointPickerViewModel.ARG_AT}}"
    const val RIDE = "ride"
    const val PLACES = "places"
    const val PLACE_EDIT = "place/edit?${PlaceEditViewModel.ARG_ID}={${PlaceEditViewModel.ARG_ID}}&${PlaceEditViewModel.ARG_AT}={${PlaceEditViewModel.ARG_AT}}"
    const val LAB = "lab"

    fun chat(phone: String) = "chat/${Uri.encode(phone)}"
    fun requestRide(phone: String) = "request/${Uri.encode(phone)}"
    fun placeEdit(id: Int = -1, at: LatLng? = null): String =
        "place/edit?${PlaceEditViewModel.ARG_ID}=$id" + (at?.let { "&${PlaceEditViewModel.ARG_AT}=${Uri.encode(it.toShortString())}" } ?: "")

    fun pickPoint(target: PickTarget, at: LatLng?): String =
        "pick/${target.name}" + (at?.let { "?${PointPickerViewModel.ARG_AT}=${Uri.encode(it.toShortString())}" } ?: "")
}

/** Key under which the point picker hands its result back to the request form. */
private const val PICKED_POINT = "picked_point"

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
    val openRide: () -> Unit = { navController.navigate(Routes.RIDE) { launchSingleTop = true } }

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
                RequestsScreen(onReply = openChat, onOpenMap = openMap, onOpenRide = openRide, onSwitchRole = switchRole)
            }
            composable(Routes.CHATS) {
                ChatsScreen(onOpenChat = openChat)
            }
            composable(Routes.MAP) {
                MapScreen(
                    onOpenPlaces = { navController.navigate(Routes.PLACES) },
                    onOpenLab = { navController.navigate(Routes.LAB) },
                    onSaveSpot = { point -> navController.navigate(Routes.placeEdit(at = point)) },
                )
            }
            composable(Routes.PLACES) {
                PlacesScreen(
                    onBack = { navController.popBackStack() },
                    onAdd = { navController.navigate(Routes.placeEdit()) },
                    onEdit = { id -> navController.navigate(Routes.placeEdit(id = id)) },
                )
            }
            composable(
                route = Routes.PLACE_EDIT,
                arguments = listOf(
                    navArgument(PlaceEditViewModel.ARG_ID) {
                        type = NavType.IntType
                        defaultValue = -1
                    },
                    navArgument(PlaceEditViewModel.ARG_AT) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val viewModel: PlaceEditViewModel = hiltViewModel()
                val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_POINT, null).collectAsStateWithLifecycle()
                LaunchedEffect(picked) {
                    val value = picked ?: return@LaunchedEffect
                    LatLng.parse(value.substringAfter('|'))?.let(viewModel::setPoint)
                    entry.savedStateHandle[PICKED_POINT] = null
                }
                PlaceEditScreen(
                    onClose = { navController.popBackStack() },
                    onChoosePoint = { at -> navController.navigate(Routes.pickPoint(PickTarget.PLACE, at)) },
                    viewModel = viewModel,
                )
            }
            composable(Routes.LAB) {
                LabScreen(onBack = { navController.popBackStack() })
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
            ) { entry ->
                val viewModel: RequestRideViewModel = hiltViewModel()
                // A point chosen on the picker comes back as "TARGET|lat,lon".
                val picked by entry.savedStateHandle.getStateFlow<String?>(PICKED_POINT, null).collectAsStateWithLifecycle()
                LaunchedEffect(picked) {
                    val value = picked ?: return@LaunchedEffect
                    val target = PickTarget.entries.firstOrNull { it.name == value.substringBefore('|') }
                    val point = LatLng.parse(value.substringAfter('|'))
                    if (target != null && point != null) viewModel.setPoint(target, point)
                    entry.savedStateHandle[PICKED_POINT] = null
                }
                RequestRideScreen(
                    onClose = { navController.popBackStack() },
                    onPickOnMap = { target, at -> navController.navigate(Routes.pickPoint(target, at)) },
                    viewModel = viewModel,
                )
            }
            composable(
                route = Routes.PICK_POINT,
                arguments = listOf(
                    navArgument(PointPickerViewModel.ARG_TARGET) { type = NavType.StringType },
                    navArgument(PointPickerViewModel.ARG_AT) {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                PointPickerScreen(
                    onPicked = { target, point ->
                        navController.previousBackStackEntry?.savedStateHandle?.set(
                            PICKED_POINT,
                            "${target.name}|${point.toShortString()}",
                        )
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.RIDE) {
                RideSessionScreen(
                    // Pop only the ride screen, even if asked twice (ride ended + back).
                    onBack = { navController.popBackStack(Routes.RIDE, inclusive = true) },
                    onMessage = openChat,
                )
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
