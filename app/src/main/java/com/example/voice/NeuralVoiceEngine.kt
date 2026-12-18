package com.example.voice

import kotlinx.coroutines.flow.StateFlow

/**
 * Modular interface for neural text-to-speech engines in PRIYA AI.
 * Enables streaming audio synthesis, lifecycle-safe playback, and graceful fallback.
 */
interface NeuralVoiceEngine {
    val engineName: String
    val isAvailable: Boolean
    val isSynthesizing: StateFlow<Boolean>
    val isPlaying: StateFlow<Boolean>

    /**
     * Synthesizes text into high-fidelity neural speech and streams/plays it.
     *
     * @param text Clean, human-facing text to speak
     * @param profile The neural voice profile containing voiceId and parameters
     * @param speed Playback speed multiplier (default 1.0f)
     * @param onStart Invoked when audio playback actually starts
     * @param onDone Invoked when audio playback finishes completely
     * @param onError Invoked with error message if synthesis or playback fails
     */
    fun speak(
        text: String,
        profile: NeuralVoiceProfile,
        speed: Float = 1.0f,
        onStart: (() -> Unit)? = null,
        onDone: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    )

    /**
     * Immediately halts any ongoing synthesis, streaming, and playback.
     */
    fun stop()

    /**
     * Releases system resources, audio tracks, and network connections.
     */
    fun release()
}
