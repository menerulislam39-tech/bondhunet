package com.bondhunet.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bondhunet.app.BondhuNetApp
import com.bondhunet.app.R
import com.bondhunet.app.ui.screens.AdminScreen
import com.bondhunet.app.ui.screens.ChatScreen
import com.bondhunet.app.ui.screens.FriendsScreen
import com.bondhunet.app.ui.screens.HomeScreen
import com.bondhunet.app.ui.screens.LiveMapScreen
import com.bondhunet.app.ui.screens.MessengerScreen
import com.bondhunet.app.ui.screens.NetworkScreen
import com.bondhunet.app.ui.screens.PrivacyScreen
import com.bondhunet.app.ui.screens.SettingsScreen
import com.bondhunet.app.ui.screens.SosScreen
import com.bondhunet.app.ui.screens.WalkieTalkieScreen
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val MESSENGER = "messenger"
    const val CHAT = "chat/{chatId}"
    const val LIVE_MAP = "livemap"
    const val LIVE_MAP_FOCUS = "livemap?lat={lat}&lon={lon}"
    const val FRIENDS = "friends"
    const val WALKIE_TALKIE = "walkietalkie"
    const val SOS = "sos"
    const val NETWORK = "network"
    const val ADMIN = "admin"
    const val SETTINGS = "settings"
    const val PRIVACY = "privacy"

    fun chat(chatId: String) = "chat/$chatId"

    /** Open the Live Map centred on a shared location (map-link message). */
    fun liveMapFocus(lat: Double, lon: Double) = "livemap?lat=$lat&lon=$lon"
}

data class NavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val inBottomBar: Boolean = false
)

private val allNavItems = listOf(
    NavItem(Routes.HOME, R.string.nav_home, Icons.Filled.Home, true),
    NavItem(Routes.MESSENGER, R.string.nav_messenger, Icons.Filled.Chat, true),
    NavItem(Routes.LIVE_MAP, R.string.nav_live_map, Icons.Filled.Map, true),
    NavItem(Routes.FRIENDS, R.string.nav_friends, Icons.Filled.People, true),
    NavItem(Routes.SOS, R.string.nav_sos, Icons.Filled.Warning, true),
    NavItem(Routes.WALKIE_TALKIE, R.string.nav_walkie_talkie, Icons.Filled.Mic, false),
    NavItem(Routes.NETWORK, R.string.nav_network, Icons.Filled.Wifi, false),
    NavItem(Routes.ADMIN, R.string.nav_admin, Icons.Filled.AdminPanelSettings, false),
    NavItem(Routes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, false),
    NavItem(Routes.PRIVACY, R.string.nav_privacy, Icons.Filled.Security, false)
)

private val bottomItems = allNavItems.filter { it.inBottomBar }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BondhuNetNavHost(app: BondhuNetApp, onLanguageChanged: (String) -> Unit) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val currentItem = allNavItems.firstOrNull { it.route == currentRoute }
    val showBottomBar = currentRoute != Routes.CHAT

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    text = stringResource(R.string.app_name),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(
                        horizontal = 16.dp,
                        vertical = 16.dp
                    )
                )
                allNavItems.forEach { item ->
                    NavigationDrawerItem(
                        label = { Text(stringResource(item.labelRes)) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        selected = currentRoute == item.route,
                        onClick = {
                            scope.launch { drawerState.close() }
                            navController.navigate(item.route) {
                                popUpTo(Routes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            currentItem?.let { stringResource(it.labelRes) }
                                ?: stringResource(R.string.app_name)
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = stringResource(R.string.back))
                        }
                    }
                )
            },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        bottomItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(stringResource(item.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                modifier = Modifier.padding(padding)
            ) {
                composable(Routes.HOME) {
                    HomeScreen(app = app, onNavigate = { navController.navigate(it) })
                }
                composable(Routes.MESSENGER) {
                    MessengerScreen(app = app, navController = navController)
                }
                composable(
                    Routes.CHAT,
                    arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                ) { entry ->
                    ChatScreen(
                        app = app,
                        chatId = entry.arguments?.getString("chatId") ?: "",
                        navController = navController
                    )
                }
                composable(Routes.LIVE_MAP) {
                    LiveMapScreen(
                        app = app,
                        onOpenSettings = { navController.navigateSingle(Routes.SETTINGS) }
                    )
                }
                composable(
                    Routes.LIVE_MAP_FOCUS,
                    arguments = listOf(
                        navArgument("lat") { type = NavType.StringType; defaultValue = "" },
                        navArgument("lon") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    LiveMapScreen(
                        app = app,
                        onOpenSettings = { navController.navigateSingle(Routes.SETTINGS) },
                        focusLat = entry.arguments?.getString("lat")?.toDoubleOrNull(),
                        focusLon = entry.arguments?.getString("lon")?.toDoubleOrNull()
                    )
                }
                composable(Routes.FRIENDS) { FriendsScreen(app = app) }
                composable(Routes.WALKIE_TALKIE) { WalkieTalkieScreen(app = app) }
                composable(Routes.SOS) { SosScreen(app = app) }
                composable(Routes.NETWORK) { NetworkScreen(app = app) }
                composable(Routes.ADMIN) { AdminScreen(app = app) }
                composable(Routes.SETTINGS) {
                    SettingsScreen(app = app, onLanguageChanged = onLanguageChanged)
                }
                composable(Routes.PRIVACY) { PrivacyScreen(app = app) }
            }
        }
    }
}

fun NavController.navigateSingle(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
