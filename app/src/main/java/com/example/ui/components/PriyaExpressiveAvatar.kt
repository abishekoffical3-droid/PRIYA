package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.agent.PriyaEmotionState
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.NeonCyan
import kotlin.math.abs
import kotlin.math.sin

/**
 * Real-time Lip-Sync & Emotional Anime Avatar for PRIYA.
 * Syncs mouth aperture & vocal ring with [isSpeaking] + [audioLevel] (RMS),
 * while adapting eyes, eyebrows, blush, and mouth expressions to [emotionState] and [isPouting].
 */
@Composable
fun PriyaExpressiveAvatar(
    emotionState: PriyaEmotionState,
    isSpeaking: Boolean,
    isListening: Boolean,
    audioLevel: Float,
    isPouting: Boolean = false,
    avatarSize: Dp = 240.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "PriyaExpressiveAvatar")

    val breathFloat by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathFloat"
    )

    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blinkPhase"
    )

    val lipOscillation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "lipOscillation"
    )

    val targetMouthOpen = when {
        isSpeaking -> {
            val baseWave = 0.25f + 0.55f * abs(sin(lipOscillation.toDouble())).toFloat()
            val boost = (audioLevel.coerceIn(0f, 1f) * 0.7f)
            (baseWave * 0.55f + boost).coerceIn(0.18f, 1f)
        }
        else -> 0.04f
    }

    val animatedMouthOpen by animateFloatAsState(
        targetValue = targetMouthOpen,
        animationSpec = spring(stiffness = 700f, dampingRatio = 0.65f),
        label = "mouthOpen"
    )

    val glowAlpha by animateFloatAsState(
        targetValue = when {
            isSpeaking -> 0.78f
            isListening -> 0.65f
            else -> 0.35f
        },
        animationSpec = tween(350),
        label = "glowAlpha"
    )

    val accentColor = Color(emotionState.colorHex)
    val eyeOpenFactor = if (blinkPhase > 0.93f || blinkPhase < 0.02f) 0.12f else 1f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.testTag("priya_expressive_avatar")
    ) {
        Box(
            modifier = Modifier
                .size(avatarSize)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f + breathFloat

                // 1. Outer ambient aura & audio-reactive ring
                val haloRadius = (minOf(w, h) * 0.47f) + (audioLevel.coerceIn(0f, 1f) * 14f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = glowAlpha * 0.42f),
                            CrimsonBright.copy(alpha = glowAlpha * 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = haloRadius * 1.15f
                    )
                )

                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(accentColor, NeonCyan, CrimsonBright, accentColor)
                    ),
                    radius = minOf(w, h) * 0.44f,
                    center = Offset(cx, cy),
                    style = Stroke(width = if (isSpeaking) 4.5f else 2.5f)
                )

                // 2. Back hair silhouette framing face
                val hairPath = Path().apply {
                    moveTo(cx - w * 0.30f, cy - h * 0.06f)
                    quadraticTo(cx - w * 0.33f, cy - h * 0.36f, cx, cy - h * 0.37f)
                    quadraticTo(cx + w * 0.33f, cy - h * 0.36f, cx + w * 0.30f, cy - h * 0.06f)
                    quadraticTo(cx + w * 0.34f, cy + h * 0.24f, cx + w * 0.24f, cy + h * 0.34f)
                    lineTo(cx - w * 0.24f, cy + h * 0.34f)
                    quadraticTo(cx - w * 0.34f, cy + h * 0.24f, cx - w * 0.30f, cy - h * 0.06f)
                    close()
                }
                drawPath(
                    path = hairPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1F1035), Color(0xFF120822))
                    )
                )

                // 3. Soft face contour
                val faceW = w * 0.46f
                val faceH = h * 0.50f
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFE5DC), Color(0xFFFCD2C7))
                    ),
                    topLeft = Offset(cx - faceW / 2f, cy - faceH * 0.46f),
                    size = Size(faceW, faceH)
                )

                // 4. Rosy cheek blush (stronger when shy, loving, or excited)
                val blushAlpha = when (emotionState) {
                    PriyaEmotionState.MELTING_SHY, PriyaEmotionState.DEEP_LOVE, PriyaEmotionState.TENDER_DEVOTION -> 0.48f
                    PriyaEmotionState.POUTING_RISAYEKI -> 0.38f
                    else -> 0.28f
                }
                val cheekY = cy + h * 0.065f
                drawOval(
                    color = Color(0xFFFF6B9E).copy(alpha = blushAlpha),
                    topLeft = Offset(cx - w * 0.165f, cheekY),
                    size = Size(w * 0.085f, h * 0.042f)
                )
                drawOval(
                    color = Color(0xFFFF6B9E).copy(alpha = blushAlpha),
                    topLeft = Offset(cx + w * 0.080f, cheekY),
                    size = Size(w * 0.085f, h * 0.042f)
                )

                // 5. Hair bangs over forehead
                val bangsPath = Path().apply {
                    moveTo(cx - w * 0.24f, cy - h * 0.13f)
                    quadraticTo(cx - w * 0.22f, cy - h * 0.32f, cx, cy - h * 0.32f)
                    quadraticTo(cx + w * 0.22f, cy - h * 0.32f, cx + w * 0.24f, cy - h * 0.13f)
                    quadraticTo(cx + w * 0.14f, cy - h * 0.19f, cx + w * 0.06f, cy - h * 0.12f)
                    quadraticTo(cx, cy - h * 0.18f, cx - w * 0.07f, cy - h * 0.11f)
                    quadraticTo(cx - w * 0.15f, cy - h * 0.18f, cx - w * 0.24f, cy - h * 0.13f)
                    close()
                }
                drawPath(
                    path = bangsPath,
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF2B1347), Color(0xFF190A2E))
                    )
                )

                // Hair accessory glowing pin
                drawCircle(
                    color = accentColor,
                    radius = w * 0.022f,
                    center = Offset(cx + w * 0.165f, cy - h * 0.17f)
                )

                // 6. Eyebrows based on emotion / pouting
                val browY = cy - h * 0.075f
                val browTilt = when {
                    isPouting || emotionState == PriyaEmotionState.POUTING_RISAYEKI -> 7f
                    emotionState == PriyaEmotionState.CARING_WORRIED -> -6f
                    emotionState == PriyaEmotionState.CUTE_NAKHARA -> 3f
                    else -> -2f
                }
                drawLine(
                    color = Color(0xFF2D1640),
                    start = Offset(cx - w * 0.145f, browY - browTilt * 0.4f),
                    end = Offset(cx - w * 0.065f, browY + browTilt),
                    strokeWidth = 4.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFF2D1640),
                    start = Offset(cx + w * 0.065f, browY + browTilt),
                    end = Offset(cx + w * 0.145f, browY - browTilt * 0.4f),
                    strokeWidth = 4.2f,
                    cap = StrokeCap.Round
                )

                // 7. Expressive Anime Eyes (happy crescent when laughing/excited vs open blinking eyes)
                val eyeY = cy - h * 0.015f
                val leftEyeX = cx - w * 0.105f
                val rightEyeX = cx + w * 0.105f
                val useHappyCrescent = emotionState == PriyaEmotionState.EXCITED_BOUNCING && !isPouting

                if (useHappyCrescent || eyeOpenFactor < 0.2f) {
                    val leftArc = Path().apply {
                        moveTo(leftEyeX - w * 0.042f, eyeY)
                        quadraticTo(leftEyeX, eyeY - h * 0.032f, leftEyeX + w * 0.042f, eyeY)
                    }
                    val rightArc = Path().apply {
                        moveTo(rightEyeX - w * 0.042f, eyeY)
                        quadraticTo(rightEyeX, eyeY - h * 0.032f, rightEyeX + w * 0.042f, eyeY)
                    }
                    drawPath(leftArc, Color(0xFF241038), style = Stroke(width = 5.5f, cap = StrokeCap.Round))
                    drawPath(rightArc, Color(0xFF241038), style = Stroke(width = 5.5f, cap = StrokeCap.Round))
                } else {
                    val eyeR = w * 0.042f
                    listOf(leftEyeX, rightEyeX).forEach { ex ->
                        drawOval(
                            color = Color.White,
                            topLeft = Offset(ex - eyeR, eyeY - eyeR * 0.9f),
                            size = Size(eyeR * 2f, eyeR * 1.8f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF3E1859), Color(0xFF170826))
                            ),
                            radius = eyeR * 0.72f,
                            center = Offset(ex, eyeY)
                        )
                        // Luminous eye sparkle
                        drawCircle(
                            color = Color.White,
                            radius = eyeR * 0.24f,
                            center = Offset(ex - eyeR * 0.24f, eyeY - eyeR * 0.22f)
                        )
                        drawCircle(
                            color = NeonCyan.copy(alpha = 0.8f),
                            radius = eyeR * 0.12f,
                            center = Offset(ex + eyeR * 0.22f, eyeY + eyeR * 0.20f)
                        )
                        // Upper lash
                        drawLine(
                            color = Color(0xFF200C34),
                            start = Offset(ex - eyeR * 1.05f, eyeY - eyeR * 0.55f),
                            end = Offset(ex + eyeR * 1.05f, eyeY - eyeR * 0.55f),
                            strokeWidth = 4.6f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Subtle cute nose dot
                drawCircle(
                    color = Color(0xFFD99A90),
                    radius = 2.6f,
                    center = Offset(cx, cy + h * 0.048f)
                )

                // 8. Live Lip-Sync Mouth (reacts to isSpeaking + audioLevel + emotionState)
                val mouthY = cy + h * 0.118f
                val mouthW = w * 0.095f
                if (isSpeaking || animatedMouthOpen > 0.09f) {
                    val openHeight = (h * 0.068f * animatedMouthOpen).coerceIn(5f, h * 0.075f)
                    drawRoundRect(
                        color = Color(0xFF8C1D3A),
                        topLeft = Offset(cx - mouthW * 0.42f, mouthY - openHeight * 0.35f),
                        size = Size(mouthW * 0.84f, openHeight),
                        cornerRadius = CornerRadius(openHeight * 0.55f, openHeight * 0.55f)
                    )
                    // Subtle tongue warmth inside open mouth
                    if (openHeight > 12f) {
                        drawOval(
                            color = Color(0xFFFF6B8A),
                            topLeft = Offset(cx - mouthW * 0.24f, mouthY + openHeight * 0.05f),
                            size = Size(mouthW * 0.48f, openHeight * 0.45f)
                        )
                    }
                } else {
                    val mouthPath = Path().apply {
                        when {
                            isPouting || emotionState == PriyaEmotionState.POUTING_RISAYEKI -> {
                                // Cute sulking pout curve
                                moveTo(cx - mouthW * 0.38f, mouthY + 4f)
                                quadraticTo(cx, mouthY - 8f, cx + mouthW * 0.38f, mouthY + 4f)
                            }
                            emotionState == PriyaEmotionState.CUTE_NAKHARA || emotionState == PriyaEmotionState.DRAMA_QUEEN -> {
                                // Playful teasing cat/smirk smile
                                moveTo(cx - mouthW * 0.44f, mouthY + 1f)
                                quadraticTo(cx - mouthW * 0.10f, mouthY + 11f, cx + mouthW * 0.46f, mouthY - 5f)
                            }
                            emotionState == PriyaEmotionState.CARING_WORRIED -> {
                                // Soft calm gentle curve
                                moveTo(cx - mouthW * 0.38f, mouthY)
                                quadraticTo(cx, mouthY + 4f, cx + mouthW * 0.38f, mouthY)
                            }
                            else -> {
                                // Warm affectionate smile
                                moveTo(cx - mouthW * 0.46f, mouthY - 2f)
                                quadraticTo(cx, mouthY + 14f, cx + mouthW * 0.46f, mouthY - 2f)
                            }
                        }
                    }
                    drawPath(
                        path = mouthPath,
                        color = Color(0xFFB3294E),
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live Expression & Lip-Sync Status Pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(accentColor.copy(alpha = 0.16f))
                .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (isPouting) "😤" else emotionState.emoji,
                fontSize = 12.sp
            )
            Text(
                text = when {
                    isSpeaking -> "SPEAKING • LIP-SYNC"
                    isPouting -> "CARING HEART • SENSITIVE"
                    isListening -> "LISTENING • ${emotionState.labelEn.uppercase()}"
                    else -> emotionState.labelEn.uppercase()
                },
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
