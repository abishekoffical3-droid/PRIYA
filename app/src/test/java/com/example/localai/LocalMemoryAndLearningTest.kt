package com.example.localai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LearningDatasetEntity
import com.example.data.local.PriyaDatabase
import com.example.data.security.SecureStorageManager
import com.example.learning.ConversationLearningPipeline
import com.example.memory.LocalMemoryManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalMemoryAndLearningTest {

    private lateinit var context: Context
    private lateinit var db: PriyaDatabase
    private lateinit var secureStorage: SecureStorageManager
    private lateinit var memoryManager: LocalMemoryManager
    private lateinit var learningPipeline: ConversationLearningPipeline

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, PriyaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        secureStorage = SecureStorageManager(context)
        memoryManager = LocalMemoryManager(context, db.priyaDao())
        learningPipeline = ConversationLearningPipeline(context, db.priyaDao(), secureStorage)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `test memory manager redacts PII and API keys`() {
        val rawInput = "My key is AIzaSyD-fakeKey1234567890abcdefgh and password: mySecretPassword123"
        val redacted = memoryManager.redactPii(rawInput)

        assertFalse(redacted.contains("AIzaSyD-fakeKey1234567890abcdefgh"))
        assertFalse(redacted.contains("mySecretPassword123"))
        assertTrue(redacted.contains("[REDACTED"))
    }

    @Test
    fun `test memory manager saves and supersedes conflicting older memory`() = runBlocking {
        // Save initial preference
        val id1 = memoryManager.saveMemory(
            category = "Preferences",
            title = "Preferred Coffee",
            content = "User likes Black Coffee with no sugar"
        )
        assertTrue(id1 > 0)

        val activeBefore = db.priyaDao().getActiveApprovedMemories()
        assertEquals(1, activeBefore.size)
        assertEquals("User likes Black Coffee with no sugar", activeBefore[0].content)

        // Save conflicting updated preference
        val id2 = memoryManager.saveMemory(
            category = "Preferences",
            title = "Preferred Coffee",
            content = "User now drinks Green Tea with honey"
        )
        assertTrue(id2 > 0)

        // Previous memory should be superseded (soft-deleted), new memory active
        val activeAfter = db.priyaDao().getActiveApprovedMemories()
        assertEquals(1, activeAfter.size)
        assertEquals(id2, activeAfter[0].id)
        assertEquals("User now drinks Green Tea with honey", activeAfter[0].content)
    }

    @Test
    fun `test memory relevance retrieval matches keyword and returns top score`() = runBlocking {
        memoryManager.saveMemory(
            category = "Projects",
            title = "Android AI Agent",
            content = "Working on PRIYA AI 3.0 with Jetpack Compose"
        )
        memoryManager.saveMemory(
            category = "Favorites",
            title = "Favorite Food",
            content = "Momo and Chowmein in Pokhara"
        )

        val matches = memoryManager.retrieveRelevantMemories("How is the Android AI agent project doing?")
        assertTrue(matches.isNotEmpty())
        assertEquals("Android AI Agent", matches[0].title)
    }

    @Test
    fun `test conversation learning collection respects consent toggle`() = runBlocking {
        // Initially OFF by default
        secureStorage.saveBoolean(ConversationLearningPipeline.KEY_LEARNING_COLLECTION_ENABLED, false)
        val idWhenOff = learningPipeline.captureTurn(
            userPrompt = "Hello Priya",
            assistantResponse = "Namaste Boss! How can I help you?"
        )
        assertEquals(-1L, idWhenOff)

        val countOff = db.priyaDao().countAllDatasetFlow().first()
        assertEquals(0, countOff)

        // Enable consent
        secureStorage.saveBoolean(ConversationLearningPipeline.KEY_LEARNING_COLLECTION_ENABLED, true)
        val idWhenOn = learningPipeline.captureTurn(
            userPrompt = "Hello Priya",
            assistantResponse = "Namaste Boss! How can I help you?"
        )
        assertTrue(idWhenOn > 0)

        val countOn = db.priyaDao().countAllDatasetFlow().first()
        assertEquals(1, countOn)
    }

    @Test
    fun `test learning pipeline deduplicates identical turns via fingerprint`() = runBlocking {
        secureStorage.saveBoolean(ConversationLearningPipeline.KEY_LEARNING_COLLECTION_ENABLED, true)

        val id1 = learningPipeline.captureTurn(
            userPrompt = "What is the capital of Nepal?",
            assistantResponse = "Kathmandu is the capital of Nepal."
        )
        assertTrue(id1 > 0)

        // Attempting to capture identical turn should be skipped
        val id2 = learningPipeline.captureTurn(
            userPrompt = "What is the capital of Nepal?",
            assistantResponse = "Kathmandu is the capital of Nepal."
        )
        assertEquals(-1L, id2)

        val total = db.priyaDao().countAllDatasetFlow().first()
        assertEquals(1, total)
    }

    @Test
    fun `test quality scorer penalizes error loops and rewards human corrections`() {
        val errorQuality = learningPipeline.evaluateQuality(
            prompt = "What is the status?",
            response = "Error 500: Internal Server Error rate limit exceeded",
            feedback = "none"
        )
        assertTrue(errorQuality <= 0.2f)

        val correctedQuality = learningPipeline.evaluateQuality(
            prompt = "Please explain Kotlin coroutines simply",
            response = "Coroutines are lightweight threads in Kotlin used for asynchronous, non-blocking operations.",
            feedback = "corrected"
        )
        assertTrue(correctedQuality >= 0.8f)
    }

    @Test
    fun `test dataset export formats output valid JSONL and Alpaca splits`() = runBlocking {
        secureStorage.saveBoolean(ConversationLearningPipeline.KEY_LEARNING_COLLECTION_ENABLED, true)

        for (i in 1..10) {
            learningPipeline.captureTurn(
                userPrompt = "Prompt number $i for testing",
                assistantResponse = "Helpful and detailed response number $i explaining the concepts thoroughly.",
                userFeedback = "positive"
            )
        }

        // Export JSONL
        val (train, eval) = learningPipeline.exportJsonl(approvedOnly = false, trainRatio = 0.8f)
        assertTrue(train.isNotBlank())
        assertTrue(eval.isNotBlank())
        assertTrue(train.lines().size >= 8)

        // Export Alpaca
        val alpaca = learningPipeline.exportAlpacaFormat(approvedOnly = false)
        assertTrue(alpaca.contains("instruction"))
        assertTrue(alpaca.contains("output"))
    }
}
