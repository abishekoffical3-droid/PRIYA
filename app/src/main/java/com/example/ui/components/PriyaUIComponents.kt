package com.example.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CrimsonBorder,
    backgroundColor: Color = CharcoalSurface.copy(alpha = 0.75f),
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(cornerRadius))
            .padding(16.dp),
        content = content
    )
}

@Composable
fun NeonStatusIndicator(
    label: String,
    statusText: String,
    statusColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(CharcoalDark.copy(alpha = 0.85f))
            .border(0.8.dp, CrimsonBorder.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(statusColor)
        )
        Text(
            text = "$label: ",
            color = TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = statusText,
            color = TextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun FuturisticBottomBar(
    currentScreen: com.example.ui.viewmodel.PriyaScreen = com.example.ui.viewmodel.PriyaScreen.HOME,
    onHomeClick: () -> Unit = {},
    onChatClick: () -> Unit = {},
    onVoiceClick: () -> Unit = {},
    onTriggersClick: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    isListening: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Pulse animation for voice button
    val infiniteTransition = rememberInfiniteTransition(label = "VoiceGlow")
    val voiceGlowScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voicePulse"
    )

    val activeColor = Color(0xFFFF3344)
    val inactiveColor = Color(0xFF8E95A5)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        // Futuristic Bar Container matching screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFF0F121C).copy(alpha = 0.96f))
                .border(1.dp, Color(0xFF1E2336), RoundedCornerShape(30.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. HOME
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onHomeClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("nav_home_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Home",
                    tint = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.HOME) activeColor else inactiveColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Home",
                    color = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.HOME) activeColor else inactiveColor,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.HOME) FontWeight.Bold else FontWeight.Normal
                )
            }

            // 2. CHAT
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onChatClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("nav_chat_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = "Chat",
                    tint = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.CHAT) activeColor else inactiveColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Chat",
                    color = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.CHAT) activeColor else inactiveColor,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.CHAT) FontWeight.Bold else FontWeight.Normal
                )
            }

            Spacer(modifier = Modifier.width(52.dp)) // Space for elevated center mic orb

            // 3. TRIGGERS
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onTriggersClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("nav_triggers_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = "Triggers",
                    tint = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.TRIGGERS) activeColor else inactiveColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Triggers",
                    color = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.TRIGGERS) activeColor else inactiveColor,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.TRIGGERS) FontWeight.Bold else FontWeight.Normal
                )
            }

            // 4. SETTINGS
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onSettingsClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("nav_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.SETTINGS) activeColor else inactiveColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Settings",
                    color = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.SETTINGS) activeColor else inactiveColor,
                    fontSize = 10.sp,
                    fontWeight = if (currentScreen == com.example.ui.viewmodel.PriyaScreen.SETTINGS) FontWeight.Bold else FontWeight.Normal
                )
            }
        }

        // CENTER: ELEVATED GLOWING VOICE ORB BUTTON WITH RED RING HALO
        Box(
            modifier = Modifier
                .offset(y = (-10).dp)
                .size(68.dp)
                .testTag("nav_voice_button"),
            contentAlignment = Alignment.Center
        ) {
            // Glowing Red Outer Halo Ring
            Box(
                modifier = Modifier
                    .size(if (isListening) 66.dp * voiceGlowScale else 62.dp)
                    .clip(CircleShape)
                    .border(2.dp, activeColor, CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                activeColor.copy(alpha = if (isListening) 0.5f else 0.25f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Center Nebula Orb Surface
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFF9E80),
                                Color(0xFFE040FB),
                                Color(0xFF3D5AFE),
                                Color(0xFF1E1035)
                            )
                        )
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = Color.White),
                        onClick = onVoiceClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice Assistant",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
