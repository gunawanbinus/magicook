package com.gunawan.magicook.utils

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await

// Single shared Firestore instance
private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

// Model for one shopping list item
data class ShoppingListItem(
    val id: String,          // Firestore document ID (normalized ingredient)
    val name: String,        // Display name
    val checked: Boolean = false // Whether the item is checked / purchased
)

// Add ingredient to fridge
suspend fun addIngredientToFirestore(userId: String, ingredient: String) {
    val normalizedId = ingredient.trim().lowercase()

    val data = mapOf(
        "name" to ingredient.trim(),
        "addedAt" to FieldValue.serverTimestamp()
    )

    db.collection("users")
        .document(userId)
        .collection("fridge")
        .document(normalizedId)
        .set(data)
        .await()
}

// Add ingredient to shopping list (starts unchecked)
suspend fun addIngredientToShoppingList(userId: String, ingredient: String) {
    val normalizedId = ingredient.trim().lowercase()

    val data = mapOf(
        "name" to ingredient.trim(),
        "addedAt" to FieldValue.serverTimestamp(),
        "checked" to false
    )

    db.collection("users")
        .document(userId)
        .collection("shoppingList")
        .document(normalizedId)
        .set(data)
        .await()
}

// Delete ingredient from shopping list
suspend fun deleteIngredientFromShoppingList(userId: String, ingredientId: String) {
    db.collection("users")
        .document(userId)
        .collection("shoppingList")
        .document(ingredientId)
        .delete()
        .await()
}

// Update the checked state of a shopping list item
suspend fun setShoppingListItemChecked(
    userId: String,
    ingredientId: String,
    checked: Boolean
) {
    db.collection("users")
        .document(userId)
        .collection("shoppingList")
        .document(ingredientId)
        .update("checked", checked)
        .await()
}

// Listen to shopping list changes (offline-capable via Firestore cache)
fun listenToShoppingList(
    userId: String,
    onItemsChanged: (List<ShoppingListItem>) -> Unit
): ListenerRegistration {
    return db.collection("users")
        .document(userId)
        .collection("shoppingList")
        .orderBy("addedAt")
        .addSnapshotListener { snapshot, _ ->
            val items = snapshot?.documents?.map { doc ->
                ShoppingListItem(
                    id = doc.id,
                    name = doc.getString("name") ?: doc.id,
                    checked = doc.getBoolean("checked") ?: false // backwards compatible
                )
            } ?: emptyList()

            onItemsChanged(items)
        }
}