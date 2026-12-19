package com.example.data.security

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import com.example.data.repository.PriyaFirestoreSync
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class PriyaUser(
    val id: String,
    val name: String,
    val email: String,
    val provider: String = "Google",
    val photoUrl: String = "",
    val isAuthenticated: Boolean = true,
    val callingName: String = "Boss",
    val title: String = "Boss"
) {
    val callingSalutation: String
        get() = UserNameHelper.getFullSalutation(callingName, title)

    val hindiSalutation: String
        get() = UserNameHelper.toHindiSalutation(callingName, if (title.equals("Boss", ignoreCase = true)) "बॉस" else title)
}

data class RegisteredDevice(
    val deviceId: String,
    val deviceName: String,
    val registrationDate: Long,
    val isCurrent: Boolean = false
)

class AuthenticationManager(
    private val context: Context,
    private val secureStorage: SecureStorageManager
) {

    private val tag = "AuthenticationManager"
    private val KEY_USER_ID = "auth_user_id"
    private val KEY_USER_NAME = "auth_user_name"
    private val KEY_USER_EMAIL = "auth_user_email"
    private val KEY_USER_PROVIDER = "auth_user_provider"
    private val KEY_USER_PHOTO = "auth_user_photo"
    private val KEY_CALLING_NAME = "auth_calling_name"
    private val KEY_USER_TITLE = "auth_user_title"
    private val KEY_DEVICE_ID = "auth_device_id"

    private val authScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val firestoreSync = PriyaFirestoreSync(context)

    private fun ensureFirebaseAuth(): FirebaseAuth? {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isEmpty()) {
                Log.e(tag, "FirebaseApp could not be initialized. Ensure app/google-services.json is included in the build.")
                null
            } else {
                FirebaseAuth.getInstance()
            }
        } catch (e: Exception) {
            Log.e(tag, "Firebase initialization error: ${e.message}")
            null
        }
    }

    private fun missingFirebaseError(): Exception {
        return Exception(
            "Firebase config (google-services.json) is missing inside this APK build. Rebuild with app/google-services.json or GitHub Secret GOOGLE_SERVICES_JSON."
        )
    }

    private val firebaseAuth: FirebaseAuth
        get() = ensureFirebaseAuth() ?: throw missingFirebaseError()

    private val _currentUser = MutableStateFlow<PriyaUser?>(null)
    val currentUser: StateFlow<PriyaUser?> = _currentUser

    private val _registeredDevices = MutableStateFlow<List<RegisteredDevice>>(emptyList())
    val registeredDevices: StateFlow<List<RegisteredDevice>> = _registeredDevices

    init {
        loadUser()
        initDevice()
        setupFirebaseListener()
    }

    private fun loadUser() {
        try {
            // Check real Firebase Auth active session (Persistent Session)
            val fbUser = firebaseAuth.currentUser
            if (fbUser != null) {
                val user = mapFirebaseUser(fbUser)
                _currentUser.value = user
                persistUserLocally(user)
                authScope.launch { restoreAndSyncProfile(user) }
                Log.d(tag, "Restored active Firebase session for: ${user.email} (${user.id})")
                return
            }
        } catch (e: Exception) {
            Log.w(tag, "Firebase currentUser check skipped/failed: ${e.message}")
        }

        // When no active Firebase session exists, user is unauthenticated
        _currentUser.value = null
        clearLocalUser()
    }

    private fun setupFirebaseListener() {
        try {
            firebaseAuth.addAuthStateListener { auth ->
                val fbUser = auth.currentUser
                if (fbUser != null) {
                    val user = mapFirebaseUser(fbUser)
                    _currentUser.value = user
                    persistUserLocally(user)
                    authScope.launch { restoreAndSyncProfile(user) }
                } else {
                    _currentUser.value = null
                    clearLocalUser()
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Could not attach Firebase authStateListener: ${e.message}")
        }
    }

    private suspend fun restoreAndSyncProfile(baseUser: PriyaUser) {
        val cloudResult = firestoreSync.fetchUserProfile(baseUser.id)
        val cloudProfile = cloudResult.getOrNull()
        var merged = baseUser
        if (cloudProfile != null) {
            val savedPhotoPath = if (cloudProfile.photoBase64.isNotBlank()) {
                decodeAndSaveBase64Avatar(baseUser.id, cloudProfile.photoBase64) ?: baseUser.photoUrl
            } else {
                secureStorage.getString(KEY_USER_PHOTO).ifBlank { cloudProfile.photoUrl.ifBlank { baseUser.photoUrl } }
            }
            merged = baseUser.copy(
                callingName = cloudProfile.callingName.ifBlank { baseUser.callingName },
                title = cloudProfile.title.ifBlank { baseUser.title },
                photoUrl = savedPhotoPath
            )
            persistUserLocally(merged)
            _currentUser.value = merged
        }
        firestoreSync.syncUserProfile(merged)
    }

    private fun decodeAndSaveBase64Avatar(uid: String, base64: String): String? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val avatarDir = File(context.filesDir, "profile_avatars")
            if (!avatarDir.exists()) avatarDir.mkdirs()
            val outFile = File(avatarDir, "user_avatar_${uid}.jpg")
            outFile.writeBytes(bytes)
            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            Log.w(tag, "Failed decoding cloud avatar: ${e.message}")
            null
        }
    }

    private fun mapFirebaseUser(fbUser: FirebaseUser): PriyaUser {
        val providerName = fbUser.providerData.firstOrNull { it.providerId.contains("google", ignoreCase = true) }?.providerId
            ?: fbUser.providerId.ifEmpty { "Google" }
        val rawName = fbUser.displayName?.takeIf { it.isNotBlank() } ?: fbUser.email?.substringBefore("@") ?: "Boss"
        val savedCallingName = secureStorage.getString(KEY_CALLING_NAME)
        val callingName = if (savedCallingName.isNotBlank()) {
            savedCallingName
        } else {
            UserNameHelper.extractCallingName(rawName, fbUser.email)
        }
        val savedTitle = secureStorage.getString(KEY_USER_TITLE, "Boss").ifBlank { "Boss" }
        val localSavedPhoto = secureStorage.getString(KEY_USER_PHOTO)
        val effectivePhoto = if (localSavedPhoto.isNotBlank() && localSavedPhoto.startsWith("file://")) {
            val f = Uri.parse(localSavedPhoto).path?.let { File(it) }
            if (f != null && f.exists()) localSavedPhoto else fbUser.photoUrl?.toString() ?: ""
        } else {
            localSavedPhoto.ifBlank { fbUser.photoUrl?.toString() ?: "" }
        }

        return PriyaUser(
            id = fbUser.uid,
            name = rawName,
            email = fbUser.email ?: "",
            provider = if (providerName.contains("google", ignoreCase = true)) "Google" else providerName,
            photoUrl = effectivePhoto,
            isAuthenticated = true,
            callingName = callingName,
            title = savedTitle
        )
    }

    private fun persistUserLocally(user: PriyaUser) {
        secureStorage.saveString(KEY_USER_ID, user.id)
        secureStorage.saveString(KEY_USER_NAME, user.name)
        secureStorage.saveString(KEY_USER_EMAIL, user.email)
        secureStorage.saveString(KEY_USER_PROVIDER, user.provider)
        secureStorage.saveString(KEY_USER_PHOTO, user.photoUrl)
        secureStorage.saveString(KEY_CALLING_NAME, user.callingName)
        secureStorage.saveString(KEY_USER_TITLE, user.title)
    }

    private fun clearLocalUser() {
        secureStorage.remove(KEY_USER_ID)
        secureStorage.remove(KEY_USER_NAME)
        secureStorage.remove(KEY_USER_EMAIL)
        secureStorage.remove(KEY_USER_PROVIDER)
        secureStorage.remove(KEY_USER_PHOTO)
        secureStorage.remove(KEY_CALLING_NAME)
        secureStorage.remove(KEY_USER_TITLE)
    }

    private fun initDevice() {
        var devId = secureStorage.getString(KEY_DEVICE_ID)
        if (devId.isEmpty()) {
            devId = "priya-dev-" + UUID.randomUUID().toString().substring(0, 8)
            secureStorage.saveString(KEY_DEVICE_ID, devId)
        }
        val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        _registeredDevices.value = listOf(
            RegisteredDevice(
                deviceId = devId,
                deviceName = deviceName,
                registrationDate = System.currentTimeMillis(),
                isCurrent = true
            )
        )
    }

    private fun finalizeFirebaseUser(fbUser: FirebaseUser): PriyaUser {
        val user = mapFirebaseUser(fbUser)
        persistUserLocally(user)
        _currentUser.value = user
        // Run Firestore profile restore/sync asynchronously so login UI never stalls on slow networks.
        authScope.launch { restoreAndSyncProfile(user) }
        Log.d(tag, "Successfully authenticated with Firebase: ${user.callingName} (${user.email})")
        return user
    }

    /**
     * Signs into Firebase Authentication using Google ID Token from Credential Manager.
     */
    suspend fun signInWithGoogleIdToken(idToken: String): Result<PriyaUser> = withContext(Dispatchers.IO) {
        try {
            val auth = ensureFirebaseAuth() ?: return@withContext Result.failure(missingFirebaseError())
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val fbUser = suspendCancellableCoroutine<FirebaseUser> { cont ->
                auth.signInWithCredential(credential)
                    .addOnSuccessListener { authResult ->
                        val user = authResult.user
                        if (user != null) {
                            cont.resume(user)
                        } else {
                            cont.resumeWithException(Exception("Firebase user returned is null"))
                        }
                    }
                    .addOnFailureListener { ex ->
                        cont.resumeWithException(ex)
                    }
            }
            Result.success(finalizeFirebaseUser(fbUser))
        } catch (e: Exception) {
            Log.e(tag, "Firebase Google sign-in failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * SHA-1-independent Firebase Web OAuth Google Sign-In via Chrome Custom Tabs.
     * Ensures Release APKs built in CI work cleanly even if Credential Manager rejects an upload keystore SHA-1.
     */
    suspend fun signInWithGoogleOAuthWeb(activity: android.app.Activity): Result<PriyaUser> = withContext(Dispatchers.Main) {
        try {
            val auth = ensureFirebaseAuth() ?: return@withContext Result.failure(missingFirebaseError())
            val existingPending = auth.pendingAuthResult
            val authTask = if (existingPending != null && (!existingPending.isComplete || existingPending.isSuccessful)) {
                existingPending
            } else {
                val provider = com.google.firebase.auth.OAuthProvider.newBuilder("google.com")
                    .setScopes(listOf("email", "profile"))
                    .addCustomParameter("prompt", "select_account")
                    .build()
                auth.startActivityForSignInWithProvider(activity, provider)
            }

            val fbUser = suspendCancellableCoroutine<FirebaseUser> { cont ->
                authTask
                    .addOnSuccessListener { authResult ->
                        val user = authResult.user ?: auth.currentUser
                        if (user != null) {
                            cont.resume(user)
                        } else {
                            cont.resumeWithException(Exception("Google OAuth sign-in returned no user."))
                        }
                    }
                    .addOnFailureListener { ex ->
                        cont.resumeWithException(ex)
                    }
            }
            Result.success(finalizeFirebaseUser(fbUser))
        } catch (e: Exception) {
            val code = (e as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
            val detail = if (!code.isNullOrBlank()) "[$code] ${e.localizedMessage ?: e.message}" else (e.localizedMessage ?: e.message ?: "Unknown OAuth error")
            Log.e(tag, "Firebase Google Web OAuth sign-in failed: $detail", e)
            Result.failure(Exception(detail, e))
        }
    }

    /**
     * Checks if a browser OAuth sign-in completed while the Activity was backgrounded/recreated.
     */
    suspend fun checkPendingOAuthSignIn(): Result<PriyaUser?> = withContext(Dispatchers.Main) {
        try {
            val auth = ensureFirebaseAuth() ?: return@withContext Result.success(null)
            val pendingTask = auth.pendingAuthResult ?: return@withContext Result.success(null)
            if (pendingTask.isComplete && !pendingTask.isSuccessful) {
                return@withContext Result.success(null)
            }
            val fbUser = suspendCancellableCoroutine<FirebaseUser?> { cont ->
                pendingTask
                    .addOnSuccessListener { res -> cont.resume(res.user ?: auth.currentUser) }
                    .addOnFailureListener { ex -> cont.resumeWithException(ex) }
            }
            Result.success(fbUser?.let { finalizeFirebaseUser(it) })
        } catch (e: Exception) {
            Log.w(tag, "Pending OAuth sign-in check failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Updates user's preferred calling name and title (e.g. "Abishek", "Boss").
     */
    fun updateProfile(callingName: String, title: String) {
        val current = _currentUser.value ?: return
        val updated = current.copy(
            callingName = callingName.trim().ifBlank { current.callingName },
            title = title.trim().ifBlank { current.title }
        )
        persistUserLocally(updated)
        _currentUser.value = updated
        authScope.launch { firestoreSync.syncUserProfile(updated) }
    }

    /**
     * Updates user's profile photo locally and syncs compressed base64 image to Firestore.
     * Only writes HTTP/HTTPS URIs to Firebase Auth to prevent broken file:// URIs across devices.
     */
    suspend fun updateProfilePhoto(photoUriString: String, photoBase64: String? = null): Result<PriyaUser> = withContext(Dispatchers.IO) {
        try {
            val fbUser = firebaseAuth.currentUser
            val isRemoteUrl = photoUriString.startsWith("http://") || photoUriString.startsWith("https://")
            if (fbUser != null && isRemoteUrl) {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setPhotoUri(Uri.parse(photoUriString))
                    .build()
                suspendCancellableCoroutine<Unit> { cont ->
                    fbUser.updateProfile(profileUpdates)
                        .addOnSuccessListener { cont.resume(Unit) }
                        .addOnFailureListener { ex -> cont.resumeWithException(ex) }
                }
            }
            val current = _currentUser.value
            val updated = current?.copy(photoUrl = photoUriString) ?: PriyaUser(
                id = fbUser?.uid ?: "user_${UUID.randomUUID().toString().take(8)}",
                name = fbUser?.displayName ?: "Boss",
                email = fbUser?.email ?: "",
                provider = "Google",
                photoUrl = photoUriString,
                isAuthenticated = true
            )
            persistUserLocally(updated)
            _currentUser.value = updated
            firestoreSync.syncUserProfile(updated, photoBase64 = photoBase64)
            Log.d(tag, "Profile photo updated locally & synced to Firestore")
            Result.success(updated)
        } catch (e: Exception) {
            Log.e(tag, "Failed to update profile photo: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun signOut() {
        try {
            firebaseAuth.signOut()
        } catch (e: Exception) {
            Log.e(tag, "Firebase sign out error: ${e.message}")
        }
        clearLocalUser()
        _currentUser.value = null
    }

    fun removeDevice(deviceId: String) {
        _registeredDevices.value = _registeredDevices.value.filter { it.deviceId != deviceId }
    }

    fun getCurrentDeviceId(): String {
        return secureStorage.getString(KEY_DEVICE_ID)
    }
}
