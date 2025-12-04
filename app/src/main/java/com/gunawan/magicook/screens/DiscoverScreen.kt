package com.gunawan.magicook.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.gunawan.magicook.api.RetrofitClient
import com.gunawan.magicook.api.Recipe
import com.gunawan.magicook.BuildConfig
import com.gunawan.magicook.components.AddIngredientBottomSheet
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(navController: NavController) {
    val db = FirebaseFirestore.getInstance()
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: return

    val coroutineScope = rememberCoroutineScope()

    // Spoonacular Retrofit API (shared)
    val api = RetrofitClient.api

    var ingredients by remember { mutableStateOf<List<String>>(emptyList()) }
    var recipes by remember { mutableStateOf<List<Recipe>>(emptyList()) }
    var searchQuery by remember { mutableStateOf(TextFieldValue("")) }
    var isLoading by remember { mutableStateOf(false) }

    // Auto-update recommendations when fridge updates
    LaunchedEffect(Unit) {
        db.collection("users")
            .document(userId)
            .collection("fridge")
            .addSnapshotListener { snapshot, _ ->
                ingredients = snapshot?.documents
                    ?.mapNotNull { it.getString("name") }
                    ?: emptyList()

                if (ingredients.isNotEmpty()) {
                    coroutineScope.launch {
                        isLoading = true
                        try {
                            recipes = api.getRecipesByIngredients(
                                ingredients = ingredients.joinToString(","),
                                number = 20,
                                apiKey = BuildConfig.SPOONACULAR_API_KEY
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            isLoading = false
                        }
                    }
                } else {
                    recipes = emptyList()
                }
            }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Discover", style = MaterialTheme.typography.titleLarge) }
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search for any recipes...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                if (searchQuery.text.isNotBlank()) {
                                    coroutineScope.launch {
                                        isLoading = true
                                        try {
                                            val response = api.complexSearch(
                                                query = searchQuery.text,
                                                number = 20,
                                                apiKey = BuildConfig.SPOONACULAR_API_KEY
                                            )
                                            recipes = response.results
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        } finally {
                                            isLoading = false
                                        }
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                    }
                )
            }
        }
    ) { padding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            ingredients.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    var showSheet by remember { mutableStateOf(false) }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Your fridge is empty.", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(12.dp))

                        Button(onClick = { showSheet = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add ingredient")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Ingredient")
                        }

                        if (showSheet) {
                            AddIngredientBottomSheet(onDismiss = { showSheet = false })
                        }
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    Text(
                        "Based on your fridge",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(8.dp)
                    )

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recipes) { recipe ->
                            RecipeCard(
                                recipe = recipe,
                                onClick = {
                                    navController.navigate("recipeDetail/${recipe.id}")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecipeCard(
    recipe: Recipe,
    onClick: () -> Unit
) {
    val title = recipe.title ?: "Untitled recipe"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            if (!recipe.image.isNullOrEmpty()) {
                Image(
                    painter = rememberAsyncImagePainter(recipe.image),
                    contentDescription = title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No image", style = MaterialTheme.typography.bodySmall)
                }
            }

            Column(modifier = Modifier.padding(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}