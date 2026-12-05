package com.example.data.remote

import com.example.data.model.MudeefMoshi
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

interface SupabaseAuthService {
    @POST("auth/v1/signup")
    suspend fun signUp(
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
    ): Response<Map<String, Any?>>

    @POST("auth/v1/token")
    suspend fun token(
        @Query("grant_type") grantType: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
    ): Response<Map<String, Any?>>

    @GET("auth/v1/user")
    suspend fun getUser(
        @Header("Authorization") authorization: String,
    ): Response<Map<String, Any?>>

    @PUT("auth/v1/user")
    suspend fun updateUser(
        @Header("Authorization") authorization: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
    ): Response<Map<String, Any?>>

    @POST("auth/v1/logout")
    suspend fun logout(
        @Header("Authorization") authorization: String,
    ): Response<Unit>

    @GET("rest/v1/user_profiles")
    suspend fun fetchUserProfile(
        @Header("Authorization") authorization: String,
        @Query("id") idFilter: String,
        @Query("select") select: String = "*",
    ): Response<List<Map<String, Any?>>>

    @GET("rest/v1/user_profiles")
    suspend fun queryUserProfiles(
        @Header("Authorization") authorization: String,
        @retrofit2.http.QueryMap filters: Map<String, String>,
        @Query("select") select: String = "*",
        @Query("limit") limit: Int = 1,
    ): Response<List<Map<String, Any?>>>

    @Headers("Prefer: resolution=merge-duplicates,return=representation")
    @POST("rest/v1/user_profiles")
    suspend fun upsertUserProfile(
        @Header("Authorization") authorization: String,
        @Body payload: Map<String, @JvmSuppressWildcards Any?>,
    ): Response<List<Map<String, Any?>>>
}

object SupabaseAuthServiceFactory {
    fun create(credentials: SupabaseCredentials): SupabaseAuthService {
        val logging = HttpLoggingInterceptor().apply {
            // Keep Level.BASIC so credentials, passwords, and Bearer tokens are never logged
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("apikey", credentials.anonKey)
                    .header("Accept", "application/json")
                    .header("Content-Type", "application/json")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(credentials.normalizedBaseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(MudeefMoshi.instance))
            .build()
            .create(SupabaseAuthService::class.java)
    }
}

data class ParsedAuthResult(
    val session: UserSession?,
    val addresses: List<SavedAddress>,
    val needsEmailConfirmation: Boolean = false,
)

data class OAuthCallbackParams(
    val code: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresInSec: Long? = null,
    val error: String? = null,
)

object SupabaseAuthParser {

    private val secureRandom = SecureRandom()

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(48)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun computeS256Challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildGoogleOAuthUrl(
        credentials: SupabaseCredentials,
        redirectTo: String,
        codeChallenge: String,
    ): String? {
        val base = "${credentials.normalizedBaseUrl}auth/v1/authorize".toHttpUrlOrNull() ?: return null
        return base.newBuilder()
            .addQueryParameter("provider", "google")
            .addQueryParameter("redirect_to", redirectTo)
            .addQueryParameter("code_challenge", codeChallenge)
            .addQueryParameter("code_challenge_method", "s256")
            .build()
            .toString()
    }

    fun extractCallbackParams(uriString: String): OAuthCallbackParams {
        val trimmed = uriString.trim()
        val queryPart = trimmed.substringAfter("?", "").substringBefore("#")
        val fragmentPart = trimmed.substringAfter("#", "")

        val params = linkedMapOf<String, String>()
        listOf(queryPart, fragmentPart).forEach { part ->
            if (part.isNotBlank()) {
                part.split("&").forEach { pair ->
                    val idx = pair.indexOf("=")
                    if (idx > 0) {
                        val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        params[k] = v
                    }
                }
            }
        }
        return OAuthCallbackParams(
            code = params["code"]?.takeIf { it.isNotBlank() },
            accessToken = params["access_token"]?.takeIf { it.isNotBlank() },
            refreshToken = params["refresh_token"]?.takeIf { it.isNotBlank() },
            expiresInSec = params["expires_in"]?.toLongOrNull(),
            error = params["error_description"] ?: params["error"],
        )
    }

    @Suppress("UNCHECKED_CAST")
    fun parseAuthPayload(
        body: Map<String, Any?>,
        fallbackAccessToken: String = "",
        fallbackRefreshToken: String = "",
    ): ParsedAuthResult {
        val accessToken = (body["access_token"] as? String)?.trim().orEmpty().ifBlank { fallbackAccessToken }
        val refreshToken = (body["refresh_token"] as? String)?.trim().orEmpty().ifBlank { fallbackRefreshToken }
        val expiresAt = (body["expires_at"] as? Number)?.toLong()
            ?: ((body["expires_in"] as? Number)?.toLong()?.let { (System.currentTimeMillis() / 1000L) + it } ?: 0L)

        // /auth/v1/user returns the user object directly at root; /token returns {"access_token": ..., "user": {...}}
        val userMap = (body["user"] as? Map<String, Any?>)
            ?: if (body["id"] is String && body["email"] != null) body else null

        if (userMap == null) {
            return ParsedAuthResult(session = null, addresses = emptyList(), needsEmailConfirmation = false)
        }

        val userId = userMap["id"]?.toString()?.trim().orEmpty()
        val email = userMap["email"]?.toString()?.trim().orEmpty()
        val appMeta = userMap["app_metadata"] as? Map<String, Any?> ?: emptyMap()
        val userMeta = userMap["user_metadata"] as? Map<String, Any?> ?: emptyMap()
        val identityData = ((userMap["identities"] as? List<*>)
            ?.firstOrNull() as? Map<String, Any?>)
            ?.get("identity_data") as? Map<String, Any?>
            ?: emptyMap()

        val fullName = (userMeta["full_name"] as? String)
            ?: (userMeta["name"] as? String)
            ?: (identityData["full_name"] as? String)
            ?: (identityData["name"] as? String)
            ?: ""
        val phone = (userMeta["phone"] as? String)
            ?: (userMap["phone"] as? String)
            ?: ""
        val avatarUrl = (userMeta["avatar_url"] as? String)
            ?: (userMeta["picture"] as? String)
            ?: (identityData["avatar_url"] as? String)
            ?: (identityData["picture"] as? String)
        val provider = (appMeta["provider"] as? String)?.takeIf { it.isNotBlank() } ?: "email"
        val metaRole = (userMeta["role"] as? String)
            ?: (userMeta["user_role"] as? String)
            ?: (userMeta["account_role"] as? String)
            ?: (userMeta["account_type"] as? String)
            ?: (appMeta["role"] as? String)?.takeUnless {
                it.equals("authenticated", ignoreCase = true) || it.equals("anon", ignoreCase = true)
            }
            ?: (userMap["role"] as? String)?.takeUnless {
                it.equals("authenticated", ignoreCase = true) || it.equals("anon", ignoreCase = true)
            }
            ?: ""

        val metaWalletBalance = listOf("wallet_balance", "balance", "wallet", "credit_balance")
            .firstNotNullOfOrNull { key ->
                val raw = userMeta[key] ?: userMap[key]
                when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.trim().toDoubleOrNull()
                    else -> null
                }
            } ?: 0.0
        val metaWalletPhone = listOf(
            "wallet_phone",
            "mobile_wallet_phone",
            "bank_wallet_phone",
            "instapay_phone",
            "ewallet_phone",
            "wallet_mobile",
        ).firstNotNullOfOrNull { key ->
            (userMeta[key] as? String)?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        }.orEmpty()

        val metadataAddresses = parseSavedAddresses(userMeta["saved_addresses"], userId)
        val fallbackProfileAddress = (userMeta["address"] as? String)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { rawAddr ->
                profileAddressToSavedAddress(
                    userId = userId,
                    rawAddress = rawAddr,
                    phone = phone.trim(),
                )
            }
        val parsedAddresses = if (metadataAddresses.isNotEmpty()) {
            metadataAddresses
        } else {
            listOfNotNull(fallbackProfileAddress)
        }

        if (accessToken.isBlank()) {
            return ParsedAuthResult(
                session = null,
                addresses = parsedAddresses,
                needsEmailConfirmation = userId.isNotEmpty(),
            )
        }

        val session = UserSession(
            userId = userId,
            email = email,
            fullName = fullName.trim(),
            phone = phone.trim(),
            avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
            provider = provider,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
            role = metaRole.trim(),
            profileId = userId,
            walletBalance = metaWalletBalance,
            walletPhone = metaWalletPhone,
        )
        return ParsedAuthResult(session = session, addresses = parsedAddresses, needsEmailConfirmation = false)
    }

    fun serializeAddressesForMetadata(addresses: List<SavedAddress>): List<Map<String, Any?>> =
        addresses.map { addr ->
            mapOf(
                "id" to addr.id,
                "label" to addr.label,
                "area" to addr.area,
                "block" to addr.block,
                "street" to addr.street,
                "house" to addr.house,
                "phone" to addr.phone,
                "is_default" to addr.isDefault,
                "created_at" to addr.createdAt,
            )
        }

    fun profileAddressToSavedAddress(
        userId: String,
        rawAddress: String,
        phone: String = "",
        preferArabic: Boolean = true,
        isDefault: Boolean = true,
    ): SavedAddress? {
        val clean = rawAddress.trim()
        if (clean.isEmpty()) return null
        val commaIdx = clean.indexOf(',')
        val areaPart = if (commaIdx > 0) clean.substring(0, commaIdx).trim() else clean
        val detailPart = if (commaIdx > 0) clean.substring(commaIdx + 1).trim() else ""
        return SavedAddress(
            id = "profile_addr_$userId",
            userId = userId,
            label = if (preferArabic) "العنوان المسجل" else "Saved Address",
            area = areaPart,
            house = detailPart,
            phone = phone.trim(),
            isDefault = isDefault,
        )
    }

    fun parseSavedAddresses(raw: Any?, userId: String): List<SavedAddress> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapIndexedNotNull { idx, item ->
            val map = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val area = map["area"]?.toString()?.trim().orEmpty()
            if (area.isEmpty()) return@mapIndexedNotNull null
            SavedAddress(
                id = map["id"]?.toString()?.takeIf { it.isNotBlank() } ?: "addr_${userId}_$idx",
                userId = userId,
                label = map["label"]?.toString()?.trim().orEmpty(),
                area = area,
                block = map["block"]?.toString()?.trim().orEmpty(),
                street = map["street"]?.toString()?.trim().orEmpty(),
                house = map["house"]?.toString()?.trim().orEmpty(),
                phone = map["phone"]?.toString()?.trim().orEmpty(),
                isDefault = (map["is_default"] as? Boolean) ?: (idx == 0),
                createdAt = (map["created_at"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            )
        }
    }

    fun parseErrorMessage(rawErrorBody: String?, preferArabic: Boolean): String {
        val body = rawErrorBody.orEmpty()
        val parsedMap = runCatching {
            @Suppress("UNCHECKED_CAST")
            MudeefMoshi.instance.adapter(Any::class.java).fromJson(body) as? Map<String, Any?>
        }.getOrNull()
        val rawMsg = (parsedMap?.get("msg") as? String)
            ?: (parsedMap?.get("error_description") as? String)
            ?: (parsedMap?.get("message") as? String)
            ?: (parsedMap?.get("error") as? String)
            ?: body.take(180)
        val lower = rawMsg.lowercase()
        return when {
            lower.contains("invalid login credentials") -> if (preferArabic) {
                "البريد الإلكتروني أو كلمة المرور غير صحيحة."
            } else {
                "Invalid email or password."
            }
            lower.contains("already registered") || lower.contains("already exists") -> if (preferArabic) {
                "هذا البريد الإلكتروني مسجل مسبقاً. يرجى تسجيل الدخول."
            } else {
                "This email is already registered. Please sign in."
            }
            lower.contains("email not confirmed") -> if (preferArabic) {
                "يرجى تأكيد بريدك الإلكتروني أولاً من الرسالة المرسلة إليك."
            } else {
                "Please confirm your email address first."
            }
            lower.contains("at least 6 characters") -> if (preferArabic) {
                "كلمة المرور يجب أن تكون 6 أحرف على الأقل."
            } else {
                "Password must be at least 6 characters."
            }
            lower.contains("provider is not enabled") -> if (preferArabic) {
                "تسجيل الدخول بحساب جوجل غير مفعّل حالياً."
            } else {
                "Google sign-in is not currently enabled."
            }
            lower.contains("flow_state") || lower.contains("flow state") || lower.contains("code verifier") -> if (preferArabic) {
                "انتهت صلاحية جلسة التحقق من جوجل. يرجى المحاولة مرة أخرى."
            } else {
                "Google verification session expired. Please try again."
            }
            lower.contains("unacceptable audience") || lower.contains("invalid id_token") -> if (preferArabic) {
                "تعذر التحقق من حساب جوجل، يرجى المحاولة مرة أخرى."
            } else {
                "Google Web Client ID verification failed."
            }
            rawMsg.isNotBlank() -> rawMsg
            else -> if (preferArabic) "تعذر إتمام المصادقة، حاول مرة أخرى." else "Authentication failed. Please try again."
        }
    }
}
