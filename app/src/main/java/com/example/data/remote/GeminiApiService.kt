package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class GeminiFunctionCall(
    val name: String,
    val args: Map<String, @JvmSuppressWildcards Any?>? = null,
)

data class GeminiFunctionResponse(
    val name: String,
    val response: Map<String, @JvmSuppressWildcards Any?>,
)

data class GeminiInlineData(
    val mimeType: String,
    val data: String,
)

data class GeminiPart(
    val text: String? = null,
    val inlineData: GeminiInlineData? = null,
    val functionCall: GeminiFunctionCall? = null,
    val functionResponse: GeminiFunctionResponse? = null,
)

data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>,
)

data class GeminiSchema(
    val type: String,
    val description: String? = null,
    val enum: List<String>? = null,
    val properties: Map<String, GeminiSchema>? = null,
    val required: List<String>? = null,
)

data class GeminiFunctionDeclaration(
    val name: String,
    val description: String,
    val parameters: GeminiSchema,
)

data class GeminiTool(
    val functionDeclarations: List<GeminiFunctionDeclaration>,
)

data class GeminiGenerationConfig(
    val temperature: Double? = null,
    val maxOutputTokens: Int = 1024,
    val responseMimeType: String? = null,
)

data class GeminiGenerateRequest(
    val systemInstruction: GeminiContent? = null,
    val contents: List<GeminiContent>,
    val tools: List<GeminiTool>? = null,
    val generationConfig: GeminiGenerationConfig = GeminiGenerationConfig(),
)

data class GeminiCandidate(
    val content: GeminiContent? = null,
    val finishReason: String? = null,
)

data class GeminiApiErrorBody(
    val code: Int? = null,
    val message: String? = null,
    val status: String? = null,
)

data class GeminiGenerateResponse(
    val candidates: List<GeminiCandidate>? = null,
    val error: GeminiApiErrorBody? = null,
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GeminiGenerateRequest,
    ): Response<GeminiGenerateResponse>
}

object GeminiServiceFactory {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    fun create(): GeminiApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()

        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }
}
