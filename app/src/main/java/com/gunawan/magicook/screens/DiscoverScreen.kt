package com.gunawan.magicook.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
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
    val api = RetrofitClient.api

    var ingredients by remember { mutableStateOf<List<String>>(emptyList()) }
    var recipes by remember { mutableStateOf<List<Recipe>>(emptyList()) }
    var searchQuery by remember { mutableStateOf(TextFieldValue("")) }
    var isLoading by remember { mutableStateOf(false) }

    // === NEW: in‑memory caches ===
    // key = normalized ingredients set, value = recipes
    val fridgeRecipesCache = remember { mutableStateMapOf<String, List<Recipe>>() }
    // key = normalized search query, value = recipes
    val searchCache = remember { mutableStateMapOf<String, List<Recipe>>() }

    // === 1) Listen to fridge; only update `ingredients`, no API here ===
    DisposableEffect(userId) {
        val registration = db.collection("users")
            .document(userId)
            .collection("fridge")
            .addSnapshotListener { snapshot, _ ->
                val newIngredients = snapshot?.documents
                    ?.mapNotNull { it.getString("name")?.trim() }
                    ?.filter { it.isNotEmpty() }
                    // normalize so equal sets produce equal lists
                    ?.map { it.lowercase() }
                    ?.distinct()
                    ?.sorted()
                    ?: emptyList()

                ingredients = newIngredients
            }

        onDispose { registration.remove() }
    }

    // === 2) When ingredients change, load recipes with cache ===
    LaunchedEffect(ingredients) {
        // If fridge empty, clear recipes and stop
        if (ingredients.isEmpty()) {
            recipes = emptyList()
            return@LaunchedEffect
        }

        // Use a canonical key for this ingredients set
        val key = ingredients.joinToString(",")

        // If we have cached results for this fridge state, reuse them
        fridgeRecipesCache[key]?.let { cached ->
            recipes = cached
            return@LaunchedEffect
        }

        isLoading = true
        try {
            val result = api.getRecipesByIngredients(
                ingredients = key, // already comma‑separated
                number = 20,
                apiKey = BuildConfig.SPOONACULAR_API_KEY
            )
            recipes = result
            fridgeRecipesCache[key] = result
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            isLoading = false
        }
    }

    // === 3) Search with cache (no extra call for same query) ===
    val performSearch: () -> Unit = {
        coroutineScope.launch {
            val query = searchQuery.text.trim()
            if (query.isBlank()) return@launch

            val key = query.lowercase()

            // Use cached results if we already searched this query
            searchCache[key]?.let { cached ->
                recipes = cached
                return@launch
            }

            isLoading = true
            try {
                val response = api.complexSearch(
                    query = query,
                    number = 20,
                    apiKey = BuildConfig.SPOONACULAR_API_KEY
                )
                recipes = response.results
                searchCache[key] = response.results
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                isLoading = false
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
                        IconButton(onClick = performSearch) {
                            Icon(Icons.Default.Search, contentDescription = "Search")
                        }
                    },
                    keyboardOptions = KeyboardOptions.Default.copy(
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { performSearch() }
                    )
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

            recipes.isNotEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    Text(
                        text = if (ingredients.isEmpty()) "Search results" else "Based on your fridge",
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No recipes found.", style = MaterialTheme.typography.titleMedium)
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
                        .height(140.dp),
                    contentScale = ContentScale.Crop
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