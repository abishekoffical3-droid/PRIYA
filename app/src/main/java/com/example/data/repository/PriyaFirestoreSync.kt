package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationEntity
import com.example.data.security.PriyaUser
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class CloudUserProfile(
    val callingName: String = "",
    val title: String = "",
    val photoUrl: String = "",
    val photoBase64: String = ""
)

/**
 * Handles Firebase Firestore cloud database persistence and synchronization
 * for user profiles, preferences, conversation sessions, and chat message history.
 */
class PriyaFirestoreSync(private val context: Context? = null) {

    private val tag = "PriyaFirestoreSync"

    private val firestore: FirebaseFirestore by lazy {
        val app = com.google.firebase.FirebaseApp.getInstance()
        val dbId = context?.getString(R.string.firestore_database_id)?.takeIf { it.isNotBlank() }
            ?: "ai-studio-android-priyaai-099654a4-81ae-4308-96c4-68b2b260edcd"
        FirebaseFirestore.getInstance(app, dbId)
    }

    private fun getCurrentUserId(): String? {
        return try {
            FirebaseAuth.getInstance().currentUser?.uid
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Syncs user profile document to Firestore under collection `users/{userId}`.
     */
    suspend fun syncUserProfile(user: PriyaUser, photoBase64: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (user.id.isBlank()) return@withContext Result.success(Unit)

            val remotePhotoUrl = if (user.photoUrl.startsWith("http://") || user.photoUrl.startsWith("https://")) {
                user.photoUrl
            } else {
                ""
            }

            val userDoc = mutableMapOf<String, Any>(
                "uid" to user.id,
                "displayName" to user.name,
                "email" to user.email,
                "callingName" to user.callingName,
                "title" to user.title,
                "callingSalutation" to "${user.callingName} ${user.title}",
                "provider" to user.provider,
                "lastActive" to System.currentTimeMillis(),
                "updatedAt" to com.google.firebase.Timestamp.now()
            )
            if (remotePhotoUrl.isNotEmpty()) {
                userDoc["photoUrl"] = remotePhotoUrl
            }
            if (!photoBase64.isNullOrBlank()) {
                userDoc["photoBase64"] = photoBase64
            }

            firestore.collection("users")
                .document(user.id)
                .set(userDoc, SetOptions.merge())
                .await()

            Log.d(tag, "Successfully synced user profile to Firestore for: ${user.callingName} (${user.email})")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Firestore profile sync failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Restores custom user profile fields (callingName, title, photoBase64) from Firestore.
     */
    suspend fun fetchUserProfile(uid: String): Result<CloudUserProfile?> = withContext(Dispatchers.IO) {
        try {
            if (uid.isBlank()) return@withContext Result.success(null)
            val snapshot = firestore.collection("users")
                .document(uid)
                .get()
                .await()

            if (!snapshot.exists()) return@withContext Result.success(null)

            Result.success(
                CloudUserProfile(
                    callingName = snapshot.getString("callingName").orEmpty(),
                    title = snapshot.getString("title").orEmpty(),
                    photoUrl = snapshot.getString("photoUrl").orEmpty(),
                    photoBase64 = snapshot.getString("photoBase64").orEmpty()
                )
            )
        } catch (e: Exception) {
            Log.w(tag, "Firestore profile fetch failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Syncs conversation session entity to Firestore under `users/{userId}/conversations/{convId}`.
     */
    suspend fun syncConversation(conversation: ConversationEntity, explicitUserId: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = explicitUserId ?: getCurrentUserId() ?: return@withContext Result.success(Unit)
        try {
            val data = mapOf(
                "id" to conversation.id,
                "title" to conversation.title,
                "description" to conversation.description,
                "createdAt" to conversation.createdAt,
                "updatedAt" to conversation.updatedAt,
                "isPinned" to conversation.isPinned,
                "isArchived" to conversation.isArchived,
                "category" to conversation.category,
                "messageCount" to conversation.messageCount,
                "lastMessageTimestamp" to conversation.lastMessageTimestamp,
                "syncedAt" to com.google.firebase.Timestamp.now()
            )

            firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .document(conversation.id)
                .set(data, SetOptions.merge())
                .await()

            Log.d(tag, "Synced conversation ${conversation.id} to Firestore for user $uid")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Firestore conversation sync note: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Syncs a chat message entity to Firestore under `users/{userId}/conversations/{convId}/messages/{msgId}`.
     */
    suspend fun syncChatMessage(message: ChatMessageEntity, explicitUserId: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = explicitUserId ?: getCurrentUserId() ?: return@withContext Result.success(Unit)
        try {
            val data = mapOf(
                "id" to message.id,
                "conversationId" to message.conversationId,
                "role" to message.role,
                "content" to message.content,
                "contentType" to message.contentType,
                "provider" to message.provider,
                "model" to message.model,
                "timestamp" to message.timestamp,
                "status" to message.status,
                "latencyMs" to message.latencyMs,
                "isVoice" to message.isVoice,
                "syncedAt" to com.google.firebase.Timestamp.now()
            )

            firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .document(message.conversationId)
                .collection("messages")
                .document(message.id)
                .set(data, SetOptions.merge())
                .await()

            // Update parent conversation's updatedAt and messageCount
            try {
                firestore.collection("users")
                    .document(uid)
                    .collection("conversations")
                    .document(message.conversationId)
                    .update(
                        mapOf(
                            "updatedAt" to message.timestamp,
                            "lastMessageTimestamp" to message.timestamp,
                            "messageCount" to com.google.firebase.firestore.FieldValue.increment(1)
                        )
                    ).await()
            } catch (_: Exception) {}

            Log.d(tag, "Synced chat message ${message.id} to Firestore for user $uid")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Firestore message sync note: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Deletes a conversation and all messages in its subcollection from Firestore.
     */
    suspend fun deleteCloudConversation(conversationId: String, explicitUserId: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = explicitUserId ?: getCurrentUserId() ?: return@withContext Result.success(Unit)
        try {
            val convRef = firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .document(conversationId)

            val messagesSnap = convRef.collection("messages").get().await()
            val chunks = messagesSnap.documents.chunked(450)
            for (chunk in chunks) {
                val batch = firestore.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            convRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Restores conversation sessions and message history from Firestore for the active user.
     */
    suspend fun restoreConversationsFromCloud(
        onConversationRestored: suspend (ConversationEntity) -> Unit,
        onMessageRestored: suspend (ChatMessageEntity) -> Unit,
        explicitUserId: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        val uid = explicitUserId ?: getCurrentUserId() ?: return@withContext Result.success(0)
        try {
            val convSnapshot = firestore.collection("users")
                .document(uid)
                .collection("conversations")
                .get()
                .await()

            var count = 0
            for (doc in convSnapshot.documents) {
                val id = doc.id
                val title = doc.getString("title") ?: "Conversation"
                val description = doc.getString("description") ?: ""
                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                val updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
                val isPinned = doc.getBoolean("isPinned") ?: false
                val isArchived = doc.getBoolean("isArchived") ?: false
                val category = doc.getString("category") ?: "general"
                val messageCount = doc.getLong("messageCount")?.toInt() ?: 0
                val lastMessageTimestamp = doc.getLong("lastMessageTimestamp") ?: 0L

                val conversation = ConversationEntity(
                    id = id,
                    title = title,
                    description = description,
                    createdAt = createdAt,
                    updatedAt = updatedAt,
                    isPinned = isPinned,
                    isArchived = isArchived,
                    isDeleted = false,
                    category = category,
                    messageCount = messageCount,
                    lastMessageTimestamp = lastMessageTimestamp
                )
                onConversationRestored(conversation)
                count++

                // Load messages for this conversation
                val msgSnapshot = firestore.collection("users")
                    .document(uid)
                    .collection("conversations")
                    .document(id)
                    .collection("messages")
                    .get()
                    .await()

                for (msgDoc in msgSnapshot.documents) {
                    val msgId = msgDoc.id
                    val role = msgDoc.getString("role") ?: "user"
                    val content = msgDoc.getString("content") ?: ""
                    val contentType = msgDoc.getString("contentType") ?: "text"
                    val provider = msgDoc.getString("provider") ?: "Gemini"
                    val model = msgDoc.getString("model") ?: "gemini-2.5-flash"
                    val timestamp = msgDoc.getLong("timestamp") ?: System.currentTimeMillis()
                    val status = msgDoc.getString("status") ?: "completed"
                    val latencyMs = msgDoc.getLong("latencyMs") ?: 0L
                    val isVoice = msgDoc.getBoolean("isVoice") ?: false

                    val message = ChatMessageEntity(
                        id = msgId,
                        conversationId = id,
                        role = role,
                        content = content,
                        contentType = contentType,
                        provider = provider,
                        model = model,
                        timestamp = timestamp,
                        status = status,
                        latencyMs = latencyMs,
                        isVoice = isVoice
                    )
                    onMessageRestored(message)
                }
            }

            Log.d(tag, "Restored $count conversations from Firestore for user $uid")
            Result.success(count)
        } catch (e: Exception) {
            Log.w(tag, "Firestore cloud restore note: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Syncs custom preference to Firestore under `users/{userId}/preferences/{key}`.
     */
    suspend fun saveCloudPreference(userId: String, key: String, value: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (userId.isBlank() || key.isBlank()) return@withContext Result.success(Unit)

            val prefDoc = mapOf(
                "key" to key,
                "value" to value,
                "updatedAt" to com.google.firebase.Timestamp.now()
            )

            firestore.collection("users")
                .document(userId)
                .collection("preferences")
                .document(key)
                .set(prefDoc, SetOptions.merge())
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(tag, "Firestore preference sync note: ${e.message}")
            Result.failure(e)
        }
    }
}
