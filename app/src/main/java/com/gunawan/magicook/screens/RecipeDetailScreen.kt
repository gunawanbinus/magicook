package com.gunawan.magicook.screens

import android.widget.TextView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.gunawan.magicook.BuildConfig
import com.gunawan.magicook.api.RecipeInformation
import com.gunawan.magicook.api.RetrofitClient
import com.gunawan.magicook.utils.addIngredientToShoppingList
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

    var recipe by remember { mutableStateOf<RecipeInformation?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    // Fridge contents (normalized lower-case names)
    var fridgeIngredients by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Load recipe details
    LaunchedEffect(recipeId) {
        isLoading = true
        error = null
        try {
            recipe = api.getRecipeInformation(
                id = recipeId,
                apiKey = BuildConfig.SPOONACULAR_API_KEY
            )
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
                    // Image
                    if (!r.image.isNullOrEmpty()) {
                        Image(
                            painter = rememberAsyncImagePainter(r.image),
                            contentDescription = r.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = r.title ?: "Recipe",
                            style = MaterialTheme.typography.headlineSmall
                        )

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
                                    val displayName =
                                        ing.original ?: ing.name ?: "Unknown ingredient"

                                    // Use clean name from API for shopping list
                                    val shoppingListName =
                                        ing.nameClean ?: ing.name ?: displayName

                                    // Normalize for fridge comparison (cleanest available)
                                    val baseNameForCompare =
                                        (ing.nameClean ?: ing.name ?: ing.original ?: "").trim()
                                    val normalizedName = baseNameForCompare.lowercase()

                                    val isInFridge = normalizedName.isNotEmpty() &&
                                            normalizedName in fridgeIngredients

                                    // Single FlowRow so "(In fridge)" or the button appear
                                    // directly after the ingredient name, wrapping as needed.
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                                    ) {
                                        Text(
                                            text = displayName,
                                            style = MaterialTheme.typography.bodyMedium
                                        )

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
                                                }
                                            ) {
                                                Text("Add to shopping list")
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

                        // Instructions
                        val instructionSteps: List<String> = remember(
                            r.analyzedInstructions,
                            r.instructions
                        ) {
                            // Prefer structured analyzedInstructions from the API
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
                                // Fallback: plain-text sentences from HTML instructions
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

/**
 * Convert summary HTML into cleaned plain text:
 * - Strip HTML.
 * - Drop sentences mentioning "Spoonacular score" or similar recipes.
 * - Re-join into readable text.
 */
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