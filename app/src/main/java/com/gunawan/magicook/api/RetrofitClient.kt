package com.gunawan.magicook.api

import com.gunawan.magicook.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.converter.moshi.MoshiConverterFactory

object RetrofitClient {
    private const val BASE_URL = "https://api.spoonacular.com/"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    val api: SpoonacularApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SpoonacularApi::class.java)
    }
}

object ClarifaiClient {

    private val okHttp = OkHttpClient.Builder().build()

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.clarifai.com/") // important
            .client(okHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    val api: ClarifaiApi by lazy {
        retrofit.create(ClarifaiApi::class.java)
    }

    fun authHeader(): String = "Key ${BuildConfig.CLARIFAI_PAT}"
    fun foodModelId(): String = BuildConfig.CLARIFAI_FOOD_MODEL_ID
    fun foodModelVersionId(): String = BuildConfig.CLARIFAI_FOOD_MODEL_VERSION_ID
}