package com.example.data.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GoogleSignInHelper(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    private val tag = "GoogleSignInHelper"

    companion object {
        const val PREF_GOOGLE_WEB_CLIENT_ID = "google_web_client_id"
        // Standard Web Client ID for provisioned Firebase project gen-lang-client-0084024538 (Project number: 853828113273)
        const val DEFAULT_WEB_CLIENT_ID = "853828113273-2l04af3sfu9vstb38nroakhp4ls9bmjb.apps.googleusercontent.com"
    }

    fun getWebClientId(): String {
        try {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            if (resId != 0) {
                val fromRes = context.getString(resId)
                if (fromRes.isNotBlank()) return fromRes
            }
        } catch (e: Exception) {
            Log.w(tag, "Resource lookup for default_web_client_id: ${e.message}")
        }

        val fromPrefs = secureStorage.getString(PREF_GOOGLE_WEB_CLIENT_ID, "")
        if (fromPrefs.isNotBlank()) return fromPrefs

        return DEFAULT_WEB_CLIENT_ID
    }

    fun saveWebClientId(clientId: String) {
        if (clientId.isNotBlank()) {
            secureStorage.saveString(PREF_GOOGLE_WEB_CLIENT_ID, clientId.trim())
        }
    }

    fun findActivity(targetContext: Context): Activity? {
        var current = targetContext
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    /**
     * Runs Jetpack Credential Manager on Main thread (required for system Sign-In bottom sheet),
     * trying GetSignInWithGoogleOption first and falling back to GetGoogleIdOption if needed.
     */
    suspend fun getGoogleIdToken(activityContext: Context): Result<String> = withContext(Dispatchers.Main) {
        val resolvedContext = findActivity(activityContext) ?: activityContext
        val serverClientId = getWebClientId()
        Log.d(tag, "Initiating CredentialManager with Web Client ID: $serverClientId")

        val credentialManager = try {
            CredentialManager.create(resolvedContext)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        // Attempt 1: Explicit "Sign in with Google" button option
        var lastError: Exception? = null
        val attempt1Start = System.currentTimeMillis()
        try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId).build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = resolvedContext
            )
            val credential = result.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                return@withContext Result.success(googleIdTokenCredential.idToken)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            val elapsed = System.currentTimeMillis() - attempt1Start
            if (elapsed >= 1800L) {
                Log.i(tag, "User cancelled Google Sign-In after ${elapsed}ms.")
                return@withContext Result.failure(Exception("Google Sign-In was cancelled by user."))
            }
            lastError = Exception("CREDENTIAL_MANAGER_AUTO_CANCELED: ${e.message ?: "Play Services cancelled instantly"}")
            Log.w(tag, "GetSignInWithGoogleOption cancelled quickly (${elapsed}ms); trying GetGoogleIdOption...")
        } catch (e: Exception) {
            lastError = e
            Log.w(tag, "GetSignInWithGoogleOption failed (${e.javaClass.simpleName}: ${e.message}); trying GetGoogleIdOption...")
        }

        // Attempt 2: One-Tap / Google ID option fallback
        val attempt2Start = System.currentTimeMillis()
        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(
                request = request,
                context = resolvedContext
            )
            val credential = result.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                return@withContext Result.success(googleIdTokenCredential.idToken)
            }
            return@withContext Result.failure(Exception("Credential received is not a Google ID Token."))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            val elapsed = System.currentTimeMillis() - attempt2Start
            if (elapsed >= 1800L) {
                Log.i(tag, "User cancelled Google One-Tap Sign-In after ${elapsed}ms.")
                return@withContext Result.failure(Exception("Google Sign-In was cancelled by user."))
            }
            Log.w(tag, "GetGoogleIdOption cancelled quickly (${elapsed}ms); allowing OAuth fallback.")
            return@withContext Result.failure(
                lastError ?: Exception("CREDENTIAL_MANAGER_AUTO_CANCELED: ${e.message ?: "Play Services cancelled"}")
            )
        } catch (e: NoCredentialException) {
            Log.w(tag, "NoCredentialException in CredentialManager: ${e.message}")
            return@withContext Result.failure(lastError ?: e)
        } catch (e: GetCredentialException) {
            Log.e(tag, "GetCredentialException in CredentialManager: ${e.message}", e)
            return@withContext Result.failure(lastError ?: e)
        } catch (e: Exception) {
            Log.e(tag, "Unexpected CredentialManager error: ${e.message}", e)
            return@withContext Result.failure(lastError ?: e)
        }
    }
}
