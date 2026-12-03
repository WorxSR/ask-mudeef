package com.example.data.remote

import com.example.BuildConfig

data class GoogleAuthConfig(
    val webClientId: String,
) {
    val isConfigured: Boolean
        get() = webClientId.isNotBlank() &&
            webClientId != "MY_GOOGLE_WEB_CLIENT_ID" &&
            !webClientId.startsWith("YOUR_", ignoreCase = true)
}

object AuthConfig {
    const val OAUTH_REDIRECT_URI = "com.aistudio.mudeef.kxzqvm://auth-callback"

    fun googleConfig(): GoogleAuthConfig = GoogleAuthConfig(
        webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim().trim('"', '\'').trim(),
    )
}
