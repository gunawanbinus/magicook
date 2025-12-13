package com.gunawan.magicook.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import com.google.firebase.auth.FirebaseAuth
import com.gunawan.magicook.BuildConfig
import com.gunawan.magicook.api.AutocompleteIngredient
import com.gunawan.magicook.api.RetrofitClient
import com.gunawan.magicook.repository.IngredientDetectionRepository
import com.gunawan.magicook.utils.addIngredientToFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddIngredientBottomSheet(
    onDismiss: () -> Unit
) {
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: return

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showManualDialog by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var detectionError by remember { mutableStateOf<String?>(null) }

    val detectionRepository = remember { IngredientDetectionRepository() }

    val cameraPermission = Manifest.permission.CAMERA
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, cameraPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) {
            detectionError = "No image captured."
            return@rememberLauncherForActivityResult
        }

        isProcessing = true
        detectionError = null

        coroutineScope.launch {
            try {
                val ingredientName = detectionRepository.detectIngredient(bitmap)

                if (ingredientName != null) {
                    addIngredientToFirestore(userId, ingredientName.lowercase())
                    onDismiss()
                } else {
                    detectionError = "Couldn't detect an ingredient. Try again."
                }
            } catch (e: Exception) {
                Log.e("AddIngredient", "Clarifai detection error", e)
                detectionError =
                    "Failed to process image: ${e.localizedMessage ?: "Unknown error"}"
            } finally {
                isProcessing = false
            }
        }
    }

    // Permission launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraLauncher.launch(null)
        } else {
            detectionError = "Camera permission is required to detect ingredients."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Add Ingredient", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { showManualDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Search for an ingredient")
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (hasCameraPermission) {
                        cameraLauncher.launch(null)
                    } else {
                        permissionLauncher.launch(cameraPermission)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isProcessing
            ) {
                Text(if (isProcessing) "Detecting..." else "Use camera (auto-detect)")
            }

            if (detectionError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    detectionError!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showManualDialog) {
        ManualAddDialog(
            onDismiss = {
                showManualDialog = false
                onDismiss()
            }
        )
    }
}

@Composable
fun ManualAddDialog(onDismiss: () -> Unit) {
    val auth = FirebaseAuth.getInstance()
    val userId = auth.currentUser?.uid ?: return

    var query by remember { mutableStateOf("") }
    var suggestions by remember {
        mutableStateOf<List<AutocompleteIngredient>>(emptyList())
    }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 4.dp) {
            Column(modifier = Modifier.padding(24.dp)) {

                Text(
                    "Search for an ingredient",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = query,
                    onValueChange = { newValue ->
                        query = newValue

                        if (query.length >= 2) {
                            isLoading = true
                            error = null
                            coroutineScope.launch {
                                try {
                                    val result = RetrofitClient.api.autocomplete(
                                        query = query,
                                        apiKey = BuildConfig.SPOONACULAR_API_KEY
                                    )
                                    val first = result.firstOrNull()
                                    suggestions = result
                                } catch (e: Exception) {
                                    suggestions = emptyList()
                                    error = "Failed to load suggestions."
                                } finally {
                                    isLoading = false
                                }
                            }
                        } else {
                            suggestions = emptyList()
                        }
                    },
                    label = { Text("Type an ingredient...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (suggestions.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        items(
                            items = suggestions,
                            key = { it.name } // name is stable enough
                        ) { item: AutocompleteIngredient ->
                            TextButton(
                                onClick = {
                                    coroutineScope.launch {
                                        addIngredientToFirestore(userId, item.name)
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(item.name)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}