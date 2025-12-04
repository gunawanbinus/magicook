package com.gunawan.magicook.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.gunawan.magicook.components.AddIngredientBottomSheet
import kotlinx.coroutines.launch

data class IngredientItem(
    val name: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyFridgeScreen(navController: NavController) {
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: return
    val db = FirebaseFirestore.getInstance()
    val coroutineScope = rememberCoroutineScope()

    var ingredients by remember { mutableStateOf<List<IngredientItem>>(emptyList()) }
    var showSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        db.collection("users").document(userId).collection("fridge")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    ingredients = snapshot.documents.mapNotNull {
                        val name = it.getString("name")
                        if (name != null) IngredientItem(name) else null
                    }
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Fridge", style = MaterialTheme.typography.titleLarge) }
            )
        },
        // Show FAB only when the fridge is NOT empty
        floatingActionButton = {
            if (ingredients.isNotEmpty()) {
                FloatingActionButton(
                    onClick = { showSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Ingredient")
                }
            }
        },
        floatingActionButtonPosition = FabPosition.End,
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (ingredients.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Your fridge is empty.",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = { showSheet = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add ingredient")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Ingredient")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ingredients.sortedBy { it.name }) { ingredient ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    ingredient.name,
                                    style = MaterialTheme.typography.bodyLarge
                                )

                                IconButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            db.collection("users")
                                                .document(userId)
                                                .collection("fridge")
                                                .document(ingredient.name)
                                                .delete()
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove ${ingredient.name}"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet for adding an ingredient
    if (showSheet) {
        AddIngredientBottomSheet(
            onDismiss = { showSheet = false }
        )
    }
}