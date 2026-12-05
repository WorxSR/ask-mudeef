package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.MudeefMoshi
import com.example.data.model.SavedAddress
import com.example.data.model.UserSession
import kotlinx.coroutines.flow.first

private val Context.authDataStore by preferencesDataStore(name = "mudeef_auth_prefs")

class AuthSessionStore(private val context: Context) {

    private object Keys {
        val USER_ID = stringPreferencesKey("auth_user_id")
        val EMAIL = stringPreferencesKey("auth_email")
        val FULL_NAME = stringPreferencesKey("auth_full_name")
        val PHONE = stringPreferencesKey("auth_phone")
        val AVATAR_URL = stringPreferencesKey("auth_avatar_url")
        val PROVIDER = stringPreferencesKey("auth_provider")
        val ACCESS_TOKEN = stringPreferencesKey("auth_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("auth_refresh_token")
        val EXPIRES_AT = longPreferencesKey("auth_expires_at")
        val PKCE_VERIFIER = stringPreferencesKey("auth_pkce_verifier")
        val ROLE = stringPreferencesKey("auth_role")
        val PROFILE_ID = stringPreferencesKey("auth_profile_id")
        val WALLET_BALANCE = doublePreferencesKey("auth_wallet_balance")
        val WALLET_PHONE = stringPreferencesKey("auth_wallet_phone")
    }

    private fun addressesKey(userId: String) = stringPreferencesKey("saved_addresses_$userId")

    suspend fun loadSession(): UserSession? {
        val prefs = context.authDataStore.data.first()
        val userId = prefs[Keys.USER_ID].orEmpty()
        val token = prefs[Keys.ACCESS_TOKEN].orEmpty()
        if (userId.isBlank() || token.isBlank()) return null
        return UserSession(
            userId = userId,
            email = prefs[Keys.EMAIL].orEmpty(),
            fullName = prefs[Keys.FULL_NAME].orEmpty(),
            phone = prefs[Keys.PHONE].orEmpty(),
            avatarUrl = prefs[Keys.AVATAR_URL]?.takeIf { it.isNotBlank() },
            provider = prefs[Keys.PROVIDER].orEmpty().ifBlank { "email" },
            accessToken = token,
            refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty(),
            expiresAtEpochSec = prefs[Keys.EXPIRES_AT] ?: 0L,
            role = prefs[Keys.ROLE].orEmpty(),
            profileId = prefs[Keys.PROFILE_ID].orEmpty(),
            walletBalance = prefs[Keys.WALLET_BALANCE] ?: 0.0,
            walletPhone = prefs[Keys.WALLET_PHONE].orEmpty(),
        )
    }

    suspend fun saveSession(session: UserSession) {
        context.authDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = session.userId
            prefs[Keys.EMAIL] = session.email
            prefs[Keys.FULL_NAME] = session.fullName
            prefs[Keys.PHONE] = session.phone
            prefs[Keys.AVATAR_URL] = session.avatarUrl.orEmpty()
            prefs[Keys.PROVIDER] = session.provider
            prefs[Keys.ACCESS_TOKEN] = session.accessToken
            prefs[Keys.REFRESH_TOKEN] = session.refreshToken
            prefs[Keys.EXPIRES_AT] = session.expiresAtEpochSec
            prefs[Keys.ROLE] = session.role
            prefs[Keys.PROFILE_ID] = session.profileId
            prefs[Keys.WALLET_BALANCE] = session.walletBalance
            prefs[Keys.WALLET_PHONE] = session.walletPhone
        }
    }

    suspend fun clearSession() {
        context.authDataStore.edit { prefs ->
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.EMAIL)
            prefs.remove(Keys.FULL_NAME)
            prefs.remove(Keys.PHONE)
            prefs.remove(Keys.AVATAR_URL)
            prefs.remove(Keys.PROVIDER)
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.EXPIRES_AT)
            prefs.remove(Keys.ROLE)
            prefs.remove(Keys.PROFILE_ID)
            prefs.remove(Keys.WALLET_BALANCE)
            prefs.remove(Keys.WALLET_PHONE)
        }
    }

    suspend fun savePkceVerifier(verifier: String) {
        context.authDataStore.edit { prefs ->
            prefs[Keys.PKCE_VERIFIER] = verifier
        }
    }

    suspend fun peekPkceVerifier(): String? {
        val prefs = context.authDataStore.data.first()
        return prefs[Keys.PKCE_VERIFIER]?.takeIf { it.isNotBlank() }
    }

    suspend fun clearPkceVerifier() {
        context.authDataStore.edit { it.remove(Keys.PKCE_VERIFIER) }
    }

    suspend fun consumePkceVerifier(): String? {
        val verifier = peekPkceVerifier()
        clearPkceVerifier()
        return verifier
    }

    suspend fun loadSavedAddresses(userId: String): List<SavedAddress> {
        if (userId.isBlank()) return emptyList()
        val prefs = context.authDataStore.data.first()
        val raw = prefs[addressesKey(userId)].orEmpty()
        return MudeefMoshi.decodeSavedAddresses(raw)
    }

    suspend fun saveSavedAddresses(userId: String, addresses: List<SavedAddress>) {
        if (userId.isBlank()) return
        context.authDataStore.edit { prefs ->
            prefs[addressesKey(userId)] = MudeefMoshi.encodeSavedAddresses(addresses)
        }
    }
}
