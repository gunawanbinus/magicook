package com.gunawan.magicook.screens

import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.gunawan.magicook.BuildConfig
import com.gunawan.magicook.api.RecipeInformation
import com.gunawan.magicook.api.RetrofitClient
import com.gunawan.magicook.utils.addIngredientToShoppingList
import com.gunawan.magicook.utils.addOfflineRecipeToFirestore
import com.gunawan.magicook.utils.deleteOfflineRecipeLocal
import com.gunawan.magicook.utils.isRecipeSavedOfflineLocally
import com.gunawan.magicook.utils.removeOfflineRecipeFromFirestore
import com.gunawan.magicook.utils.saveRecipeOfflineLocally
import com.gunawan.magicook.utils.loadOfflineRecipeLocally
import com.gunawan.magicook.utils.getOfflineRecipeImageFileIfExists
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import androidx.core.text.HtmlCompat

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailScreen(
    navController: NavController,
    recipeId: Int
) {
    val api = RetrofitClient.api
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val userId = auth.currentUser?.uid

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var recipe by remember { mutableStateOf<RecipeInformation?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    // Bookmark state (local/offline)
    var isBookmarked by remember { mutableStateOf(false) }

    // Fridge contents (normalized lower-case names)
    var fridgeIngredients by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Load recipe details (offline first: avoid API if local copy exists)
    LaunchedEffect(recipeId, context) {
        isLoading = true
        error = null

        try {
            // 1. Check if we already have this recipe saved locally
            val hasLocalCopy = isRecipeSavedOfflineLocally(context, recipeId)

            if (hasLocalCopy) {
                // 2. Use local JSON only, do NOT call the API
                val localRecipe = loadOfflineRecipeLocally(context, recipeId)
                if (localRecipe != null) {
                    recipe = localRecipe
                    isBookmarked = true  // keep bookmark state in sync
                } else {
                    // Local metadata says it's saved, but JSON is missing/broken
                    error = "Unable to read saved recipe. Please remove it from offline and try again."
                }
            } else {
                // 3. No local copy → fetch from API
                val remoteRecipe = api.getRecipeInformation(
                    id = recipeId,
                    apiKey = BuildConfig.SPOONACULAR_API_KEY
                )
                recipe = remoteRecipe
                isBookmarked = false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            error = e.localizedMessage ?: "Failed to load recipe"
        } finally {
            isLoading = false
        }
    }

    // Listen to fridge updates to know what user already has
    LaunchedEffect(userId) {
        if (userId == null) return@LaunchedEffect

        db.collection("users")
            .document(userId)
            .collection("fridge")
            .addSnapshotListener { snapshot, _ ->
                fridgeIngredients = snapshot?.documents
                    ?.mapNotNull { it.getString("name")?.trim()?.lowercase() }
                    ?.toSet()
                    ?: emptySet()
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = recipe?.title ?: "Recipe",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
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

            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(error ?: "Unknown error")
                }
            }

            recipe != null -> {
                val r = recipe!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Image (prefer local file if available)
                    val offlineImageFile = remember(recipeId, context) {
                        getOfflineRecipeImageFileIfExists(context, recipeId)
                    }

                    if (offlineImageFile != null || !r.image.isNullOrEmpty()) {
                        Image(
                            painter = rememberAsyncImagePainter(
                                model = offlineImageFile ?: r.image
                            ),
                            contentDescription = r.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {

                        // Title + bookmark button in a Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = r.title ?: "Recipe",
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val wasBookmarked = isBookmarked

                                        if (!wasBookmarked) {
                                            // Save for offline viewing
                                            isBookmarked = true
                                            try {
                                                val localOk = saveRecipeOfflineLocally(
                                                    context = context,
                                                    recipeId = recipeId,
                                                    recipe = r
                                                )
                                                if (!localOk) {
                                                    throw Exception("Could not save locally")
                                                }

                                                // Also maintain list in Firestore (if user logged in)
                                                userId?.let { uid ->
                                                    addOfflineRecipeToFirestore(
                                                        userId = uid,
                                                        recipeId = recipeId,
                                                        title = r.title ?: "Recipe",
                                                        imageUrl = r.image
                                                    )
                                                }

                                                snackbarHostState.showSnackbar(
                                                    "Recipe saved for offline viewing"
                                                )
                                            } catch (e: Exception) {
                                                isBookmarked = wasBookmarked
                                                snackbarHostState.showSnackbar(
                                                    "Failed to save offline: ${e.message ?: "Unknown error"}"
                                                )
                                            }
                                        } else {
                                            // Remove from offline
                                            isBookmarked = false
                                            try {
                                                deleteOfflineRecipeLocal(
                                                    context = context,
                                                    recipeId = recipeId
                                                )

                                                userId?.let { uid ->
                                                    removeOfflineRecipeFromFirestore(
                                                        userId = uid,
                                                        recipeId = recipeId
                                                    )
                                                }

                                                snackbarHostState.showSnackbar(
                                                    "Removed from offline recipes"
                                                )
                                            } catch (e: Exception) {
                                                isBookmarked = wasBookmarked
                                                snackbarHostState.showSnackbar(
                                                    "Failed to remove offline recipe: ${e.message ?: "Unknown error"}"
                                                )
                                            }
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) {
                                        Icons.Filled.Bookmark
                                    } else {
                                        Icons.Outlined.BookmarkBorder
                                    },
                                    contentDescription = if (isBookmarked) {
                                        "Remove offline bookmark"
                                    } else {
                                        "Save recipe for offline viewing"
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            if (r.readyInMinutes != null) {
                                Text(
                                    text = "Ready in ${r.readyInMinutes} min",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (r.servings != null) {
                                Text(
                                    text = "Servings: ${r.servings}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Ingredients with "Add to shopping list"
                        if (r.extendedIngredients.isNotEmpty()) {
                            Text(
                                text = "Ingredients",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                r.extendedIngredients.forEach { ing ->
                                    val displayName = ing.original ?: ing.name ?: "Unknown ingredient"

                                    // Use clean name from API for shopping list
                                    val shoppingListName = ing.nameClean ?: ing.name ?: displayName

                                    // Normalize for fridge comparison (cleanest available)
                                    val baseNameForCompare =
                                        (ing.nameClean ?: ing.name ?: ing.original ?: "").trim()
                                    val normalizedName = baseNameForCompare.lowercase()

                                    val isInFridge = normalizedName.isNotEmpty() &&
                                            normalizedName in fridgeIngredients

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f) // let text take remaining space and wrap if needed
                                        )

                                        Spacer(modifier = Modifier.width(8.dp))

                                        if (isInFridge) {
                                            Text(
                                                text = "(In fridge)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else if (userId != null) {
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        try {
                                                            addIngredientToShoppingList(
                                                                userId = userId,
                                                                ingredient = shoppingListName
                                                            )
                                                            snackbarHostState.showSnackbar(
                                                                "Added to shopping list"
                                                            )
                                                        } catch (e: Exception) {
                                                            snackbarHostState.showSnackbar(
                                                                "Failed to add: ${e.message}"
                                                            )
                                                        }
                                                    }
                                                },
                                                contentPadding = PaddingValues(0.dp) // keeps it visually compact
                                            ) {
                                                Text(
                                                    text = "+ Add to shopping list",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Summary
                        val summaryText = remember(r.summary) {
                            cleanSummaryText(r.summary)
                        }
                        if (summaryText.isNotBlank()) {
                            Text(
                                text = "Summary",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                        }

                        // Instructions (unchanged)
                        val instructionSteps: List<String> = remember(
                            r.analyzedInstructions,
                            r.instructions
                        ) {
                            val analyzedSteps = r.analyzedInstructions
                                .firstOrNull()
                                ?.steps
                                .orEmpty()
                                .mapNotNull { step ->
                                    step.step
                                        ?.trim()
                                        ?.takeIf { it.isNotEmpty() }
                                }

                            if (analyzedSteps.isNotEmpty()) {
                                analyzedSteps
                            } else {
                                r.instructions
                                    ?.let { html ->
                                        val plain = HtmlCompat.fromHtml(
                                            html,
                                            HtmlCompat.FROM_HTML_MODE_LEGACY
                                        ).toString()

                                        plain
                                            .split(". ", "\n")
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                    }
                                    ?: emptyList()
                            }
                        }

                        if (instructionSteps.isNotEmpty()) {
                            Text(
                                text = "Instructions",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                instructionSteps.forEachIndexed { index, step ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "${index + 1}. ",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = step,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("No instructions available.")
                        }
                    }
                }
            }
        }
    }
}

// HTML helper with theme-aware text color (works in dark mode)
@Composable
private fun HtmlText(html: String) {
    val textColor = MaterialTheme.colorScheme.onSurface

    AndroidView(
        modifier = Modifier.fillMaxWidth(),
        factory = { context ->
            TextView(context).apply {
                setTextColor(textColor.toArgb())
                text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY)
            }
        },
        update = { view ->
            view.setTextColor(textColor.toArgb())
            view.text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY)
        }
    )
}

private fun cleanSummaryText(html: String?): String {
    if (html.isNullOrBlank()) return ""

    val plain = HtmlCompat.fromHtml(
        html,
        HtmlCompat.FROM_HTML_MODE_LEGACY
    ).toString().trim()

    if (plain.isBlank()) return ""

    val sentences = plain.split(". ")

    val filtered = sentences.filterNot { sentence ->
        val s = sentence.lowercase()
        s.contains("score") || s.contains("similar") || s.contains("also like")
    }

    val result = filtered.joinToString(". ").trim()

    return if (result.isNotEmpty()) {
        if (result.endsWith(".")) result else "$result."
    } else ""
}