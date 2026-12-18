package com.example.actions

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sin

class MusicManager(private val context: Context) {

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentTrack = MutableStateFlow<String?>(null)
    val currentTrack: StateFlow<String?> = _currentTrack.asStateFlow()

    private var synthJob: Job? = null
    private var audioTrack: AudioTrack? = null

    /**
     * Play music based on search query (YouTube, YouTube Music, Spotify, Web).
     */
    fun playMusicQuery(query: String): Pair<Boolean, String> {
        val clean = query.trim()
        if (clean.isEmpty() || clean.equals("music", ignoreCase = true) || clean.equals("गीत", ignoreCase = true)) {
            playAmbientMelody("Priya Calming Lofi Melodies")
            return Pair(true, "Playing Priya Calming Ambient Synth... 🎵")
        }

        val encoded = Uri.encode(clean)

        // 1. Spotify handling if requested
        if (clean.lowercase().contains("spotify")) {
            val spotifyQuery = clean.replace(Regex("(?i)spotify(\\s*ma)?"), "").trim()
            try {
                val spotifyIntent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(spotifyQuery))).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(spotifyIntent)
                return Pair(true, "Opening Spotify for '$spotifyQuery', Boss! 🎵")
            } catch (_: Exception) {
                // Fallback to YouTube
            }
        }

        // 2. Direct YouTube App via official vnd.youtube uri
        try {
            val ytAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube://results?search_query=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(ytAppIntent)
            return Pair(true, "Playing '$clean' on YouTube, Boss! Enjoy garnus hai! 🎵💕")
        } catch (_: Exception) {}

        // 3. YouTube via web URL with YouTube package hint
        try {
            val ytPkgIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                setPackage("com.google.android.youtube")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(ytPkgIntent)
            return Pair(true, "Playing '$clean' on YouTube, Boss! Enjoy garnus hai! 🎵💕")
        } catch (_: Exception) {}

        // 4. Fallback to standard web browser
        return try {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(webIntent)
            Pair(true, "Searching YouTube for '$clean', Boss! 🎵")
        } catch (e: Exception) {
            playAmbientMelody(clean)
            Pair(true, "Playing in-app ambient audio for '$clean' 🎵")
        }
    }

    /**
     * Plays a pleasant in-app ambient harmonic synthesizer loop.
     */
    fun playAmbientMelody(title: String = "Ambient Harmony") {
        stopMusic()
        _currentTrack.value = title
        _isPlaying.value = true

        synthJob = CoroutineScope(Dispatchers.Default).launch {
            val sampleRate = 44100
            val minBufferSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            try {
                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack?.play()

                // Melodic frequencies (Pentatonic chill scale: C4, D4, E4, G4, A4, C5)
                val scale = doubleArrayOf(261.63, 293.66, 329.63, 392.00, 440.00, 523.25)
                var noteIndex = 0

                val buffer = ShortArray(minBufferSize / 2)
                var sampleIndex = 0L

                while (isActive && _isPlaying.value) {
                    val currentFreq = scale[noteIndex % scale.size]
                    val subFreq = currentFreq / 2.0 // Warm bass fundamental

                    for (i in buffer.indices) {
                        val t = sampleIndex.toDouble() / sampleRate
                        // Soft envelope with gentle sine wave + warm sub harmonic
                        val sample = (sin(2.0 * Math.PI * currentFreq * t) * 0.35 +
                                sin(2.0 * Math.PI * subFreq * t) * 0.25) * Short.MAX_VALUE * 0.4
                        buffer[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        sampleIndex++
                    }

                    audioTrack?.write(buffer, 0, buffer.size)

                    // Change note every ~1.2 seconds
                    if (sampleIndex % (sampleRate * 1.2).toLong() < buffer.size) {
                        noteIndex = (noteIndex + 1) % scale.size
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                audioTrack?.stop()
                audioTrack?.release()
                audioTrack = null
                _isPlaying.value = false
                _currentTrack.value = null
            }
        }
    }

    fun stopMusic() {
        _isPlaying.value = false
        synthJob?.cancel()
        synthJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {}
        audioTrack = null
        _currentTrack.value = null
    }
}
