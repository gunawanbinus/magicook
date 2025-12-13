package com.gunawan.magicook.api

import com.google.gson.annotations.SerializedName

data class ClarifaiImage(
    @SerializedName("base64") val base64: String
)

data class ClarifaiData(
    @SerializedName("image") val image: ClarifaiImage
)

data class ClarifaiInput(
    @SerializedName("data") val data: ClarifaiData
)

data class ClarifaiRequest(
    @SerializedName("inputs") val inputs: List<ClarifaiInput>
)

// ---- Response ----

data class ClarifaiConcept(
    val name: String?,
    val value: Float?
)

data class ClarifaiOutputData(
    val concepts: List<ClarifaiConcept>?
)

data class ClarifaiOutput(
    val data: ClarifaiOutputData?
)

data class ClarifaiResponse(
    val outputs: List<ClarifaiOutput>?
)