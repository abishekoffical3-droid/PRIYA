package com.example.ui.screens

import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@Composable
fun HomeScreen(viewModel: PriyaViewModel) {
    val aiState by viewModel.aiState.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val rmsLevel by viewModel.rmsLevel.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val isRedAlertActive by viewModel.isRedAlertActive.collectAsState()
    val selectedCoreStyle by viewModel.selectedCoreStyle.collectAsState()
    val isLiveWallpaperEnabled by viewModel.isLiveWallpaperEnabled.collectAsState()
    val voiceResponseText by viewModel.voiceResponseText.collectAsState()
    val liveTranscription by viewModel.liveTranscription.collectAsState()
    val voiceStatusMessage by viewModel.voiceStatusMessage.collectAsState()

    var inputPrompt by remember { mutableStateOf("") }
    var showVoiceSheet by remember { mutableStateOf(false) }
    val selectedSpeechLanguage by viewModel.voiceLanguage.collectAsState()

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
            showVoiceSheet = true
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
                inputPrompt = spokenText
                viewModel.selectOrCreateConversation()
                viewModel.sendMessage(spokenText, isVoiceInput = true)
                viewModel.navigateTo(PriyaScreen.CHAT)
            }
        }
    }

    LaunchedEffect(liveTranscription) {
        if (liveTranscription.isNotBlank()) {
            inputPrompt = liveTranscription
        }
    }

    val loggedInName = currentUser?.callingSalutation ?: "Boss"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // 0. Live Wallpaper Background Layer (Anime Gamer Girl from user video)
        if (isLiveWallpaperEnabled) {
            PriyaLiveWallpaperLayer(
                dimAmount = 0.52f,
                isLiveMotionEnabled = true
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // ==========================================
            // TOP HEADER: Hello, [User]
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { viewModel.navigateTo(PriyaScreen.AUTH) }
                ) {
                    Text(
                        text = if (currentUser != null) "Hello, $loggedInName" else "Hello, Boss",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val langLabel = when (selectedSpeechLanguage) {
                        "ne-NP" -> "Nepali"
                        "hi-IN" -> "Hindi"
                        else -> "English"
                    }
                    Text(
                        text = if (currentUser != null) "Firebase Sync Active • Listening in $langLabel" else "Tap to sign in with Google Account",
                        color = if (currentUser != null) Color(0xFF8E95A5) else Color(0xFFFF85A1),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Profile Avatar button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1F1122))
                            .border(1.5.dp, Color(0xFFFF2D75), CircleShape)
                            .clickable { viewModel.navigateTo(PriyaScreen.AUTH) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentUser?.photoUrl?.isNotBlank() == true) {
                            AsyncImage(
                                model = currentUser!!.photoUrl,
                                contentDescription = "Profile Photo",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            )
                        } else if (currentUser != null) {
                            Text(
                                text = (currentUser?.callingName?.take(1) ?: "U").uppercase(),
                                color = Color(0xFFFF2D75),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Sign In",
                                tint = Color(0xFFFF2D75),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    // Quick Realistic Sweet Hindi Girl Voice Test
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF221124))
                            .border(1.dp, Color(0xFFFF2D75), CircleShape)
                            .clickable { viewModel.testGirlVoice() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎙️", fontSize = 18.sp)
                    }

                    // Live Wallpaper Toggle Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isLiveWallpaperEnabled) Color(0xFF33091B) else Color(0xFF181B26))
                            .border(1.dp, if (isLiveWallpaperEnabled) Color(0xFFFF2D75) else Color(0xFF272C3E), CircleShape)
                            .clickable { viewModel.toggleLiveWallpaper(!isLiveWallpaperEnabled) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isLiveWallpaperEnabled) "🌸" else "🖼️", fontSize = 18.sp)
                    }

                    // Notification Bell with Red Indicator Dot
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF181B26))
                            .border(1.dp, Color(0xFF272C3E), CircleShape)
                            .clickable { viewModel.navigateTo(PriyaScreen.HANDSFREE_STUDIO) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Notifications",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                        // Red Notification Dot
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 9.dp, end = 11.dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF3344))
                        )
                    }
                }
            }

            // ==========================================
            // CENTER: GLOWING STAR/FLOWER ORB & RED WAVE
            // ==========================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Center Quantum Animated Core
                    Box(
                        modifier = Modifier
                            .size(260.dp)
                            .clickable { viewModel.navigateTo(PriyaScreen.LIVE_VOICE) }
                            .testTag("home_ai_core"),
                        contentAlignment = Alignment.Center
                    ) {
                        PriyaAiCore(
                            state = aiState,
                            style = selectedCoreStyle,
                            audioLevel = rmsLevel,
                            coreSize = 250.dp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Row of Direct Navigation Badges: GF MODE, EMOTION & NAKHARA, GODMODE 10 MAX, CONTINUUM MEMORY & SCREEN INTEL 3.0
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // GF MODE / COMPANION BADGE
                        val personaMode by viewModel.personaMode.collectAsState()
                        val isPouting by viewModel.isPouting.collectAsState()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isPouting) Color(0xFF381018) else Color(0xFF2E0824))
                                .border(1.dp, if (isPouting) Color(0xFFFF5555) else Color(0xFFFF2D75), RoundedCornerShape(20.dp))
                                .clickable {
                                    val nextMode = when (personaMode) {
                                        com.example.agent.PriyaPersonaMode.GF_MODE -> com.example.agent.PriyaPersonaMode.FRIENDLY_MODE
                                        com.example.agent.PriyaPersonaMode.FRIENDLY_MODE -> com.example.agent.PriyaPersonaMode.ASSISTANT_MODE
                                        com.example.agent.PriyaPersonaMode.ASSISTANT_MODE -> com.example.agent.PriyaPersonaMode.GF_MODE
                                    }
                                    viewModel.setPersonaMode(nextMode)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(if (isPouting) "😤" else personaMode.icon, fontSize = 11.sp)
                                Text(
                                    if (isPouting) "NAKHARA" else personaMode.name.replace("_MODE", ""),
                                    color = Color(0xFFFF85A1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // ACTIVE EMOTION & NAKHARA LEVEL BADGE
                        val currentEmotion by viewModel.currentEmotion.collectAsState()
                        val nakharaLevel by viewModel.nakharaLevel.collectAsState()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(currentEmotion.colorHex).copy(alpha = 0.20f))
                                .border(1.dp, Color(currentEmotion.colorHex), RoundedCornerShape(20.dp))
                                .clickable {
                                    val next = viewModel.cycleEmotion()
                                    viewModel.showToast("${next.emoji} ${next.labelNp} (Nakhara L$nakharaLevel)")
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(currentEmotion.emoji, fontSize = 11.sp)
                                Text(
                                    "${currentEmotion.labelNp.substringBefore(" ")} (L$nakharaLevel)",
                                    color = Color(currentEmotion.colorHex),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                        // DEVICE DIAGNOSTICS Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF260510))
                                .border(1.dp, Color(0xFFFF2D55), RoundedCornerShape(20.dp))
                                .clickable { viewModel.navigateTo(PriyaScreen.DEVICE_DASHBOARD) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("⚡", fontSize = 11.sp)
                                Text(
                                    "SYSTEM",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // CONTINUUM MEMORY Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF1B0A26))
                                .border(1.dp, Color(0xFFC084FC), RoundedCornerShape(20.dp))
                                .clickable { viewModel.navigateTo(PriyaScreen.MEMORY) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("🧠", fontSize = 11.sp)
                                Text(
                                    "MEMORY",
                                    color = Color(0xFFE9D5FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // SCREEN INTELLIGENCE 3.0 Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF0A1826))
                                .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(20.dp))
                                .clickable { viewModel.navigateTo(PriyaScreen.SCREEN_INTELLIGENCE) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("👁️", fontSize = 11.sp)
                                Text(
                                    "SCREEN",
                                    color = Color(0xFF7DD3FC),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }

                        // WEB SEARCH HUB Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF0F2618))
                                .border(1.dp, Color(0xFF00FF66), RoundedCornerShape(20.dp))
                                .clickable { viewModel.navigateTo(PriyaScreen.SEARCH_HUB) }
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text("🔍", fontSize = 11.sp)
                                Text(
                                    "SEARCH",
                                    color = Color(0xFF66FF99),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Row of Glowing Red Soundwave Dots
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val infiniteTransition = rememberInfiniteTransition(label = "DotWave")
                        for (i in 0 until 28) {
                            val pulse by infiniteTransition.animateFloat(
                                initialValue = 0.4f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(600, delayMillis = (i * 35) % 600, easing = LinearEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "dot_$i"
                            )
                            val dotAlpha = if (isListening) pulse else 0.85f
                            val dotHeight = if (isListening) (4 + (pulse * (rmsLevel * 10f)).coerceIn(0f, 16f)).dp else 4.5.dp

                            Box(
                                modifier = Modifier
                                    .width(4.5.dp)
                                    .height(dotHeight)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF2233).copy(alpha = dotAlpha))
                            )
                        }
                    }
                }
            }

            // ==========================================
            // LIVE VOICE SPEECH & QUICK VOICE COMMANDS
            // ==========================================
            if (isListening || isSpeaking || voiceResponseText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF140D1E))
                        .border(1.dp, if (isListening) Color(0xFFFF2233) else Color(0xFFC084FC), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isListening) "🎙️ LISTENING: ${if (liveTranscription.isNotBlank()) liveTranscription else voiceStatusMessage}"
                                else "🌸 PRIYA: $voiceResponseText",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2
                            )
                        }
                        if (voiceResponseText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    if (isSpeaking) viewModel.voiceManager.stopSpeaking()
                                    else viewModel.voiceManager.speak(voiceResponseText)
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = "Speak reply",
                                    tint = Color(0xFFC084FC),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick Voice Test Command Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickPrompts = listOf(
                    Pair("👑 भनेको मान्ने", "user le vaneko sabai mana"),
                    Pair("🌸 नमस्ते प्रिया", "नमस्ते प्रिया, कस्तो छ?"),
                    Pair("🎵 गीत बजाउ", "YouTube ma Kesariya song play gara"),
                    Pair("💰 मेरो खर्च", "मेरो खर्च हिसाब देखाउ"),
                    Pair("📱 युट्युब खोल", "YouTube khol"),
                    Pair("🧠 मेरो बारेमा", "timi malai kati chinchau?"),
                    Pair("💡 के गर्न सक्छौ?", "timi kk garna sakxau?"),
                    Pair("⭐ आजको दिन", "आज के तिथि हो?")
                )
                items(quickPrompts) { (label, cmd) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A1224))
                            .border(1.dp, Color(0xFF3B2A4C), RoundedCornerShape(14.dp))
                            .clickable { viewModel.sendVoicePrompt(cmd) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // ==========================================
            // BOTTOM INPUT PILL BAR: Ask BOSS anything...
            // ==========================================
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF0F121C))
                        .border(1.dp, Color(0xFF22283A), RoundedCornerShape(28.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextField(
                            value = inputPrompt,
                            onValueChange = { inputPrompt = it },
                            placeholder = {
                                Text(
                                    text = if (isListening) "Listening to voice..." else "Ask $loggedInName anything...",
                                    color = if (isListening) Color(0xFFFF2233) else Color(0xFF6B7280),
                                    fontSize = 15.sp
                                )
                            },
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = Color(0xFFFF3344),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    if (inputPrompt.isNotBlank()) {
                                        val text = inputPrompt.trim()
                                        inputPrompt = ""
                                        viewModel.sendMessage(text)
                                        viewModel.navigateTo(PriyaScreen.CHAT)
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        // Microphone Button inside Input Pill (Speech-to-Text)
                        IconButton(
                            onClick = {
                                if (!hasMicPermission) {
                                    micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                } else {
                                    showVoiceSheet = true
                                    viewModel.startVoiceListening()
                                }
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("home_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                                contentDescription = "Voice Input",
                                tint = if (isListening) Color(0xFFFF2233) else Color(0xFF9CA3AF),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Send Button
                        IconButton(
                            onClick = {
                                if (inputPrompt.isNotBlank()) {
                                    val text = inputPrompt.trim()
                                    inputPrompt = ""
                                    viewModel.sendMessage(text)
                                    viewModel.navigateTo(PriyaScreen.CHAT)
                                }
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                tint = Color(0xFFFF3344),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Quick Shortcut Card Previews
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left shortcut: Equalizer (Hands-Free)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF140D14))
                        .border(1.dp, Color(0xFF2A1520), RoundedCornerShape(16.dp))
                        .clickable { viewModel.navigateTo(PriyaScreen.HANDSFREE_STUDIO) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Hands-free studio",
                        tint = Color(0xFFFF3355),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Middle shortcut: Productivity & Tasks
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF160E1E))
                        .border(1.dp, Color(0xFF6B21A8), RoundedCornerShape(16.dp))
                        .clickable { viewModel.navigateTo(PriyaScreen.PRODUCTIVITY) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Tasks & Focus",
                            tint = Color(0xFFA855F7),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "TASKS",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Project Brain shortcut
                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1B1226))
                        .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(16.dp))
                        .clickable { viewModel.navigateTo(PriyaScreen.PROJECT_BRAIN) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Project Brain",
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            "BRAIN",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Creative Studio shortcut
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1D1126))
                        .border(1.dp, Color(0xFFA855F7), RoundedCornerShape(16.dp))
                        .clickable { viewModel.navigateTo(PriyaScreen.CREATIVE_STUDIO) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hub,
                            contentDescription = "Creative Studio",
                            tint = Color(0xFFA855F7),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            "STUDIO",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                // Right shortcut: Camera (AI Live Vision)
                Box(
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF140D14))
                        .border(1.dp, Color(0xFF2A1520), RoundedCornerShape(16.dp))
                        .clickable { viewModel.navigateTo(PriyaScreen.HANDSFREE_STUDIO) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Camera Vision",
                        tint = Color(0xFFFF3355),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // ==========================================
            // BOTTOM NAVIGATION BAR
            // ==========================================
            FuturisticBottomBar(
                currentScreen = PriyaScreen.HOME,
                onHomeClick = { /* Already here */ },
                onChatClick = {
                    viewModel.selectOrCreateConversation()
                    viewModel.navigateTo(PriyaScreen.CHAT)
                },
                onVoiceClick = {
                    viewModel.navigateTo(PriyaScreen.LIVE_VOICE)
                },
                onTriggersClick = {
                    viewModel.navigateTo(PriyaScreen.TRIGGERS)
                },
                onSettingsClick = {
                    viewModel.navigateTo(PriyaScreen.SETTINGS)
                },
                isListening = isListening
            )
        }

        // ==========================================
        // SPEECH-TO-TEXT VOICE INPUT BOTTOM SHEET
        // ==========================================
        if (showVoiceSheet) {
            SpeechToTextInputSheet(
                isListening = isListening,
                liveTranscription = liveTranscription,
                rmsLevel = rmsLevel,
                statusMessage = voiceStatusMessage,
                selectedLanguage = selectedSpeechLanguage,
                hasMicPermission = hasMicPermission,
                onDismissRequest = {
                    showVoiceSheet = false
                    viewModel.stopVoiceListening()
                },
                onStartListening = {
                    viewModel.startVoiceListening()
                },
                onStopListening = {
                    viewModel.stopVoiceListening()
                },
                onLanguageSelected = { lang ->
                    viewModel.setSpeechLanguage(lang)
                },
                onSendQuery = { query ->
                    showVoiceSheet = false
                    viewModel.sendMessage(query, isVoiceInput = true)
                    viewModel.navigateTo(PriyaScreen.CHAT)
                },
                onInsertText = { text ->
                    inputPrompt = text
                    showVoiceSheet = false
                },
                onRequestPermission = {
                    micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                },
                onLaunchSystemSpeechDialog = {
                    if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        showVoiceSheet = false
                        runCatching {
                            speechDialogLauncher.launch(viewModel.voiceManager.createSpeechRecognizerIntent(selectedSpeechLanguage))
                        }.onFailure {
                            viewModel.showToast("System speech dialog unavailable — using live mic.")
                            viewModel.startVoiceListening()
                        }
                    } else {
                        micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        }
    }
}
