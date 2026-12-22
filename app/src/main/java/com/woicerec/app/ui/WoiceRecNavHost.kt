package com.woicerec.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.woicerec.app.R
import com.woicerec.app.ui.library.LibraryScreen
import com.woicerec.app.ui.player.PlayerScreen
import com.woicerec.app.ui.recorder.RecorderScreen
import com.woicerec.app.ui.settings.SettingsScreen

private object Routes {
    const val LIBRARY = "library"
    const val RECORDER = "recorder"
    const val SETTINGS = "settings"
    const val PLAYER = "player/{id}?at={at}"
    fun player(id: Long, atMs: Long) = "player/$id?at=$atMs"
}

private data class Tab(val route: String, val label: String, val icon: @Composable () -> Unit)

@Composable
fun WoiceRecNavHost() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    val tabs = listOf(
        Tab(Routes.LIBRARY, "Biblioteca") { Icon(painterResource(R.drawable.ic_library), null) },
        Tab(Routes.RECORDER, "Grabar") { Icon(painterResource(R.drawable.ic_mic), null) },
        Tab(Routes.SETTINGS, "Ajustes") { Icon(Icons.Filled.Settings, null) },
    )

    Scaffold(
        bottomBar = {
            // El reproductor ocupa toda la pantalla: sin barra inferior.
            if (current != Routes.PLAYER) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = current == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = tab.icon,
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Routes.LIBRARY, modifier = Modifier.padding(padding)) {
            composable(Routes.LIBRARY) {
                LibraryScreen(onOpen = { id, atMs -> nav.navigate(Routes.player(id, atMs)) })
            }
            composable(Routes.RECORDER) {
                RecorderScreen(onSaved = {
                    nav.navigate(Routes.LIBRARY) {
                        popUpTo(nav.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                })
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(
                Routes.PLAYER,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("at") { type = NavType.LongType; defaultValue = 0L },
                ),
            ) {
                PlayerScreen(
                    recordingId = it.arguments!!.getLong("id"),
                    startMs = it.arguments!!.getLong("at"),
                    onBack = { nav.popBackStack() },
                )
            }
        }
    }
}
