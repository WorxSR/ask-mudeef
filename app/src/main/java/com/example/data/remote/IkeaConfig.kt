package com.example.data.remote

import com.example.BuildConfig

data class IkeaRapidApiCredentials(
    val apiKey: String,
    val host: String = "ikea10.p.rapidapi.com",
) {
    val isConfigured: Boolean
        get() = apiKey.isNotBlank() &&
            apiKey != "MY_RAPIDAPI_KEY" &&
            !apiKey.startsWith("YOUR_", ignoreCase = true)
}

object IkeaConfig {
    fun current(): IkeaRapidApiCredentials = IkeaRapidApiCredentials(
        apiKey = BuildConfig.RAPIDAPI_KEY.trim(),
    )
}
