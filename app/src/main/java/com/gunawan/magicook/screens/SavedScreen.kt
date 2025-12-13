package com.gunawan.magicook.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.gunawan.magicook.utils.OfflineRecipeItem
import com.gunawan.magicook.utils.deleteOfflineRecipeLocal
import com.gunawan.magicook.utils.getOfflineRecipeImageFileIfExists
import com.gunawan.magicook.utils.listenToOfflineRecipes
import com.gunawan.magicook.utils.removeOfflineRecipeFromFirestore
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(navController: NavController) {
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var recipes by remember { mutableStateOf<List<OfflineRecipeItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(userId != null) }

    // Listen to Firestore "offlineRecipes" list
    DisposableEffect(userId) {
        if (userId == null) {
            recipes = emptyList()
            isLoading = false
            onDispose { }
        } else {
            isLoading = true
            val registration = listenToOfflineRecipes(userId) { list ->
                recipes = list
                isLoading = false
            }
            onDispose { registration.remove() }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Saved Recipes",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                userId == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Please sign in to view your saved recipes.")
                    }
                }

                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                recipes.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Saved recipes for offline viewing will appear here.")
                    }
                }

                else -> {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(
                            count = recipes.size,
                            key = { index -> recipes[index].id }
                        ) { index ->
                            val item = recipes[index]
                            SavedRecipeCard(
                                item = item,
                                onClick = {
                                    // Adjust route to match your NavHost
                                    navController.navigate("recipeDetail/${item.id}")
                                },
                                onDelete = {
                                    scope.launch {
                                        try {
                                            val uid = userId ?: return@launch

                                            // Delete locally
                                            deleteOfflineRecipeLocal(
                                                context = context,
                                                recipeId = item.id
                                            )
                                            // Remove from Firestore list
                                            removeOfflineRecipeFromFirestore(
                                                userId = uid,
                                                recipeId = item.id
                                            )

                                            snackbarHostState.showSnackbar("Recipe removed")
                                        } catch (e: Exception) {
                                            snackbarHostState.showSnackbar(
                                                "Failed to delete: ${e.message ?: "Unknown error"}"
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedRecipeCard(
    item: OfflineRecipeItem,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current

    // Prefer local offline image; fall back to remote URL if not present
    val imageModel = remember(item.id, item.imageUrl) {
        getOfflineRecipeImageFileIfExists(context, item.id) ?: item.imageUrl
    }

    Card(
        onClick = onClick,  // <-- makes the whole card clickable
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Image on the left
            if (imageModel != null) {
                Image(
                    painter = rememberAsyncImagePainter(model = imageModel),
                    contentDescription = item.title,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(8.dp)),
                        //.background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No\nImage",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Title + delete button on the right side of the image
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete saved recipe"
                        )
                    }
                }
            }
        }
    }
}