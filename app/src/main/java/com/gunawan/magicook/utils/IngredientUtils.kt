package com.gunawan.magicook.utils

import android.content.Context
import com.gunawan.magicook.api.RecipeInformation
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

// Single shared Firestore instance
private val db: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }

// Model for one shopping list item
data class ShoppingListItem(
    val id: String,          // Firestore document ID (normalized ingredient)
    val name: String,        // Display name
    val checked: Boolean = false // Whether the item is checked / purchased
)

// Model for one offline recipe entry stored in Firestore
data class OfflineRecipeItem(
    val id: Int,
    val title: String,
    val imageUrl: String?
)

// ==========================
// Fridge & shopping list
// ==========================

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

// ==========================
// Offline recipes
// ==========================

private const val OFFLINE_RECIPES_DIR = "offline_recipes"

/**
 * Save full recipe data and its image to local storage for offline viewing.
 * Files:
 *  - {filesDir}/offline_recipes/recipe_<id>.json
 *  - {filesDir}/offline_recipes/recipe_<id>.jpg
 */
suspend fun saveRecipeOfflineLocally(
    context: Context,
    recipeId: Int,
    recipe: RecipeInformation
): Boolean = withContext(Dispatchers.IO) {
    try {
        val baseDir = File(context.filesDir, OFFLINE_RECIPES_DIR)
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }

        // Save JSON
        val jsonFile = File(baseDir, "recipe_$recipeId.json")
        val gson = Gson()
        jsonFile.writeText(gson.toJson(recipe))

        // Save image (if present)
        val imageUrl = recipe.image
        if (!imageUrl.isNullOrBlank()) {
            val imageFile = File(baseDir, "recipe_$recipeId.jpg")
            downloadImageToFile(imageUrl, imageFile)
        }

        true
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

/**
 * Check if we already have this recipe saved locally (by JSON presence).
 */
suspend fun isRecipeSavedOfflineLocally(
    context: Context,
    recipeId: Int
): Boolean = withContext(Dispatchers.IO) {
    val baseDir = File(context.filesDir, OFFLINE_RECIPES_DIR)
    val jsonFile = File(baseDir, "recipe_$recipeId.json")
    jsonFile.exists()
}

// Load full recipe data from local JSON, or null if not present/invalid.
suspend fun loadOfflineRecipeLocally(
    context: Context,
    recipeId: Int
): RecipeInformation? = withContext(Dispatchers.IO) {
    val baseDir = File(context.filesDir, OFFLINE_RECIPES_DIR)
    val jsonFile = File(baseDir, "recipe_$recipeId.json")
    if (!jsonFile.exists()) return@withContext null

    return@withContext try {
        val gson = Gson()
        gson.fromJson(jsonFile.readText(), RecipeInformation::class.java)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/**
 * Remove locally stored recipe JSON and image.
 */
suspend fun deleteOfflineRecipeLocal(
    context: Context,
    recipeId: Int
): Boolean = withContext(Dispatchers.IO) {
    try {
        val baseDir = File(context.filesDir, OFFLINE_RECIPES_DIR)
        val jsonFile = File(baseDir, "recipe_$recipeId.json")
        val jpgFile = File(baseDir, "recipe_$recipeId.jpg")
        var ok = true

        if (jsonFile.exists()) ok = ok && jsonFile.delete()
        if (jpgFile.exists()) ok = ok && jpgFile.delete()

        ok
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

/**
 * Download an image from [imageUrl] and save it to [outFile].
 * Called from a background dispatcher.
 */
private fun downloadImageToFile(imageUrl: String, outFile: File) {
    var connection: HttpURLConnection? = null
    try {
        val url = URL(imageUrl)
        connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.connect()
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            return
        }
        connection.inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    } finally {
        connection?.disconnect()
    }
}

/**
 * Store this recipe in the user's Firestore "offlineRecipes" list.
 */
suspend fun addOfflineRecipeToFirestore(
    userId: String,
    recipeId: Int,
    title: String,
    imageUrl: String?
) {
    val data = hashMapOf(
        "id" to recipeId,
        "title" to title,
        "imageUrl" to imageUrl,
        "savedAt" to FieldValue.serverTimestamp()
    )

    db.collection("users")
        .document(userId)
        .collection("offlineRecipes")
        .document(recipeId.toString())
        .set(data)
        .await()
}

/**
 * Remove this recipe from the user's Firestore "offlineRecipes" list.
 */
suspend fun removeOfflineRecipeFromFirestore(
    userId: String,
    recipeId: Int
) {
    db.collection("users")
        .document(userId)
        .collection("offlineRecipes")
        .document(recipeId.toString())
        .delete()
        .await()
}

/**
 * Listen to the user's offline recipe list.
 * (Not used in RecipeDetailScreen yet but provided for future UI.)
 */
fun listenToOfflineRecipes(
    userId: String,
    onRecipesChanged: (List<OfflineRecipeItem>) -> Unit
): ListenerRegistration {
    return db.collection("users")
        .document(userId)
        .collection("offlineRecipes")
        .orderBy("savedAt")
        .addSnapshotListener { snapshot, _ ->
            val items = snapshot?.documents?.mapNotNull { doc ->
                val id = (doc.getLong("id") ?: doc.id.toLongOrNull())?.toInt()
                    ?: return@mapNotNull null

                OfflineRecipeItem(
                    id = id,
                    title = doc.getString("title") ?: "Recipe $id",
                    imageUrl = doc.getString("imageUrl")
                )
            } ?: emptyList()

            onRecipesChanged(items)
        }
}

/**
 * Return the local image file for an offline recipe if it exists,
 * otherwise null.
 */
fun getOfflineRecipeImageFileIfExists(
    context: Context,
    recipeId: Int
): File? {
    val baseDir = File(context.filesDir, OFFLINE_RECIPES_DIR)
    val imageFile = File(baseDir, "recipe_${recipeId}.jpg")
    return if (imageFile.exists()) imageFile else null
}