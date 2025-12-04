package com.gunawan.magicook.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import com.gunawan.magicook.utils.ShoppingListItem
import com.gunawan.magicook.utils.addIngredientToFirestore
import com.gunawan.magicook.utils.deleteIngredientFromShoppingList
import com.gunawan.magicook.utils.listenToShoppingList
import com.gunawan.magicook.utils.setShoppingListItemChecked
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(navController: NavController) {
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: return

    var items by remember { mutableStateOf<List<ShoppingListItem>>(emptyList()) }
    val coroutineScope = rememberCoroutineScope()

    // Listen for shopping list updates (online or offline)
    DisposableEffect(userId) {
        val registration = listenToShoppingList(userId) { newItems ->
            items = newItems
        }

        onDispose {
            registration.remove()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Shopping List",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Your shopping list is empty.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = items,
                        key = { it.id }
                    ) { item ->
                        ShoppingListItemRow(
                            item = item,
                            onCheckedChange = { checked ->
                                coroutineScope.launch {
                                    // Persist checked state in Firestore
                                    setShoppingListItemChecked(userId, item.id, checked)

                                    // If transitioning from unchecked -> checked, add to fridge
                                    if (checked && !item.checked) {
                                        addIngredientToFirestore(userId, item.name)
                                    }
                                }
                            },
                            onDeleteClick = {
                                coroutineScope.launch {
                                    deleteIngredientFromShoppingList(userId, item.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShoppingListItemRow(
    item: ShoppingListItem,
    onCheckedChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = item.checked,
                onCheckedChange = onCheckedChange
            )

            Text(
                text = item.name,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
                style = MaterialTheme.typography.bodyLarge.copy(
                    textDecoration = if (item.checked) {
                        TextDecoration.LineThrough
                    } else {
                        TextDecoration.None
                    }
                )
            )

            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = "Delete item"
                )
            }
        }
    }
}