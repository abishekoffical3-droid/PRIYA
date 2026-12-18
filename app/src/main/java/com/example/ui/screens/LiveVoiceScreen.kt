package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
    val isMicMuted by viewModel.isMicMuted.collectAsState()
    val isOutputMuted by viewModel.isOutputMuted.collectAsState()
    val callDurationSeconds by viewModel.callDurationSeconds.collectAsState()
    val currentEmotion by viewModel.currentEmotion.collectAsState()

    var showMicInfoDialog by remember { mutableStateOf(false) }
    var quickTextInput by remember { mutableStateOf("") }
    var showExpressiveAvatar by remember { mutableStateOf(true) }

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
        } else if (!isMicSessionActive && !isListening) {
            viewModel.startVoiceListening()
        }
    }

    val formattedCallTimer = remember(callDurationSeconds) {
        val mins = callDurationSeconds / 60L
        val secs = callDurationSeconds % 60L
        String.format("%02d:%02d", mins, secs)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Call Connection Indicator + Timer + Profile + Exit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isMicMuted -> Color(0xFFFFB74D)
                                    isSpeaking -> NeonCyan
                                    isMicSessionActive || isListening -> NeonGreen
                                    else -> CrimsonBright
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (isMicSessionActive) "PRIYA VOICE CALL • $formattedCallTimer" else "PRIYA VOICE CALL",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (isElevenLabsVoiceEnabled) "${selectedVoiceProfile.name.substringBefore(" (")} • ElevenLabs"
                            else "${selectedVoiceProfile.name.substringBefore(" (")} • Human Neural",
                            color = NeonGreen,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isElevenLabsSynthesizing || isGeminiTtsSynthesizing) {
                        CircularProgressIndicator(
                            color = NeonGreen,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HANDSFREE_STUDIO) },
                        modifier = Modifier.testTag("voice_handsfree_button")
                    ) {
                        Icon(
                            Icons.Default.SettingsAccessibility,
                            contentDescription = "Hands-Free & Accessibility",
                            tint = CrimsonBright
                        )
                    }

                    IconButton(
                        onClick = { showMicInfoDialog = true },
                        modifier = Modifier.testTag("voice_info_button")
                    ) {
                        Icon(
                            Icons.Default.HelpOutline,
                            contentDescription = "Call mode help",
                            tint = TextSecondary
                        )
                    }

                    IconButton(
                        onClick = {
                            viewModel.stopVoiceListening()
                            viewModel.navigateTo(PriyaScreen.HOME)
                        },
                        modifier = Modifier.testTag("voice_exit_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Exit Voice Call",
                            tint = TextSecondary
                        )
                    }
                }
            }

            // Language + Mode Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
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
                                .minimumInteractiveComponentSize()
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

                // Auto-Mic Continuous Call Mode Toggle
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isContinuousVoice) Color(0xFF0E2B19) else CharcoalSurface)
                        .border(1.dp, if (isContinuousVoice) NeonGreen else CharcoalElevated, RoundedCornerShape(16.dp))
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
                            text = if (isContinuousVoice) "HANDS-FREE CALL" else "SINGLE TURN",
                            color = if (isContinuousVoice) NeonGreen else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Mic permission card if missing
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
                                text = "Tap here to allow microphone for hands-free voice call",
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Live Status & Barge-In Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = voiceStatusMessage,
                    color = when {
                        isMicMuted -> Color(0xFFFFB74D)
                        isListening -> NeonGreen
                        isSpeaking -> NeonCyan
                        else -> CrimsonBright
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (isSpeaking) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF33091B))
                            .border(1.dp, CrimsonBright, RoundedCornerShape(12.dp))
                            .clickable { viewModel.bargeInVoice() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("voice_barge_in_pill")
                    ) {
                        Text(
                            text = "✋ INTERRUPT",
                            color = CrimsonBright,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // Center: Expressive Avatar / Quantum Core + Live Call Transcript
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
                        modifier = Modifier.padding(bottom = 4.dp)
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
                                isListening = isListening || (isMicSessionActive && !isMicMuted),
                                audioLevel = rmsLevel,
                                isPouting = false,
                                avatarSize = 216.dp
                            )
                        } else {
                            PriyaAiCore(
                                state = aiState,
                                style = selectedCoreStyle,
                                audioLevel = rmsLevel,
                                coreSize = 236.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        borderColor = CrimsonBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "LIVE CALL TRANSCRIPT",
                                color = CrimsonBright,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (liveTranscription.isNotBlank()) {
                                Row {
                                    Text("YOU: ", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                    Text(liveTranscription, color = TextPrimary, fontSize = 13.sp)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                            }

                            Row {
                                Text("PRIYA: ", color = CrimsonBright, fontWeight = FontWeight.Bold, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                                Text(voiceResponseText, color = TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                            }
                        }
                    }
                }
            }

            // Quick Smart Command Pills
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val voicePills = listOf(
                    Pair("👁️ स्क्रीन पढ", "screen ma k chha padh ani maile aba k garne?"),
                    Pair("📩 मेसेज पढ", "unread messages padh"),
                    Pair("🌐 Web Search", "search today nepal news in browser"),
                    Pair("📱 युट्युब", "YouTube ma Kesariya song play gara"),
                    Pair("🐍 Python", "run python script"),
                    Pair("🌸 कस्तो छ?", "नमस्ते प्रिया, कस्तो छ?")
                )
                items(voicePills) { (label, command) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CharcoalSurface)
                            .border(1.dp, CrimsonBorder.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { viewModel.sendVoicePrompt(command) }
                            .padding(vertical = 7.dp, horizontal = 10.dp),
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

            Spacer(modifier = Modifier.height(6.dp))

            // CALL-SYSTEM CONTROL DOCK (4 Clean Controls: Mic Mute, Connect/End Call, Speaker Mute, Chat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xFF10131D))
                    .border(1.dp, Color(0xFF23283A), RoundedCornerShape(28.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Mute Mic (pauses capture during call without ending session)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { viewModel.toggleMicMute() },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(if (isMicMuted) Color(0xFF3E2600) else CharcoalSurface)
                            .border(1.dp, if (isMicMuted) Color(0xFFFFB74D) else CharcoalElevated, CircleShape)
                            .testTag("voice_mic_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isMicMuted) "Unmute Microphone" else "Mute Microphone",
                            tint = if (isMicMuted) Color(0xFFFFB74D) else TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        if (isMicMuted) "MIC OFF" else "MIC ON",
                        color = if (isMicMuted) Color(0xFFFFB74D) else TextSecondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // 2. Main Call Connect / End Call Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val callConnected = isMicSessionActive || isListening
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(if (callConnected) Color(0xFFD50000) else Color(0xFF00C853))
                            .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .clickable {
                                if (callConnected) {
                                    viewModel.stopVoiceListening()
                                } else {
                                    viewModel.startVoiceListening()
                                }
                            }
                            .testTag("voice_mic_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (callConnected) Icons.Default.CallEnd else Icons.Default.Call,
                            contentDescription = if (callConnected) "End Voice Call" else "Start Voice Call",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (callConnected) "END CALL" else "START CALL",
                        color = if (callConnected) CrimsonBright else NeonGreen,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // 3. Speaker Mute (wired directly to VoiceManager._isOutputMuted)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { viewModel.toggleOutputMute() },
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(if (isOutputMuted) Color(0xFF3A0F18) else CharcoalSurface)
                            .border(1.dp, if (isOutputMuted) CrimsonBright else CharcoalElevated, CircleShape)
                            .testTag("voice_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isOutputMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isOutputMuted) "Unmute Speaker" else "Mute Speaker",
                            tint = if (isOutputMuted) CrimsonBright else TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        if (isOutputMuted) "SPEAKER OFF" else "SPEAKER",
                        color = if (isOutputMuted) CrimsonBright else TextSecondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // 4. Popup System Speech / Text Chat Switcher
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
                            .border(1.dp, CharcoalElevated, CircleShape)
                            .testTag("voice_text_mode_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Switch to Chat",
                            tint = NeonCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text("CHAT", color = NeonCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Text Command Input Bar (plus optional System Mic button inside row)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quickTextInput,
                    onValueChange = { quickTextInput = it },
                    placeholder = { Text("Type command or speak anytime...", fontSize = 11.5.sp, color = TextTertiary) },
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
                        viewModel.stopVoiceListening()
                        try {
                            speechDialogLauncher.launch(viewModel.voiceManager.createSpeechRecognizerIntent())
                        } catch (_: Exception) {
                            viewModel.startVoiceListening()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0B192E))
                        .border(1.dp, NeonCyan.copy(alpha = 0.6f), CircleShape)
                        .testTag("voice_google_dialog_button")
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "System Speech Dialog", tint = NeonCyan)
                }

                IconButton(
                    onClick = {
                        if (quickTextInput.isNotBlank()) {
                            val msg = quickTextInput.trim()
                            quickTextInput = ""
                            viewModel.sendVoicePrompt(msg)
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CrimsonPrimary)
                        .testTag("voice_quick_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice prompt", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (showMicInfoDialog) {
            AlertDialog(
                onDismissRequest = { showMicInfoDialog = false },
                icon = {
                    Icon(Icons.Default.Call, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(32.dp))
                },
                title = {
                    Text(
                        text = "How PRIYA Voice Call Works",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "1. Live Phone-Call Experience:\nTap START CALL once to talk continuously. After PRIYA finishes replying in her human neural voice, the mic automatically resumes listening.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "2. Mute Mic vs End Call:\nUse MIC OFF to pause listening temporarily while keeping your call connected, or tap the red END CALL button to hang up.",
                            color = NeonGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 17.sp
                        )
                        Text(
                            text = "3. Instant Interrupt (Barge-In):\nTap the avatar or INTERRUPT pill anytime while PRIYA is speaking to cut in immediately.",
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
