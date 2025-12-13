package com.gunawan.magicook.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class Recipe(
    val id: Int,
    val title: String,
    val image: String? = null,
    val imageType: String? = null
)

// Ingredient item returned by /recipes/{id}/information
data class ExtendedIngredient(
    val id: Int?,
    val original: String?,   // e.g. "2 cups of flour"
    val name: String?,       // canonical name, e.g. "flour"
    val nameClean: String?,
    val amount: Double?,
    val unit: String?
)

data class RecipeInformation(
    val id: Int?,
    val title: String?,
    val image: String?,
    val readyInMinutes: Int?,
    val servings: Int?,
    val summary: String?,
    val instructions: String?,
    val extendedIngredients: List<ExtendedIngredient> = emptyList(),
    val analyzedInstructions: List<AnalyzedInstruction> = emptyList()
)

data class AnalyzedInstruction(
    val name: String?,
    val steps: List<InstructionStep> = emptyList()
)

data class InstructionStep(
    val number: Int?,
    val step: String?
)

data class AutocompleteIngredient(
    val id: Int? = null,
    val name: String
)

data class ComplexSearchResponse(
    val results: List<Recipe>
)

interface SpoonacularApi {

    @GET("food/ingredients/autocomplete")
    suspend fun autocomplete(
        @Query("query") query: String,
        @Query("number") number: Int = 10,
        @Query("apiKey") apiKey: String
    ): List<AutocompleteIngredient>

    @GET("recipes/complexSearch")
    suspend fun complexSearch(
        @Query("query") query: String,
        @Query("number") number: Int = 10,
        @Query("offset") offset: Int = 0,
        @Query("apiKey") apiKey: String
    ): ComplexSearchResponse

    @GET("recipes/findByIngredients")
    suspend fun getRecipesByIngredients(
        @Query("ingredients") ingredients: String,
        @Query("number") number: Int = 10,
        @Query("apiKey") apiKey: String
    ): List<Recipe>

    @GET("recipes/{id}/information")
    suspend fun getRecipeInformation(
        @Path("id") id: Int,
        @Query("includeNutrition") includeNutrition: Boolean = false,
        @Query("apiKey") apiKey: String
    ): RecipeInformation
}