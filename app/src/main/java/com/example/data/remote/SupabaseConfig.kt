package com.example.data.remote

import com.example.BuildConfig

data class SupabaseCredentials(
    val url: String,
    val anonKey: String,
) {
    val normalizedBaseUrl: String
        get() = url.trim().trimEnd('/') + "/"

    val isConfigured: Boolean
        get() {
            val cleanUrl = url.trim()
            val cleanKey = anonKey.trim()
            return cleanUrl.startsWith("https://") &&
                !cleanUrl.contains("YOUR_SUPABASE_URL") &&
                cleanKey.isNotEmpty() &&
                !cleanKey.contains("YOUR_SUPABASE_ANON_KEY")
        }
}

object SupabaseConfig {
    fun current(): SupabaseCredentials = SupabaseCredentials(
        url = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
    )
}
