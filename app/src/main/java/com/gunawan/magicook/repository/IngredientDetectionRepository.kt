package com.gunawan.magicook.repository

import android.graphics.Bitmap
import com.gunawan.magicook.api.*
import com.gunawan.magicook.utils.bitmapToBase64

class IngredientDetectionRepository {

    private val api = ClarifaiClient.api

    suspend fun detectIngredient(bitmap: Bitmap): String? {
        val base64 = bitmapToBase64(bitmap)

        val request = ClarifaiRequest(
            inputs = listOf(
                ClarifaiInput(
                    data = ClarifaiData(
                        image = ClarifaiImage(base64 = base64)
                    )
                )
            )
        )

        val response = api.predict(
            authorization = ClarifaiClient.authHeader(),
            modelId = ClarifaiClient.foodModelId(),
            versionId = ClarifaiClient.foodModelVersionId(),
            request = request
        )

        val concepts = response.outputs
            ?.firstOrNull()
            ?.data
            ?.concepts
            .orEmpty()

        val best = concepts
            .filter { it.name != null && it.value != null }
            .maxByOrNull { it.value!! }

        return if (best != null && (best.value ?: 0f) >= 0.5f) {
            best.name
        } else {
            null
        }
    }
}