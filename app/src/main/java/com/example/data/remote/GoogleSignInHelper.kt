package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.net.Uri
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

class GoogleCredentialCancelledException : Exception("Cancelled")
class GoogleCredentialUnavailableException(message: String) : Exception(message)

object GoogleSignInHelper {
    private val secureRandom = SecureRandom()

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
        return try {
            val rawNonce = generateRawNonce()
            val hashedNonce = sha256Hex(rawNonce)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
                .setNonce(hashedNonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val credentialManager = CredentialManager.create(activityContext)
            val wrappedContext = MutableContextWrapper(activityContext)
            val response = credentialManager.getCredential(
                context = wrappedContext,
                request = request,
            )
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
            Result.failure(GoogleCredentialCancelledException())
        } catch (e: NoCredentialException) {
            Result.failure(GoogleCredentialUnavailableException(e.message ?: "No Google account on device"))
        } catch (e: Exception) {
            Result.failure(GoogleCredentialUnavailableException(e.message ?: "Credential Manager unavailable"))
        }
    }

    fun launchOAuthBrowser(context: Context, authUrl: String): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun clearCredentials(context: Context) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
    }
}
