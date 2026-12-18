package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.GlassCard
import com.example.ui.components.PriyaAiCore
import com.example.ui.components.PriyaAiState
import com.example.ui.components.PriyaExpressiveAvatar
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@Composable
fun LiveVoiceScreen(viewModel: PriyaViewModel) {
    val aiState by viewModel.aiState.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isMicSessionActive by viewModel.isMicSessionActive.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val liveTranscription by viewModel.liveTranscription.collectAsState()
    val voiceResponseText by viewModel.voiceResponseText.collectAsState()
    val rmsLevel by viewModel.rmsLevel.collectAsState()
    val currentLang by viewModel.voiceLanguage.collectAsState()
    val isContinuousVoice by viewModel.isContinuousVoice.collectAsState()
    val voiceStatusMessage by viewModel.voiceStatusMessage.collectAsState()
    val isElevenLabsVoiceEnabled by viewModel.isElevenLabsVoiceEnabled.collectAsState()
    val isElevenLabsSynthesizing by viewModel.isElevenLabsSynthesizing.collectAsState()
    val isGeminiTtsSynthesizing by viewModel.isGeminiTtsSynthesizing.collectAsState()
    val selectedVoiceProfile by viewModel.selectedVoiceProfile.collectAsState()
    val selectedCoreStyle by viewModel.selectedCoreStyle.collectAsState()

    var isMuted by remember { mutableStateOf(false) }
    var showMicInfoDialog by remember { mutableStateOf(false) }
    var quickTextInput by remember { mutableStateOf("") }
    var showExpressiveAvatar by remember { mutableStateOf(true) }
    val currentEmotion by viewModel.currentEmotion.collectAsState()
    val isPouting by viewModel.isPouting.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.startVoiceListening()
        }
    }

    val speechDialogLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.sendVoicePrompt(spokenText)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
        } else if (!isListening) {
            viewModel.startVoiceListening()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Mode & Language Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isMicSessionActive || isListening) CrimsonBright else if (isSpeaking) NeonCyan else NeonGreen)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "PRIYA LIVE VOICE TRANSMISSION",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val currentEmotion by viewModel.currentEmotion.collectAsState()
                    val nakharaLevel by viewModel.nakharaLevel.collectAsState()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(currentEmotion.colorHex).copy(alpha = 0.20f))
                            .border(1.dp, Color(currentEmotion.colorHex), RoundedCornerShape(12.dp))
                            .clickable {
                                val next = viewModel.cycleEmotion()
                                viewModel.showToast("${next.emoji} Priya Emotion: ${next.labelNp}")
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${currentEmotion.emoji} ${currentEmotion.labelNp.substringBefore(" ")} L$nakharaLevel",
                            color = Color(currentEmotion.colorHex),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    val isVoiceSynthesizing = isElevenLabsSynthesizing || isGeminiTtsSynthesizing
                    val shortProfileName = selectedVoiceProfile.name.substringBefore(" (")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF10301B))
                            .border(1.dp, NeonGreen, RoundedCornerShape(12.dp))
                            .clickable { viewModel.navigateTo(PriyaScreen.SETTINGS) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isVoiceSynthesizing) {
                                CircularProgressIndicator(color = NeonGreen, strokeWidth = 1.5.dp, modifier = Modifier.size(10.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = when {
                                    isVoiceSynthesizing -> "⚡ Streaming..."
                                    isElevenLabsVoiceEnabled -> "🌸 $shortProfileName • EL"
                                    else -> "🌸 $shortProfileName • Neural"
                                },
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HANDSFREE_STUDIO) },
                        modifier = Modifier.testTag("voice_handsfree_button")
                    ) {
                        Icon(Icons.Default.SettingsAccessibility, contentDescription = "Hands-Free & Accessibility", tint = CrimsonBright)
                    }

                    IconButton(
                        onClick = { showMicInfoDialog = true },
                        modifier = Modifier.testTag("voice_info_button")
                    ) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Why mic stops", tint = TextSecondary)
                    }

                    // Exit Button
                    IconButton(
                        onClick = {
                            viewModel.stopVoiceListening()
                            viewModel.navigateTo(PriyaScreen.HOME)
                        },
                        modifier = Modifier.testTag("voice_exit_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Exit Voice Mode", tint = TextSecondary)
                    }
                }
            }

            // Language Selector Chips & Continuous Mode Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val langs = listOf(
                        Pair("ne-NP", "Nepali"),
                        Pair("en-US", "English"),
                        Pair("hi-IN", "Hindi")
                    )
                    langs.forEach { (code, label) ->
                        val isSelected = currentLang == code
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) CrimsonPrimary else CharcoalSurface)
                                .border(1.dp, if (isSelected) CrimsonBright else CrimsonBorder.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .clickable { viewModel.setVoiceLanguage(code) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // Continuous Mic Toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isContinuousVoice) CrimsonDark.copy(alpha = 0.5f) else CharcoalSurface)
                        .border(1.dp, if (isContinuousVoice) CrimsonBright else CharcoalElevated, RoundedCornerShape(16.dp))
                        .clickable { viewModel.toggleContinuousVoice(!isContinuousVoice) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("voice_continuous_toggle")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isContinuousVoice) NeonGreen else TextTertiary)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isContinuousVoice) "AUTO-MIC" else "MANUAL",
                            color = if (isContinuousVoice) Color.White else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Permission or Gemini status banner
            if (!hasMicPermission) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
                    borderColor = NeonCyan
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MICROPHONE PERMISSION NEEDED",
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Tap here to grant microphone permission for live voice conversation",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else if (!viewModel.hasValidGeminiKey()) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.navigateTo(PriyaScreen.SETTINGS) },
                    borderColor = NeonGreen
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FIREBASE AI LOGIC READY",
                                color = NeonGreen,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Powered by Gemini 4 Hydrogen — tap to customize voice or backup models.",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Status message
            Text(
                text = voiceStatusMessage,
                color = if (isListening) CrimsonBright else NeonCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )

            // Center: EXPRESSIVE LIP-SYNC AVATAR OR QUANTUM AI CORE (Tap during speech for instant barge-in)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (showExpressiveAvatar) CrimsonPrimary else CharcoalSurface)
                                .border(1.dp, if (showExpressiveAvatar) CrimsonBright else CharcoalElevated, RoundedCornerShape(14.dp))
                                .clickable { showExpressiveAvatar = true }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("voice_avatar_mode_chip")
                        ) {
                            Text("💖 AVATAR", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (!showExpressiveAvatar) NeonCyan.copy(alpha = 0.25f) else CharcoalSurface)
                                .border(1.dp, if (!showExpressiveAvatar) NeonCyan else CharcoalElevated, RoundedCornerShape(14.dp))
                                .clickable { showExpressiveAvatar = false }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("voice_orb_mode_chip")
                        ) {
                            Text("⚛️ ORB CORE", color = if (!showExpressiveAvatar) NeonCyan else TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Box(
                        modifier = Modifier.clickable {
                            if (isSpeaking || aiState == PriyaAiState.PROCESSING || aiState == PriyaAiState.THINKING) {
                                viewModel.bargeInVoice()
                            } else if (!isMicSessionActive) {
                                viewModel.startVoiceListening()
                            }
                        }
                    ) {
                        if (showExpressiveAvatar) {
                            PriyaExpressiveAvatar(
                                emotionState = currentEmotion,
                                isSpeaking = isSpeaking,
                                isListening = isListening || isMicSessionActive,
                                audioLevel = rmsLevel,
                                isPouting = isPouting,
                                avatarSize = 232.dp
                            )
                        } else {
                            PriyaAiCore(
                                state = aiState,
                                style = selectedCoreStyle,
                                audioLevel = rmsLevel,
                                coreSize = 260.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // LIVE TRANSCRIPTION DISPLAY
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp),
                        borderColor = CrimsonBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "LIVE TRANSCRIPTION",
                                color = CrimsonBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (liveTranscription.isNotBlank()) {
                                Row {
                                    Text("USER: ", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                    Text(liveTranscription, color = TextPrimary, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            Row {
                                Text("PRIYA: ", color = CrimsonBright, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                Text(voiceResponseText, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }

            // Quick interactive prompt pills & Test Speaker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "QUICK VOICE PROMPTS",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                TextButton(
                    onClick = { viewModel.voiceManager.testGirlVoice() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("🔊 TEST SPEAKER", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val voicePills = listOf(
                    Pair("🌸 नमस्ते प्रिया", "नमस्ते प्रिया, कस्तो छ?"),
                    Pair("🎵 गीत बजाउ", "YouTube ma Kesariya song play gara"),
                    Pair("💰 मेरो खर्च", "मेरो खर्च हिसाब देखाउ"),
                    Pair("📱 युट्युब खोल", "YouTube khol"),
                    Pair("🔥 Free Fire", "Free Fire khol"),
                    Pair("🎮 गेम मोड", "game mode on"),
                    Pair("⭐ आजको तिथि", "आज के तिथि हो?"),
                    Pair("💡 के गर्न सक्छौ?", "timi kk garna sakxau?"),
                    Pair("🌸 Hello Priya!", "Hello Priya, how are you?")
                )
                items(voicePills) { (label, command) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CharcoalSurface)
                            .border(1.dp, CrimsonBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { viewModel.sendVoicePrompt(command) }
                            .padding(vertical = 6.dp, horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // PRIMARY BUTTONS: STOP, MIC, POPUP MIC, MUTE, TEXT MODE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // STOP
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            viewModel.stopVoiceListening()
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(CharcoalSurface)
                            .border(1.dp, CrimsonBorder, CircleShape)
                            .testTag("voice_stop_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop", tint = CrimsonBright)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("STOP", color = TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }

                // GOOGLE VOICE MODAL (100% RELIABLE SYSTEM DIALOG)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            viewModel.stopVoiceListening()
                            try {
                                speechDialogLauncher.launch(viewModel.voiceManager.createSpeechRecognizerIntent())
                            } catch (_: Exception) {
                                viewModel.startVoiceListening()
                            }
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0B192E))
                            .border(1.dp, NeonCyan, CircleShape)
                            .testTag("voice_google_dialog_button")
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Google Speech Dialog", tint = NeonCyan)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("POPUP MIC", color = NeonCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }

                // MIC / PERSISTENT VOICE TOGGLE (CENTER LARGER)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(if (isMicSessionActive || isListening) CrimsonBright else CharcoalElevated)
                            .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                            .clickable {
                                if (isMicSessionActive || isListening) {
                                    viewModel.stopVoiceListening()
                                } else {
                                    viewModel.startVoiceListening()
                                }
                            }
                            .testTag("voice_mic_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMicSessionActive || isListening) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Toggle Mic",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (isMicSessionActive) "ALWAYS ON" else if (isListening) "LISTENING" else "TAP TO TALK",
                        color = CrimsonBright,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // MUTE
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            if (isMuted) {
                                viewModel.voiceManager.stopSpeaking()
                            }
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(CharcoalSurface)
                            .border(1.dp, CrimsonBorder, CircleShape)
                            .testTag("voice_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Mute",
                            tint = if (isMuted) Color.Red else TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(if (isMuted) "MUTED" else "MUTE", color = TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }

                // TEXT MODE
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            viewModel.stopVoiceListening()
                            viewModel.selectOrCreateConversation()
                            viewModel.navigateTo(PriyaScreen.CHAT)
                        },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(CharcoalSurface)
                            .border(1.dp, CrimsonBorder, CircleShape)
                            .testTag("voice_text_mode_button")
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = "Text Mode", tint = TextSecondary)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("TEXT MODE", color = TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Voice Test input bar (allows instant voice testing even when mic is silent or busy)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quickTextInput,
                    onValueChange = { quickTextInput = it },
                    placeholder = { Text("Type message or command here...", fontSize = 11.sp, color = TextTertiary) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_quick_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CrimsonBright,
                        unfocusedBorderColor = CharcoalElevated,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(20.dp)
                )

                IconButton(
                    onClick = {
                        if (quickTextInput.isNotBlank()) {
                            val msg = quickTextInput.trim()
                            quickTextInput = ""
                            viewModel.sendVoicePrompt(msg)
                        }
                    },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(CrimsonPrimary)
                        .testTag("voice_quick_send_button")
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Speak Input", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        // MIC HELP DIALOG
        if (showMicInfoDialog) {
            AlertDialog(
                onDismissRequest = { showMicInfoDialog = false },
                icon = {
                    Icon(Icons.Default.Mic, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(32.dp))
                },
                title = {
                    Text(
                        text = "Why Microphone Stops Listening",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "1. Android OS Battery Conservation:\nAndroid speech recognizer pauses after silence to preserve battery life.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "2. Continuous Conversation:\nEnable 'CONTINUOUS' mode above to automatically rearm the microphone after Priya finishes speaking.",
                            color = CrimsonBright,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "3. Manual Mode:\nTap the central mic orb whenever you wish to speak or give a command.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showMicInfoDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) {
                        Text("GOT IT", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                },
                containerColor = CharcoalDark
            )
        }
    }
}
