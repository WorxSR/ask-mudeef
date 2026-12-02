package com.example.data.remote

import com.example.BuildConfig

data class GeminiCredentials(
    val apiKey: String,
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() &&
            apiKey != "MY_GEMINI_API_KEY" &&
            !apiKey.startsWith("YOUR_", ignoreCase = true)
}

object GeminiConfig {
    fun current(): GeminiCredentials = GeminiCredentials(
        apiKey = BuildConfig.GEMINI_API_KEY.trim(),
    )
}
