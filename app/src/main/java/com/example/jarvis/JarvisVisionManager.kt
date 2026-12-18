package com.example.jarvis

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.ai.AIProviderManager
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Real-Time Multimodal AI Vision Engine for Priya powered by Firebase AI Logic.
 * Analyzes live camera images, objects, text, documents, currency, and math questions.
 */
class JarvisVisionManager(
    private val context: Context,
    private val aiProviderManager: AIProviderManager
) {
    companion object {
        private const val TAG = "JarvisVisionManager"
    }

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing

    private val _lastVisionResult = MutableStateFlow<String?>(null)
    val lastVisionResult: StateFlow<String?> = _lastVisionResult

    private val primaryVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AIProviderManager.PRIMARY_GEMINI_MODEL,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackVisionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AIProviderManager.FALLBACK_GEMINI_MODEL,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    suspend fun analyzeImageWithPrompt(
        bitmap: Bitmap,
        userPrompt: String = "What is shown in this image? Provide a clear, friendly breakdown."
    ): String = withContext(Dispatchers.IO) {
        _isAnalyzing.value = true
        try {
            val scaledBitmap = scaleBitmapForUpload(bitmap)
            val (bossSalutation, _) = aiProviderManager.getBossSalutations()
            val creatorNote = if (com.example.config.DeveloperIdentityConfig.isDeveloperInquiry(userPrompt)) {
                " " + com.example.config.DeveloperIdentityConfig.buildSystemPromptBlock(
                    context = context,
                    callingSalutation = bossSalutation,
                    currentUserPrompt = userPrompt
                )
            } else ""
            val promptContent = content {
                image(scaledBitmap)
                text(
                    "You are PRIYA AI (created by KARAN, CEO & Founder of AB DEV STUDIO) looking through your camera eyes for $bossSalutation.$creatorNote " +
                        "User asks: '$userPrompt'. Answer warmly, accurately, and concisely (2-4 sentences) " +
                        "in natural Romanized Nepali, Nepali, Hindi, or English matching the user prompt."
                )
            }

            val text = aiProviderManager.runWithFirebaseFallback(primaryVisionModel, fallbackVisionModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    chunk.text?.let { buffer.append(it) }
                }
                buffer.toString().trim()
            }

            val finalResult = text.ifBlank {
                "Image analyzed, Boss, tara clear text response aayena. Feriprayas garnuhos."
            }
            _lastVisionResult.value = finalResult
            finalResult
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision analysis timed out after fallback", e)
            val err = "Vision analysis timed out. Please check your internet and try again."
            _lastVisionResult.value = err
            err
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision analysis failed", e)
            val err = "Vision analysis error: ${e.localizedMessage ?: "Network or App Check error"}"
            _lastVisionResult.value = err
            err
        } finally {
            _isAnalyzing.value = false
        }
    }

    suspend fun readNepaliCurrencyNote(bitmap: Bitmap): String {
        return analyzeImageWithPrompt(
            bitmap = bitmap,
            userPrompt = "Identify the currency banknote shown in this image. Clearly state the denomination and features."
        )
    }

    suspend fun solveHomeworkAndMath(bitmap: Bitmap): String {
        return analyzeImageWithPrompt(
            bitmap = bitmap,
            userPrompt = "Solve the math equation or homework question shown in this image step-by-step and provide the final answer clearly."
        )
    }

    suspend fun findProductAndPrice(bitmap: Bitmap): String {
        return analyzeImageWithPrompt(
            bitmap = bitmap,
            userPrompt = "Identify this product/gadget model and brand, and provide estimated market price details."
        )
    }

    suspend fun translateDocumentToNepali(bitmap: Bitmap): String {
        return analyzeImageWithPrompt(
            bitmap = bitmap,
            userPrompt = "Translate any text visible on this document or sign into natural Nepali clearly and concisely."
        )
    }

    private fun scaleBitmapForUpload(bitmap: Bitmap): Bitmap {
        return if (bitmap.width > 1280 || bitmap.height > 1280) {
            val ratio = bitmap.width.toFloat() / bitmap.height.toFloat()
            val newWidth = if (ratio > 1) 1280 else (1280 * ratio).toInt().coerceAtLeast(1)
            val newHeight = if (ratio > 1) (1280 / ratio).toInt().coerceAtLeast(1) else 1280
            Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
        } else {
            bitmap
        }
    }
}
