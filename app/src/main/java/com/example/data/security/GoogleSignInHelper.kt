package com.example.data.security

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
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
import java.security.MessageDigest

class GoogleSignInHelper(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {
    private val tag = "GoogleSignInHelper"

    companion object {
        const val PREF_GOOGLE_WEB_CLIENT_ID = "google_web_client_id"
        // Web Client ID for provisioned Firebase project gen-lang-client-0084024538 (Project number: 853828113273)
        const val DEFAULT_WEB_CLIENT_ID = "853828113273-2l04af3sfu9vstb38nroakhp4ls9bmjb.apps.googleusercontent.com"
        // SHA-1 registered in app/google-services.json for com.abhishekbhusal.priya
        const val REGISTERED_CERT_HASH_HEX = "331320c9058601dff4e27a3104da9fbcfa563f9f"
        const val AUTO_FALLBACK_PREFIX = "CREDENTIAL_MANAGER_AUTO_FALLBACK:"
        const val USER_CANCELLED_MESSAGE = "Google Sign-In was cancelled by user."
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
     * Reads the active APK signing certificate SHA-1 (colon-separated uppercase hex).
     * Returns null if unavailable (e.g., Robolectric test environment).
     */
    @Suppress("DEPRECATION")
    fun getAppSigningSha1(): String? {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = pkgInfo.signingInfo ?: return null
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                pkgInfo.signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (e: Exception) {
            Log.w(tag, "Could not inspect APK signing SHA-1: ${e.message}")
            null
        }
    }

    fun isSigningCertificateRegistered(): Boolean? {
        val sha1 = getAppSigningSha1() ?: return null
        val normalized = sha1.replace(":", "").lowercase()
        return normalized == REGISTERED_CERT_HASH_HEX.lowercase()
    }

    fun buildDiagnosticsSummary(): String {
        val sha1 = getAppSigningSha1() ?: "unavailable"
        val match = isSigningCertificateRegistered()
        val status = when (match) {
            true -> "MATCHES google-services.json"
            false -> "MISMATCH (expected 33:13:20:C9:...:3F:9F)"
            null -> "UNKNOWN"
        }
        return "pkg=${context.packageName} | sha1=$sha1 ($status)"
    }

    /**
     * Runs Jetpack Credential Manager on Main thread (required for system Sign-In bottom sheet),
     * trying GetSignInWithGoogleOption first and falling back to GetGoogleIdOption in a separate
     * request. If the runtime APK signing SHA-1 does not match google-services.json, immediately
     * signals AUTO_FALLBACK so the ViewModel launches SHA-1-independent Browser Google Sign-In.
     */
    suspend fun getGoogleIdToken(activityContext: Context): Result<String> = withContext(Dispatchers.Main) {
        val resolvedContext = findActivity(activityContext) ?: activityContext
        val serverClientId = getWebClientId()
        val certMatch = isSigningCertificateRegistered()
        val diagnostics = buildDiagnosticsSummary()
        Log.d(tag, "Initiating CredentialManager | clientId=$serverClientId | $diagnostics")

        if (certMatch == false) {
            Log.w(tag, "Runtime APK SHA-1 mismatch detected ($diagnostics); switching directly to Browser OAuth.")
            return@withContext Result.failure(
                Exception("$AUTO_FALLBACK_PREFIX APK signing SHA-1 does not match Firebase config ($diagnostics)")
            )
        }

        val credentialManager = try {
            CredentialManager.create(resolvedContext)
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        // Attempt 1: Explicit "Sign in with Google" button option (single option per request)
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
            val msg = e.message.orEmpty()
            Log.w(
                tag,
                "GetSignInWithGoogleOption cancelled after ${elapsed}ms: '$msg' | $diagnostics"
            )
            val looksLikeConfigError = elapsed < 4500L ||
                msg.contains("reauth", ignoreCase = true) ||
                msg.contains("developer", ignoreCase = true) ||
                msg.contains("console", ignoreCase = true) ||
                msg.contains("16", ignoreCase = true) ||
                msg.contains("10", ignoreCase = true)
            if (!looksLikeConfigError) {
                return@withContext Result.failure(Exception(USER_CANCELLED_MESSAGE))
            }
            lastError = Exception("$AUTO_FALLBACK_PREFIX Play Services cancelled (${elapsed}ms): ${msg.ifBlank { "no details" }} | $diagnostics")
        } catch (e: Exception) {
            lastError = e
            Log.w(tag, "GetSignInWithGoogleOption failed (${e.javaClass.simpleName}: ${e.message}); trying GetGoogleIdOption...")
        }

        // Attempt 2: One-Tap / Google ID option fallback (separate single-option request)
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
            val msg = e.message.orEmpty()
            Log.w(tag, "GetGoogleIdOption cancelled after ${elapsed}ms: '$msg' | $diagnostics")
            if (lastError != null || elapsed < 4500L) {
                return@withContext Result.failure(
                    lastError ?: Exception("$AUTO_FALLBACK_PREFIX Play Services cancelled (${elapsed}ms): ${msg.ifBlank { "no details" }} | $diagnostics")
                )
            }
            return@withContext Result.failure(Exception(USER_CANCELLED_MESSAGE))
        } catch (e: NoCredentialException) {
            Log.w(tag, "NoCredentialException in CredentialManager: ${e.message}")
            return@withContext Result.failure(
                lastError ?: Exception("$AUTO_FALLBACK_PREFIX No Google credential available: ${e.message}")
            )
        } catch (e: GetCredentialException) {
            Log.e(tag, "GetCredentialException in CredentialManager: ${e.type} - ${e.message}", e)
            return@withContext Result.failure(
                lastError ?: Exception("$AUTO_FALLBACK_PREFIX ${e.type}: ${e.message}")
            )
        } catch (e: Exception) {
            Log.e(tag, "Unexpected CredentialManager error: ${e.message}", e)
            return@withContext Result.failure(lastError ?: e)
        }
    }
}
