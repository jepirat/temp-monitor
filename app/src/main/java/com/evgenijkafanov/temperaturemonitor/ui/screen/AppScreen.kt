package com.evgenijkafanov.temperaturemonitor.ui.screen

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.evgenijkafanov.temperaturemonitor.ui.theme.ColorPalette
import kotlinx.coroutines.launch

object Routes {
    const val MAIN = "main"
    const val SETTINGS = "settings"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen() {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text("Меню", modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                Divider()
                NavigationDrawerItem(
                    label = { Text("Монитор") },
                    selected = navController.currentDestination?.route == Routes.MAIN,
                    onClick = {
                        navController.navigate(Routes.MAIN) {
                            popUpTo(Routes.MAIN) { inclusive = true }
                        }
                        scope.launch { drawerState.close() }
                    }
                )
                NavigationDrawerItem(
                    label = { Text("Настройки") },
                    selected = navController.currentDestination?.route == Routes.SETTINGS,
                    onClick = {
                        navController.navigate(Routes.SETTINGS)
                        scope.launch { drawerState.close() }
                    }
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Температурный Монитор") },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Меню")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ColorPalette.Card,
                        titleContentColor = ColorPalette.White,
                        navigationIconContentColor = ColorPalette.White
                    )
                )
            }
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = Routes.MAIN,
                modifier = Modifier.padding(padding)
            ) {
                composable(Routes.MAIN) {
                    MainScreen()
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen()
                }
            }
        }
    }
}
