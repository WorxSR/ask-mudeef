package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.security.MessageDigest
import java.security.SecureRandom

data class GoogleIdCredentialResult(
    val idToken: String,
    val rawNonce: String,
    val email: String?,
    val displayName: String?,
)

class GoogleCredentialCancelledException(val elapsedMs: Long) : Exception("Cancelled")
class GoogleCredentialUnavailableException(message: String) : Exception(message)

object GoogleSignInHelper {
    private val secureRandom = SecureRandom()

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private fun generateRawNonce(byteLength: Int = 32): String {
        val bytes = ByteArray(byteLength)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun requestGoogleIdToken(
        activityContext: Context,
        webClientId: String,
    ): Result<GoogleIdCredentialResult> {
        val startedAt = System.currentTimeMillis()
        val hostActivity = activityContext.findActivity()
            ?: return Result.failure(GoogleCredentialUnavailableException("No Activity host for Credential Manager"))
        return try {
            val rawNonce = generateRawNonce()
            val hashedNonce = sha256Hex(rawNonce)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
                .setNonce(hashedNonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val credentialManager = CredentialManager.create(hostActivity)
            val response = kotlinx.coroutines.withTimeoutOrNull(30_000L) {
                credentialManager.getCredential(
                    context = hostActivity,
                    request = request,
                )
            } ?: return Result.failure(GoogleCredentialUnavailableException("Credential Manager timed out"))
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(
                    GoogleIdCredentialResult(
                        idToken = googleCred.idToken,
                        rawNonce = rawNonce,
                        email = googleCred.id,
                        displayName = googleCred.displayName,
                    ),
                )
            } else {
                Result.failure(GoogleCredentialUnavailableException("Unsupported credential type"))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(GoogleCredentialCancelledException(System.currentTimeMillis() - startedAt))
        } catch (e: NoCredentialException) {
            Result.failure(GoogleCredentialUnavailableException(e.message ?: "No Google account on device"))
        } catch (e: Exception) {
            Result.failure(GoogleCredentialUnavailableException(e.message ?: "Credential Manager unavailable"))
        }
    }

    fun launchOAuthBrowser(context: Context, authUrl: String): Result<Unit> {
        val uri = runCatching { Uri.parse(authUrl) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid OAuth URL"))
        val hostActivity = context.findActivity()
        val pm = context.packageManager

        // Prefer Chrome Custom Tabs inside the same Activity task so OAuth callback returns smoothly
        val customTabsAttempt = runCatching {
            val customTabsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                putExtra("android.support.customtabs.extra.SESSION", null as Bundle?)
                if (hostActivity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            if (customTabsIntent.resolveActivity(pm) == null) {
                error("No browser available for Custom Tabs")
            }
            (hostActivity ?: context).startActivity(customTabsIntent)
        }
        if (customTabsAttempt.isSuccess) {
            return Result.success(Unit)
        }

        // Fallback to any standard external browser
        return runCatching {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (fallbackIntent.resolveActivity(pm) == null) {
                error("No browser app found to open Google Sign-In")
            }
            context.startActivity(fallbackIntent)
        }
    }

    suspend fun clearCredentials(context: Context) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
