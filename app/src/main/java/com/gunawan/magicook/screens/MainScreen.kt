package com.gunawan.magicook.screens

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.accompanist.systemuicontroller.rememberSystemUiController
import com.gunawan.magicook.navigation.AppNavHost

data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: @Composable () -> Unit
)

@Composable
fun MainScreen() {
    val navController = rememberNavController()

    // System bar handling
    val systemUiController = rememberSystemUiController()
    val darkIcons = !isSystemInDarkTheme()

    // These should match your app bars. With Material3 defaults, using
    // surfaceColorAtElevation(3.dp) is close to the NavigationBar/TopAppBar container.
    val topBarColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
    val bottomBarColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)

    SideEffect {
        systemUiController.setStatusBarColor(
            color = topBarColor,
            darkIcons = darkIcons
        )
        systemUiController.setNavigationBarColor(
            color = bottomBarColor,
            darkIcons = darkIcons
        )
    }

    val items = listOf(
        BottomNavItem("discover", "Discover", { Icon(Icons.Filled.Home, "Discover") }),
        BottomNavItem("fridge", "My Fridge", { Icon(Icons.Filled.Kitchen, "My Fridge") }),
        BottomNavItem("shopping", "Shopping List", { Icon(Icons.Filled.List, "Shopping List") }),
        BottomNavItem("saved", "Saved", { Icon(Icons.Filled.Bookmark, "Saved") })
    )

    Scaffold(
        bottomBar = {
            NavigationBar(
                // optional: force same color explicitly
                containerColor = bottomBarColor
            ) {
                val navBackStackEntry = navController.currentBackStackEntryAsState().value
                val currentRoute = navBackStackEntry?.destination?.route

                items.forEach { item ->
                    NavigationBarItem(
                        icon = item.icon,
                        label = { Text(item.label) },
                        selected = currentRoute == item.route,
                        onClick = {
                            if (currentRoute != item.route) {
                                navController.navigate(item.route) {
                                    popUpTo("discover") { inclusive = false }
                                    launchSingleTop = true
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.padding(innerPadding)) {
            AppNavHost(navController = navController)
        }
    }
}