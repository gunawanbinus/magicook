package com.gunawan.magicook.api

import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path

interface ClarifaiApi {

    // POST https://api.clarifai.com/v2/users/clarifai/apps/main/models/{modelId}/versions/{versionId}/outputs
    @Headers("Content-Type: application/json")
    @POST("v2/users/clarifai/apps/main/models/{modelId}/versions/{versionId}/outputs")
    suspend fun predict(
        @Header("Authorization") authorization: String,
        @Path("modelId") modelId: String,
        @Path("versionId") versionId: String,
        @Body request: ClarifaiRequest
    ): ClarifaiResponse
}