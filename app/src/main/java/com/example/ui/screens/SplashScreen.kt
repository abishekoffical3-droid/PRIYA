package com.example.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.PriyaAiCore
import com.example.ui.components.PriyaAiState
import com.example.ui.theme.*

@Composable
fun SplashScreen() {
    val transition = rememberInfiniteTransition(label = "SplashGlow")
    val alphaAnim by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splashPulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PriyaAiCore(
                state = PriyaAiState.IDLE,
                coreSize = 220.dp
            )

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = "PRIYA",
                color = TextPrimary,
                fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 8.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.alpha(alphaAnim)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "YOUR INTELLIGENT PERSONAL AI COMPANION",
                color = CrimsonBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "BY AB-DEV-STUDIO • ABISHEK BHUSAL",
                color = TextTertiary,
                fontSize = 10.sp,
                letterSpacing = 1.5.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
