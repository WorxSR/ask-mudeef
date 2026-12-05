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
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom

data class GoogleIdCredentialResult(
    val idToken: String,
    val rawNonce: String,
    val email: String?,
    val displayName: String?,
)

class GoogleCredentialCancelledException(
    val elapsedMs: Long,
    val detail: String = "",
) : Exception(detail.ifBlank { "Cancelled" })

class GoogleCredentialUnavailableException(
    message: String,
    val noAccountsOnDevice: Boolean = false,
) : Exception(message)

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

    private fun extractGoogleCredentialResult(
        response: GetCredentialResponse,
        rawNonce: String,
    ): Result<GoogleIdCredentialResult> {
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return try {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(
                    GoogleIdCredentialResult(
                        idToken = googleCred.idToken,
                        rawNonce = rawNonce,
                        email = googleCred.id,
                        displayName = googleCred.displayName,
                    ),
                )
            } catch (e: GoogleIdTokenParsingException) {
                Result.failure(
                    GoogleCredentialUnavailableException(
                        message = e.message ?: "Invalid Google ID token credential",
                        noAccountsOnDevice = false,
                    ),
                )
            }
        }
        return Result.failure(
            GoogleCredentialUnavailableException(
                message = "Unsupported credential type",
                noAccountsOnDevice = false,
            ),
        )
    }

    suspend fun requestGoogleIdToken(
        activityContext: Context,
        webClientId: String,
    ): Result<GoogleIdCredentialResult> {
        val startedAt = System.currentTimeMillis()
        val cleanClientId = webClientId.trim()
        val hostActivity = activityContext.findActivity()
            ?: return Result.failure(
                GoogleCredentialUnavailableException(
                    message = "No Activity host for Credential Manager",
                    noAccountsOnDevice = true,
                ),
            )
        val credentialManager = CredentialManager.create(hostActivity)
        val rawNonce = generateRawNonce()
        val hashedNonce = sha256Hex(rawNonce)

        val googleAuthorizedOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(cleanClientId)
            .setAutoSelectEnabled(true)
            .setNonce(hashedNonce)
            .build()

        val googleAllAccountsOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(cleanClientId)
            .setAutoSelectEnabled(false)
            .setNonce(hashedNonce)
            .build()

        val signInWithGoogleButtonOption = GetSignInWithGoogleOption.Builder(serverClientId = cleanClientId)
            .setNonce(hashedNonce)
            .build()

        val attempts = listOf(
            GetCredentialRequest.Builder().addCredentialOption(googleAuthorizedOption).build(),
            GetCredentialRequest.Builder().addCredentialOption(googleAllAccountsOption).build(),
            GetCredentialRequest.Builder().addCredentialOption(signInWithGoogleButtonOption).build(),
        )

        var allAttemptsMissingCredentials = true
        var lastError: Throwable? = null

        for (request in attempts) {
            try {
                val response = kotlinx.coroutines.withTimeoutOrNull(90_000L) {
                    credentialManager.getCredential(
                        context = hostActivity,
                        request = request,
                    )
                } ?: return Result.failure(
                    GoogleCredentialUnavailableException(
                        message = "Credential Manager timed out",
                        noAccountsOnDevice = false,
                    ),
                )
                return extractGoogleCredentialResult(response, rawNonce)
            } catch (e: GetCredentialCancellationException) {
                val detail = e.errorMessage?.toString()?.trim().orEmpty()
                return Result.failure(
                    GoogleCredentialCancelledException(
                        elapsedMs = System.currentTimeMillis() - startedAt,
                        detail = detail,
                    ),
                )
            } catch (e: GetCredentialInterruptedException) {
                val detail = e.errorMessage?.toString()?.trim().orEmpty()
                return Result.failure(
                    GoogleCredentialCancelledException(
                        elapsedMs = System.currentTimeMillis() - startedAt,
                        detail = detail,
                    ),
                )
            } catch (e: NoCredentialException) {
                lastError = e
                // Continue trying the next native Credential Manager option
            } catch (e: GetCredentialUnsupportedException) {
                lastError = e
                // Device lacks native Credential Manager support -> can fall back if all attempts unavailable
            } catch (e: GetCredentialProviderConfigurationException) {
                lastError = e
            } catch (e: GetCredentialException) {
                allAttemptsMissingCredentials = false
                lastError = e
                break
            } catch (e: Exception) {
                allAttemptsMissingCredentials = false
                lastError = e
                break
            }
        }

        return Result.failure(
            GoogleCredentialUnavailableException(
                message = lastError?.message ?: if (allAttemptsMissingCredentials) {
                    "No Google account available on device"
                } else {
                    "Google Credential Manager failed"
                },
                noAccountsOnDevice = allAttemptsMissingCredentials,
            ),
        )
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
