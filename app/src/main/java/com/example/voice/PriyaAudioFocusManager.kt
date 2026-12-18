package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Manages audio focus for PRIYA AI speech playback.
 * Ensures Priya ducks or pauses background media when speaking,
 * and cleanly releases audio focus to allow microphone resumption.
 */
class PriyaAudioFocusManager(
    private val context: Context,
    private val onAudioFocusLost: (() -> Unit)? = null
) {
    private val tag = "PriyaAudioFocus"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(tag, "Audio focus lost ($focusChange)")
                hasFocus = false
                onAudioFocusLost?.invoke()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                Log.d(tag, "Audio focus gained")
                hasFocus = true
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                Log.d(tag, "Audio focus transient can duck")
            }
        }
    }

    /**
     * Requests audio focus before starting speech output.
     * @return true if focus was granted, false otherwise
     */
    fun requestFocus(): Boolean {
        val am = audioManager ?: return false
        if (hasFocus) return true

        return try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(audioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                focusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }

            hasFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            Log.d(tag, "requestAudioFocus result: $result, hasFocus=$hasFocus")
            hasFocus
        } catch (e: Exception) {
            Log.w(tag, "Error requesting audio focus", e)
            false
        }
    }

    /**
     * Abandons audio focus after speech completes or is cancelled.
     */
    fun abandonFocus() {
        val am = audioManager ?: return
        if (!hasFocus) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(focusChangeListener)
            }
            hasFocus = false
            Log.d(tag, "abandonAudioFocus completed")
        } catch (e: Exception) {
            Log.w(tag, "Error abandoning audio focus", e)
        }
    }
}
