package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.random.Random

/**
 * Animated Live Wallpaper Background Layer for Priya AI Home Screen.
 * Renders the user-provided anime Priya wallpaper with continuous gentle
 * breathing motion, floating mist/cherry particles, and an elegant dark gradient scrim.
 */
@Composable
fun PriyaLiveWallpaperLayer(
    modifier: Modifier = Modifier,
    dimAmount: Float = 0.65f, // Controls visibility vs text contrast
    isLiveMotionEnabled: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "wallpaper_motion")

    // Gentle breathing scale animation
    val scale by infiniteTransition.animateFloat(
        initialValue = 1.02f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wallpaper_scale"
    )

    // Subtle horizontal pan / sway
    val offsetX by infiniteTransition.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wallpaper_sway"
    )

    // Continuous floating particle animation phase
    val particlePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_phase"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. The Core Live Wallpaper Artwork (Anime Gamer Girl from user video)
        Image(
            painter = painterResource(id = R.drawable.img_anime_gamer_girl_wallpaper),
            contentDescription = "Priya Anime Gamer Live Wallpaper",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .offset(x = if (isLiveMotionEnabled) offsetX.toInt().dp else 0.dp)
                .scale(if (isLiveMotionEnabled) scale else 1.02f)
        )

        // 2. Animated Floating Ambient Mist / Cherry Blossom Sparks
        if (isLiveMotionEnabled) {
            Canvas(modifier = Modifier.fillMaxSize().alpha(0.4f)) {
                val width = size.width
                val height = size.height

                // Deterministic pseudo-random particles based on phase
                val particleCount = 20
                for (i in 0 until particleCount) {
                    val rand = Random(i * 101)
                    val baseX = rand.nextFloat() * width
                    val speed = 0.5f + rand.nextFloat() * 1.2f
                    val sizeRadius = 1.5f + rand.nextFloat() * 3.5f

                    // Move diagonally down like mist/petals
                    val currentY = ((rand.nextFloat() + particlePhase * speed) % 1.0f) * height
                    val currentX = (baseX + (particlePhase * 60f * (if (i % 2 == 0) 1 else -1))) % width

                    drawCircle(
                        color = if (i % 3 == 0) Color(0xFFFF4D6D) else Color(0xFF00E5FF),
                        radius = sizeRadius,
                        center = Offset(currentX, currentY),
                        alpha = 0.45f
                    )
                }
            }
        }

        // 3. Cyberpunk Dark Scrim & Edge Vignette for Crystal Clear Text Readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = dimAmount * 0.85f),
                            Color.Black.copy(alpha = dimAmount * 0.6f),
                            Color.Black.copy(alpha = dimAmount * 0.95f)
                        )
                    )
                )
        )
    }
}
