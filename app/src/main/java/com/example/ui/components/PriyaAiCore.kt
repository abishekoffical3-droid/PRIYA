package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlin.math.cos
import kotlin.math.sin

enum class PriyaAiState(val label: String, val glowColor: Color) {
    IDLE("NEURAL CORE • IDLE", CrimsonPrimary),
    LISTENING("LISTENING • RECEPTIVE", CrimsonBright),
    UNDERSTANDING("UNDERSTANDING CONTEXT", NeonCyan),
    THINKING("NEURAL SYNAPSE ACTIVE", NeonAmber),
    PROCESSING("PROCESSING REQUEST", CrimsonGlow),
    SPEAKING("SPEAKING • TRANSMITTING", CrimsonBright),
    EXECUTING("EXECUTING DIRECTIVE", NeonGreen),
    ERROR("ANOMALY DETECTED", Color(0xFFFF3333)),
    OFFLINE("OFFLINE COMPANION MODE", Color(0xFFB01228))
}

@Composable
fun PriyaAiCore(
    modifier: Modifier = Modifier,
    state: PriyaAiState = PriyaAiState.IDLE,
    style: PriyaCoreStyle = PriyaCoreStyle.GREEN_QUANTUM_ORB,
    audioLevel: Float = 0f, // 0..1f
    coreSize: Dp = 240.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "CoreReactorRings")

    // Primary continuous spin
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    PriyaAiState.THINKING, PriyaAiState.PROCESSING -> 3000
                    PriyaAiState.EXECUTING -> 2000
                    PriyaAiState.LISTENING -> 4500
                    else -> 7500
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "coreRotation"
    )

    // Secondary counter spin
    val counterRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    PriyaAiState.THINKING, PriyaAiState.PROCESSING -> 2400
                    PriyaAiState.EXECUTING -> 1600
                    PriyaAiState.LISTENING -> 3800
                    else -> 6000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "counterRotation"
    )

    // Breathing pulse
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    PriyaAiState.LISTENING -> 750
                    PriyaAiState.SPEAKING -> 600
                    PriyaAiState.THINKING -> 850
                    else -> 2000
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "reactorPulse"
    )

    val dynamicScale = (pulseScale + (audioLevel * 0.18f)).coerceIn(0.85f, 1.45f)
    val primaryColor = style.primaryColor
    val secondaryColor = style.secondaryColor

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(coreSize)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (size.minDimension / 2f) * 0.74f

                if (style != PriyaCoreStyle.RED_SUPERNOVA_CORE && style != PriyaCoreStyle.BLOOD_MOON_CRIMSON) {
                    // ================================================================
                    // STYLE 1: GREEN QUANTUM ORBITAL REACTOR (Matches First Image)
                    // ================================================================

                    // 1. Ambient Dynamic Aura Glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.55f * dynamicScale),
                                secondaryColor.copy(alpha = 0.28f),
                                primaryColor.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 1.35f * dynamicScale
                        ),
                        center = center,
                        radius = baseRadius * 1.35f * dynamicScale
                    )

                    // 2. Tilted Elliptical Orbital Loops (Atomic loops)
                    // Loop A: Tilted at -35° (Neon Lime Green)
                    rotate(degrees = -35f + (rotationAngle * 0.4f), pivot = center) {
                        val ovalRect = Rect(
                            center.x - baseRadius * 0.95f,
                            center.y - baseRadius * 0.50f,
                            center.x + baseRadius * 0.95f,
                            center.y + baseRadius * 0.50f
                        )
                        val ovalPath = Path().apply { addOval(ovalRect) }
                        drawPath(
                            path = ovalPath,
                            color = primaryColor,
                            style = Stroke(width = 2.8.dp.toPx())
                        )
                        // Revolving Electron Node A
                        val radA = Math.toRadians((rotationAngle * 2.6).toDouble())
                        val nodeAX = center.x + (baseRadius * 0.95f * cos(radA)).toFloat()
                        val nodeAY = center.y + (baseRadius * 0.50f * sin(radA)).toFloat()
                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(nodeAX, nodeAY))
                        drawCircle(color = primaryColor.copy(alpha = 0.5f), radius = 9.dp.toPx(), center = Offset(nodeAX, nodeAY))
                    }

                    // Loop B: Tilted at +45°
                    rotate(degrees = 45f - (counterRotation * 0.5f), pivot = center) {
                        val ovalRect = Rect(
                            center.x - baseRadius * 0.92f,
                            center.y - baseRadius * 0.52f,
                            center.x + baseRadius * 0.92f,
                            center.y + baseRadius * 0.52f
                        )
                        val ovalPath = Path().apply { addOval(ovalRect) }
                        drawPath(
                            path = ovalPath,
                            color = secondaryColor,
                            style = Stroke(width = 2.6.dp.toPx())
                        )
                        // Revolving Electron Node B
                        val radB = Math.toRadians((-counterRotation * 2.8).toDouble())
                        val nodeBX = center.x + (baseRadius * 0.92f * cos(radB)).toFloat()
                        val nodeBY = center.y + (baseRadius * 0.52f * sin(radB)).toFloat()
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(nodeBX, nodeBY))
                        drawCircle(color = secondaryColor.copy(alpha = 0.5f), radius = 8.5.dp.toPx(), center = Offset(nodeBX, nodeBY))
                    }

                    // Loop C: Tilted at +80° (Near-vertical Emerald loop)
                    rotate(degrees = 80f + (rotationAngle * 0.55f), pivot = center) {
                        val ovalRect = Rect(
                            center.x - baseRadius * 0.88f,
                            center.y - baseRadius * 0.44f,
                            center.x + baseRadius * 0.88f,
                            center.y + baseRadius * 0.44f
                        )
                        val ovalPath = Path().apply { addOval(ovalRect) }
                        drawPath(
                            path = ovalPath,
                            color = Color(0xFF00FF99),
                            style = Stroke(width = 2.4.dp.toPx())
                        )
                        // Revolving Electron Node C
                        val radC = Math.toRadians((rotationAngle * 2.2).toDouble())
                        val nodeCX = center.x + (baseRadius * 0.88f * cos(radC)).toFloat()
                        val nodeCY = center.y + (baseRadius * 0.44f * sin(radC)).toFloat()
                        drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(nodeCX, nodeCY))
                    }

                    // 3. Central Glowing Emerald Energy Core
                    val coreRadius = baseRadius * 0.48f * dynamicScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                Color(0xFF00FF66),
                                Color(0xFF059669),
                                Color(0xFF013B1B)
                            ),
                            center = center,
                            radius = coreRadius
                        ),
                        center = center,
                        radius = coreRadius
                    )

                    // 4. Floating Sparkling Quantum Dust
                    val sparkAngles = floatArrayOf(20f, 85f, 150f, 210f, 280f, 335f)
                    val sparkDists = floatArrayOf(0.88f, 0.94f, 0.80f, 0.98f, 0.86f, 0.82f)
                    val sparkColors = listOf(
                        Color(0xFF00E5FF), Color(0xFF39FF14), Color.White,
                        Color(0xFF00FF99), Color(0xFF00E5FF), Color.White
                    )
                    for (i in sparkAngles.indices) {
                        val ang = Math.toRadians((sparkAngles[i] + (rotationAngle * 0.4f * (if (i % 2 == 0) 1 else -1))).toDouble())
                        val sx = center.x + (baseRadius * sparkDists[i] * cos(ang)).toFloat()
                        val sy = center.y + (baseRadius * sparkDists[i] * sin(ang)).toFloat()
                        drawCircle(
                            color = sparkColors[i],
                            radius = 3.2.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }

                } else {
                    // ================================================================
                    // STYLE 2: RED SUPERNOVA VORTEX REACTOR (Matches Second Image)
                    // ================================================================

                    // 1. Ambient Crimson Supernova Glow Aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF1744).copy(alpha = 0.65f * dynamicScale),
                                Color(0xFFB71C1C).copy(alpha = 0.35f),
                                Color(0xFF4A000A).copy(alpha = 0.15f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 1.38f * dynamicScale
                        ),
                        center = center,
                        radius = baseRadius * 1.38f * dynamicScale
                    )

                    // 2. Concentric & Swirling Vortex Tracks
                    // Ring 1: Outer Concentric Track with Dashing
                    rotate(degrees = rotationAngle, pivot = center) {
                        drawCircle(
                            color = Color(0xFFFF1744).copy(alpha = 0.5f),
                            radius = baseRadius * 1.10f,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(40f, 20f, 15f, 20f), 0f)
                            )
                        )
                    }

                    // Ring 2: Swirling Vortex Arcs
                    rotate(degrees = -counterRotation * 1.2f, pivot = center) {
                        drawCircle(
                            color = Color(0xFFFF5252).copy(alpha = 0.7f),
                            radius = baseRadius * 0.88f,
                            style = Stroke(
                                width = 2.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(50f, 25f), 0f)
                            )
                        )
                        // Orbiting Node on Middle Ring
                        val nodeX = center.x + (baseRadius * 0.88f)
                        val nodeY = center.y
                        drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(nodeX, nodeY))
                        drawCircle(color = Color(0xFFFF1744), radius = 8.dp.toPx(), center = Offset(nodeX, nodeY))
                    }

                    // Ring 3: Inner High-Speed Swirl Track
                    rotate(degrees = rotationAngle * 1.6f, pivot = center) {
                        drawCircle(
                            color = Color(0xFFFF1744).copy(alpha = 0.6f),
                            radius = baseRadius * 0.68f,
                            style = Stroke(
                                width = 2.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(30f, 15f), 0f)
                            )
                        )
                    }

                    // 3. Central White-Hot Fusion Core
                    val coreRadius = baseRadius * 0.52f * dynamicScale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White,
                                Color(0xFFFF5252),
                                Color(0xFFFF1744),
                                Color(0xFFD50000),
                                Color(0xFF4A000A)
                            ),
                            center = center,
                            radius = coreRadius
                        ),
                        center = center,
                        radius = coreRadius
                    )

                    // 4. Orbiting Red Plasma Stars & Sparks (Vivid red nodes from Image 2)
                    val starAngles = floatArrayOf(15f, 60f, 120f, 185f, 240f, 295f, 330f)
                    val starDists = floatArrayOf(1.05f, 0.78f, 0.94f, 1.12f, 0.82f, 0.98f, 0.72f)
                    val starSizes = floatArrayOf(4.5f, 3f, 5.5f, 4f, 6f, 3.5f, 5f)

                    for (i in starAngles.indices) {
                        val ang = Math.toRadians((starAngles[i] + (rotationAngle * (0.8f + (i * 0.15f)))).toDouble())
                        val sx = center.x + (baseRadius * starDists[i] * cos(ang)).toFloat()
                        val sy = center.y + (baseRadius * starDists[i] * sin(ang)).toFloat()
                        drawCircle(
                            color = if (i % 3 == 0) Color.White else Color(0xFFFF1744),
                            radius = starSizes[i].dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // State Badge with current color matching the selected reactor
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(CharcoalSurface.copy(alpha = 0.85f))
                .border(1.dp, primaryColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(primaryColor)
                )
                Text(
                    text = state.label,
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
