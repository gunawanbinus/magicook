package com.gunawan.magicook.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.google.firebase.auth.FirebaseAuth
import com.gunawan.magicook.screens.*

@Composable
fun AppNavHost(navController: NavHostController) {
    val auth = FirebaseAuth.getInstance()
    val startDestination = if (auth.currentUser != null) "discover" else "login"

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable("login") { LoginScreen(navController) }
        composable("signup") { SignupScreen(navController) }
        composable("main") { MainScreen()}
        composable("discover") { DiscoverScreen(navController) }
        composable("fridge") { MyFridgeScreen(navController) }
        composable("shopping") { ShoppingListScreen(navController) }
        composable("saved") { SavedScreen(navController) }
        composable(
            route = "recipeDetail/{recipeId}",
            arguments = listOf(
                navArgument("recipeId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val recipeId = backStackEntry.arguments?.getInt("recipeId") ?: 0
            RecipeDetailScreen(
                navController = navController,
                recipeId = recipeId
            )
        }
    }
}