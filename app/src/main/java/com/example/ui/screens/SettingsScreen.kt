package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.AIProviderConfig
import com.example.ai.ProviderType
import com.example.ui.components.FuturisticBottomBar
import com.example.ui.components.GlassCard
import com.example.ui.components.PriyaCoreStyle
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isListening by viewModel.isListening.collectAsState()
    val providers by viewModel.providers.collectAsState()
    val selectedCoreStyle by viewModel.selectedCoreStyle.collectAsState()
    val currentPitch by viewModel.voiceManager.speechPitch.collectAsState()
    val currentRate by viewModel.voiceManager.speechRate.collectAsState()
    val isElevenLabsVoiceEnabled by viewModel.isElevenLabsVoiceEnabled.collectAsState()
    val isFloatingActive by viewModel.isFloatingActive.collectAsState()
    val hasOverlayPermission = viewModel.hasOverlayPermission()
    val personaMode by viewModel.personaMode.collectAsState()
    val currentEmotion by viewModel.currentEmotion.collectAsState()
    val nakharaLevel by viewModel.nakharaLevel.collectAsState()
    val isPouting by viewModel.isPouting.collectAsState()
    val autoCallAnnouncerEnabled by viewModel.autoCallAnnouncerEnabled.collectAsState()
    val onlyHumanNeuralVoice by viewModel.onlyHumanNeuralVoice.collectAsState()

    // Sub-modal state
    var activeModal by remember { mutableStateOf<String?>(null) } // "voice", "orb", "api", "connectors", "permissions", "privacy"
    var confirmPrivacyAction by remember { mutableStateOf<String?>(null) }
    var selectedApiTab by remember { mutableStateOf("gemini") }
    var geminiKeyInput by remember { mutableStateOf("") }
    var openaiKeyInput by remember { mutableStateOf("") }
    var deepseekKeyInput by remember { mutableStateOf("") }
    var claudeKeyInput by remember { mutableStateOf("") }
    var groqKeyInput by remember { mutableStateOf("") }
    var testResultMsg by remember { mutableStateOf<String?>(null) }

    val selectedVoiceProfile by viewModel.selectedVoiceProfile.collectAsState()
    val allVoiceProfiles = viewModel.allVoiceProfiles
    val activeEngineName by viewModel.activeEngineName.collectAsState()
    val elevenLabsApiKey by viewModel.elevenLabsApiKey.collectAsState()
    val elevenLabsModelId by viewModel.elevenLabsModelId.collectAsState()
    val elevenLabsStability by viewModel.elevenLabsStability.collectAsState()
    val elevenLabsSimilarity by viewModel.elevenLabsSimilarity.collectAsState()

    var voiceApiKeyInput by remember { mutableStateOf(viewModel.elevenLabsApiKey.value) }
    var voiceModelInput by remember { mutableStateOf(viewModel.elevenLabsModelId.value) }
    var voiceStabilityInput by remember { mutableFloatStateOf(viewModel.elevenLabsStability.value) }
    var voiceSimilarityInput by remember { mutableFloatStateOf(viewModel.elevenLabsSimilarity.value) }
    var showVoiceApiKey by remember { mutableStateOf(false) }
    var voiceTestResultMsg by remember { mutableStateOf<String?>(null) }
    var isTestingVoice by remember { mutableStateOf(false) }

    val currentUser by viewModel.currentUser.collectAsState()
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var editCallingName by remember { mutableStateOf(currentUser?.callingName ?: "") }
    var editTitle by remember { mutableStateOf(currentUser?.title ?: "Boss") }

    // Camera Capture Launcher (returns Bitmap)
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.saveProfilePhotoBitmap(context, bitmap)
        }
    }

    // Camera Permission Launcher
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            cameraCaptureLauncher.launch(null)
        } else {
            viewModel.showToast("Camera permission required to capture photo")
        }
    }

    // Zero-Permission Android Photo Picker Launcher
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.saveProfilePhotoUri(context, uri)
        }
    }

    LaunchedEffect(currentUser) {
        editCallingName = currentUser?.callingName ?: ""
        editTitle = currentUser?.title ?: "Boss"
    }

    LaunchedEffect(elevenLabsApiKey, elevenLabsModelId, elevenLabsStability, elevenLabsSimilarity) {
        voiceApiKeyInput = elevenLabsApiKey
        voiceModelInput = elevenLabsModelId
        voiceStabilityInput = elevenLabsStability
        voiceSimilarityInput = elevenLabsSimilarity
    }

    LaunchedEffect(providers) {
        providers.find { it.type == ProviderType.GEMINI }?.let { geminiKeyInput = it.apiKey }
        providers.find { it.type == ProviderType.OPENAI }?.let { openaiKeyInput = it.apiKey }
        providers.find { it.type == ProviderType.DEEPSEEK }?.let { deepseekKeyInput = it.apiKey }
        providers.find { it.type == ProviderType.CLAUDE }?.let { claudeKeyInput = it.apiKey }
        providers.find { it.type == ProviderType.GROQ }?.let { groqKeyInput = it.apiKey }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // Living animated cyber ambient background canvas
        SettingsAmbientCanvas()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // ==========================================
                // TOP CYBERPUNK BANNER (Exact Screenshot 2)
                // ==========================================
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PRIYA",
                                color = Color(0xFFFF2D75),
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "Your Intelligent AI Assistant",
                                color = TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Settings",
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Customize your PRIYA experience",
                                color = TextSecondary,
                                fontSize = 12.5.sp
                            )
                        }

                        // Cyberpunk Anime Girl Portrait
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .border(
                                    2.dp,
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFFFF2D75), Color(0xFF9C27B0))
                                    ),
                                    RoundedCornerShape(24.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.priya_logo),
                                contentDescription = "Priya Logo Banner",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // ==========================================
                // 0. ANIMATIC FIREBASE USER PROFILE & CAMERA CARD
                // ==========================================
                item {
                    AnimaticUserProfileCard(
                        user = currentUser,
                        onCameraClick = { showPhotoSourceDialog = true },
                        onCustomizeClick = {
                            editCallingName = currentUser?.callingName ?: ""
                            editTitle = currentUser?.title ?: "Boss"
                            showEditProfileDialog = true
                        },
                        onSignOutClick = { viewModel.signOutUser() }
                    )
                }



                // ==========================================
                // 0.5. GF MODE & COMPANION PERSONA
                // ==========================================
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth().testTag("gf_mode_card")) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color(0xFF2E0824)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(personaMode.icon, fontSize = 20.sp)
                                    }
                                    Column {
                                        Text(
                                            text = "Companion Persona (${personaMode.title.substringBefore(" ")})",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = personaMode.description,
                                            color = Color(0xFFFF85A1),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }

                            // Mode Selector Pills
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.example.agent.PriyaPersonaMode.values().forEach { mode ->
                                    val isSelected = personaMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) Color(0xFFFF2D75) else Color(0xFF1E1020))
                                            .clickable { viewModel.setPersonaMode(mode) }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${mode.icon} ${mode.title.substringBefore(" ")}",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0x33FF2D75))

                            // 1. Live Emotion Mood Selector
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Priya Active Emotion Mood",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "${currentEmotion.emoji} ${currentEmotion.labelNp}",
                                        color = Color(currentEmotion.colorHex),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }

                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    items(com.example.agent.PriyaEmotionState.values()) { emo ->
                                        val isEmoSelected = currentEmotion == emo
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isEmoSelected) Color(emo.colorHex).copy(alpha = 0.35f) else Color(0xFF1E1020)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isEmoSelected) Color(emo.colorHex) else Color(0x33FF2D75),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .clickable { viewModel.setEmotion(emo) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(emo.emoji, fontSize = 12.sp)
                                                Text(
                                                    text = emo.labelNp.substringBefore(" "),
                                                    color = if (isEmoSelected) Color.White else TextSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isEmoSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0x33FF2D75))

                            // 2. Nakhara & Drama Intensity Level (1 to 5)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Warmth & Playfulness Level",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                    val levelDesc = when (nakharaLevel) {
                                        1 -> "1/5 Pure Caring (Recommended)"
                                        2 -> "2/5 Soft Warmth"
                                        3 -> "3/5 Balanced Affection"
                                        4 -> "4/5 Cheerful Teasing"
                                        else -> "5/5 Extra Playful"
                                    }
                                    Text(
                                        text = levelDesc,
                                        color = Color(0xFFFF85A1),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.5.sp
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    (1..5).forEach { lvl ->
                                        val isLvlSelected = nakharaLevel == lvl
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (isLvlSelected) Color(0xFFFF2D75) else Color(0xFF1E1020)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isLvlSelected) Color(0xFFFF85A1) else Color(0x33FF2D75),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { viewModel.setNakharaLevel(lvl) }
                                                .padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "L$lvl",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = if (isLvlSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0x33FF2D75))

                            // Auto Call Announcer Switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Auto Call Announcer",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "Announce incoming callers by name aloud in Nepali/Hindi",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = autoCallAnnouncerEnabled,
                                    onCheckedChange = { viewModel.toggleAutoCallAnnouncer(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFFFF2D75)
                                    )
                                )
                            }
                        }
                    }
                }

                // ==========================================
                // 0.7. Authorize This Mobile to PRIYA (7-Domain Dashboard)
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.PhonelinkLock,
                        iconBgColor = Color(0xFF00C853),
                        title = "Authorize This Mobile to PRIYA",
                        subtitle = "7-domain permission dashboard & Personal Voice Profile",
                        onClick = { viewModel.navigateTo(PriyaScreen.MOBILE_AUTH) }
                    )
                }

                // ==========================================
                // 0.8. PRIYA Developer Edition (VIP)
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Terminal,
                        iconBgColor = Color(0xFFFFB300),
                        title = "PRIYA Developer Edition (VIP)",
                        subtitle = "Dual-verified VIP access, Coding & GitHub studio, Dev Memory",
                        onClick = { viewModel.navigateTo(PriyaScreen.DEVELOPER_VIP) }
                    )
                }

                // ==========================================
                // 1. Voice & AI Models Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Settings,
                        iconBgColor = Color(0xFFFF2233),
                        title = "Voice & AI Models",
                        subtitle = "Manage assistant voice and AI models",
                        onClick = { activeModal = "voice" }
                    )
                }

                // ==========================================
                // 2. Orb Customization Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Palette,
                        iconBgColor = Color(0xFFFF3344),
                        title = "Orb Customization",
                        subtitle = "Change assistant orb color and size.",
                        onClick = { activeModal = "orb" }
                    )
                }

                // ==========================================
                // 3. API & Cloud Settings Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Cloud,
                        iconBgColor = Color(0xFFFF3344),
                        title = "API & Cloud Settings",
                        subtitle = "Configure all API keys and services",
                        onClick = { activeModal = "api" }
                    )
                }

                // ==========================================
                // 4. Connectors Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Hub,
                        iconBgColor = Color(0xFFFF3344),
                        title = "Connectors",
                        subtitle = "Connect PRIYA with apps and AI services",
                        onClick = { activeModal = "connectors" }
                    )
                }

                // ==========================================
                // 6. Cloud Sync (Firestore) Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Sync,
                        iconBgColor = Color(0xFFFF3344),
                        title = "Cloud Sync (Firestore)",
                        subtitle = if (currentUser != null) "Sync conversations & profile for ${currentUser?.email}" else "Paused • Running in Local Mode (Login disabled for now)",
                        onClick = {
                            if (currentUser != null) {
                                viewModel.syncCloudConversations()
                                viewModel.showToast("Syncing cloud conversations from Firestore...")
                            } else {
                                viewModel.showToast("Login & Cloud Sync are disabled for now. Everything saves locally.")
                            }
                        }
                    )
                }

                // ==========================================
                // 7. Memory & Knowledge Base Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Psychology,
                        iconBgColor = Color(0xFFFF3344),
                        title = "Memory & Knowledge",
                        subtitle = "Inspect, edit, or clear saved personal facts",
                        onClick = { viewModel.navigateTo(PriyaScreen.MEMORY) }
                    )
                }

                // ==========================================
                // 8. System Diagnostics Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Speed,
                        iconBgColor = Color(0xFFFF3344),
                        title = "System Diagnostics",
                        subtitle = "Real-time hardware telemetry, battery & AI status",
                        onClick = { viewModel.navigateTo(PriyaScreen.DEVICE_DASHBOARD) }
                    )
                }

                // ==========================================
                // 9. Privacy & Data Controls Card
                // ==========================================
                item {
                    SettingsItemCard(
                        icon = Icons.Default.Lock,
                        iconBgColor = Color(0xFFFF3344),
                        title = "Privacy & Data Controls",
                        subtitle = "Clear chat history, memories, API keys, or reset data",
                        onClick = { activeModal = "privacy" }
                    )
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            // Bottom Navigation Bar
            FuturisticBottomBar(
                currentScreen = PriyaScreen.SETTINGS,
                onHomeClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                onChatClick = {
                    viewModel.selectOrCreateConversation()
                    viewModel.navigateTo(PriyaScreen.CHAT)
                },
                onVoiceClick = { viewModel.navigateTo(PriyaScreen.LIVE_VOICE) },
                onTriggersClick = { viewModel.navigateTo(PriyaScreen.TRIGGERS) },
                onSettingsClick = { /* Already here */ },
                isListening = isListening
            )
        }
    }

    // ==========================================
    // MODAL DIALOGS
    // ==========================================
    when (activeModal) {
        "voice" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Psychology, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("Voice & AI Models Engine", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Section 1: Primary AI Model
                        item {
                            Text("🧠 Primary AI Model:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(modifier = Modifier.height(6.dp))

                            val aiOptions = listOf(
                                Triple("gemini_profile", "⚡ Gemini 4 Hydrogen (Firebase AI Logic)", "Zero-Key Cloud AI • Smart Multi-Step Agent"),
                                Triple("openai_profile", "🧠 OpenAI ChatGPT (GPT-4o)", "Deep Reasoning & High Intelligence"),
                                Triple("deepseek_profile", "🌊 DeepSeek AI (V3 / R1)", "Advanced Coding & Reasoning"),
                                Triple("claude_profile", "🔮 Anthropic Claude 3.5", "Nuanced Natural Conversation"),
                                Triple("groq_profile", "🚀 Groq Llama 3.3", "Ultra-Low Latency Inference"),
                                Triple("local_offline_profile", "🛡️ Priya Local Offline Core", "Always Active without Internet")
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                aiOptions.forEach { (id, name, desc) ->
                                    val isPrimary = providers.find { it.id == id }?.isPrimary == true
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isPrimary) Color(0xFF2E101D) else Color(0xFF181B26)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        border = CardDefaults.outlinedCardBorder().copy(
                                            brush = SolidColor(if (isPrimary) Color(0xFFFF2D75) else Color(0xFF262C3E))
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.setPrimaryProvider(id)
                                                viewModel.showToast("$name set as Primary AI!")
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                Text(desc, color = TextSecondary, fontSize = 10.sp)
                                            }
                                            if (isPrimary) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0xFFFF2D75))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("ACTIVE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Fallback AI Engine
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("🔄 Fallback AI Engine:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Instant fallback response when primary AI reaches quota or server latency:", color = TextSecondary, fontSize = 10.5.sp)
                            Spacer(modifier = Modifier.height(6.dp))

                            val fallbackOptions = listOf(
                                Pair("deepseek_profile", "🌊 DeepSeek (Recommended Backup)"),
                                Pair("openai_profile", "🧠 OpenAI ChatGPT"),
                                Pair("gemini_profile", "⚡ Google Gemini"),
                                Pair("local_offline_profile", "🛡️ Priya Offline Core")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                fallbackOptions.take(2).forEach { (id, name) ->
                                    val isFallback = providers.find { it.id == id }?.isFallback == true
                                    Button(
                                        onClick = {
                                            viewModel.setFallbackProvider(id)
                                            viewModel.showToast("$name set as Fallback AI!")
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFallback) Color(0xFF4A2500) else Color(0xFF1C2234)
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(name, color = if (isFallback) Color(0xFFFFB74D) else Color.White, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                fallbackOptions.drop(2).forEach { (id, name) ->
                                    val isFallback = providers.find { it.id == id }?.isFallback == true
                                    Button(
                                        onClick = {
                                            viewModel.setFallbackProvider(id)
                                            viewModel.showToast("$name set as Fallback AI!")
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFallback) Color(0xFF4A2500) else Color(0xFF1C2234)
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(name, color = if (isFallback) Color(0xFFFFB74D) else Color.White, fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Section 3: Premium Neural Female Voice Engine
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("🎙️ Premium Neural Female Voice Engine:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                            Text("Warm, expressive, human-grade conversational voice streaming.", color = TextSecondary, fontSize = 10.5.sp)
                            Spacer(modifier = Modifier.height(8.dp))

                            // Master Neural Switch Card
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = Color(0xFF142E1D)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = SolidColor(if (isElevenLabsVoiceEnabled) Color(0xFF00E676) else Color(0xFFFF4D8D))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isElevenLabsVoiceEnabled) "🌸 ElevenLabs Neural Voice ACTIVE" else "💖 Human Female Neural Voice ACTIVE (Priya Sardi-Soft)",
                                            color = if (isElevenLabsVoiceEnabled) Color(0xFF00E676) else Color(0xFFFF85B3),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (isElevenLabsVoiceEnabled) "Streaming custom voice via ${selectedVoiceProfile.name}"
                                            else "Zero-key soft natural girl voice (${selectedVoiceProfile.name}). Optional: toggle on for ElevenLabs key.",
                                            color = TextSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Switch(
                                        checked = isElevenLabsVoiceEnabled,
                                        onCheckedChange = { viewModel.toggleElevenLabs(it) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Color(0xFF00E676),
                                            uncheckedThumbColor = Color(0xFFFF85B3),
                                            uncheckedTrackColor = Color(0xFF2B1829)
                                        )
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Strictly Only Human Neural Voice Switch (Blocks Robotic Device TTS)
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1224)),
                                shape = RoundedCornerShape(12.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = SolidColor(if (onlyHumanNeuralVoice) Color(0xFFFF2D75) else Color(0xFF262C3E))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Only Human Neural Voice (No Robot TTS)",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (onlyHumanNeuralVoice) "Robotic Android TTS fallback is completely disabled."
                                            else "Allows offline robotic Android TTS fallback if cloud fails.",
                                            color = TextSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Switch(
                                        checked = onlyHumanNeuralVoice,
                                        onCheckedChange = { viewModel.toggleOnlyHumanNeuralVoice(it) },
                                        modifier = Modifier.testTag("only_human_voice_switch"),
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = Color(0xFFFF2D75),
                                            uncheckedThumbColor = TextTertiary,
                                            uncheckedTrackColor = CharcoalSurface
                                        )
                                    )
                                }
                            }
                        }

                        // Curated Female Voice Profiles
                        item {
                            Text("👑 Select Priya's Voice Identity:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Spacer(modifier = Modifier.height(6.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                allVoiceProfiles.forEach { profile ->
                                    val isSelected = selectedVoiceProfile.id == profile.id
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) Color(0xFF33091B) else Color(0xFF161824)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        border = CardDefaults.outlinedCardBorder().copy(
                                            brush = SolidColor(if (isSelected) Color(0xFFFF2D75) else Color(0xFF222636))
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.selectNeuralVoiceProfile(profile) }
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(profile.avatarEmoji, fontSize = 16.sp)
                                                    Column {
                                                        Text(profile.name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                        Text(profile.title, color = Color(0xFFFF4081), fontSize = 10.sp)
                                                    }
                                                }
                                                if (isSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color(0xFFFF2D75))
                                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("SELECTED", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(profile.description, color = TextSecondary, fontSize = 10.sp)

                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = { viewModel.previewVoiceProfile(profile) },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF24142E)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.weight(1f).height(32.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text("🔊 Preview Voice", color = Color(0xFFCE93D8), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                                }

                                                if (!isSelected) {
                                                    Button(
                                                        onClick = { viewModel.selectNeuralVoiceProfile(profile) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier.weight(1f).height(32.dp),
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                                    ) {
                                                        Text("Set as Voice", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ElevenLabs Account & Model Settings
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("🔑 Neural Engine Credentials (ElevenLabs):", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Spacer(modifier = Modifier.height(6.dp))

                            OutlinedTextField(
                                value = voiceApiKeyInput,
                                onValueChange = { voiceApiKeyInput = it },
                                placeholder = { Text("Enter ElevenLabs API Key (xi-...)", color = TextTertiary, fontSize = 11.sp) },
                                singleLine = true,
                                trailingIcon = {
                                    IconButton(onClick = { showVoiceApiKey = !showVoiceApiKey }) {
                                        Icon(
                                            imageVector = if (showVoiceApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle visibility",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFFFF2D75),
                                    unfocusedBorderColor = CharcoalBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Model Selection
                            Text("Model Quality & Latency:", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            val models = listOf(
                                "eleven_multilingual_v2" to "Multilingual v2 (Highest Quality)",
                                "eleven_turbo_v2_5" to "Turbo v2.5 (High Speed)",
                                "eleven_flash_v2_5" to "Flash v2.5 (Lowest Latency)"
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                models.forEach { (mId, mLabel) ->
                                    val isM = voiceModelInput == mId
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isM) Color(0xFFFF2D75) else Color(0xFF1E2232))
                                            .clickable { voiceModelInput = mId }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(mLabel.substringBefore(" ("), color = Color.White, fontSize = 10.sp, fontWeight = if (isM) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Action buttons: Save & Test
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.updateElevenLabsConfig(
                                            apiKey = voiceApiKeyInput.trim(),
                                            voiceId = selectedVoiceProfile.voiceId,
                                            modelId = voiceModelInput.trim(),
                                            enabled = true,
                                            stability = voiceStabilityInput,
                                            similarity = voiceSimilarityInput
                                        )
                                        viewModel.showToast("Neural Voice configuration saved!")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                    modifier = Modifier.weight(1f).height(38.dp)
                                ) {
                                    Text("SAVE KEY", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        isTestingVoice = true
                                        coroutineScope.launch {
                                            val res = viewModel.testElevenLabsVoice(
                                                voiceApiKeyInput.trim(),
                                                selectedVoiceProfile.voiceId,
                                                voiceModelInput.trim()
                                            )
                                            voiceTestResultMsg = res.second
                                            isTestingVoice = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                    modifier = Modifier.weight(1f).height(38.dp)
                                ) {
                                    Text(if (isTestingVoice) "TESTING..." else "TEST VOICE", color = Color.White, fontSize = 11.sp)
                                }
                            }

                            voiceTestResultMsg?.let { msg ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (msg.contains("Success", ignoreCase = true)) Color(0xFF10301B) else Color(0xFF33091B))
                                        .padding(8.dp)
                                ) {
                                    Text(msg, color = Color.White, fontSize = 10.5.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // ElevenLabs info card
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF141A28))
                                    .border(1.dp, Color(0xFF263248), RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("💡 ElevenLabs Free Plan (10,000 Chars/Month)", color = Color(0xFF64B5F6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "1. Sign up free at elevenlabs.io (No credit card required).\n2. Copy your API Key from Profile → API Keys.\n3. Paste above & tap SAVE to unleash Priya's ultra-realistic human voice.\n4. When offline or out of quota, Priya automatically speaks via Humanized Device Voice.",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }

                        // Section 4: Humanized Device Voice Fallback Controls
                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("📱 Device Voice Fallback (Offline Mode):", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            Spacer(modifier = Modifier.height(4.dp))

                            Text("Speaking Speed: ${String.format("%.2fx", currentRate)}", color = Color.White, fontSize = 11.sp)
                            Slider(
                                value = currentRate,
                                onValueChange = { viewModel.setVoiceRate(it) },
                                valueRange = 0.8f..1.3f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFFFF2233), activeTrackColor = Color(0xFFFF2233))
                            )

                            Button(
                                onClick = { viewModel.voiceManager.fallbackEngine.speak("Hello Boss! This is Priya's humanized offline device fallback voice.", selectedVoiceProfile, currentRate) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF212738)),
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text("🔊 TEST DEVICE FALLBACK", color = Color.White, fontSize = 10.5.sp)
                            }
                        }

                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0D251A))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    "🌐 Multi-Language Fluidity ACTIVE:\nPriya seamlessly speaks in sweet Hindi, natural Nepali, and fluent English with zero robotic stutter.",
                                    color = Color(0xFF69F0AE),
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Done", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        "orb" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("Orb Customization & Floating Screen", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Section 1: Floating Overlay Screen Orb
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF181C28)),
                                shape = RoundedCornerShape(16.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = SolidColor(if (isFloatingActive) Color(0xFF00FF66) else Color(0xFF262C3E))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "📱 Home Screen Floating Orb",
                                                color = Color.White,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "Display floating animated assistant orb across all screen contexts",
                                                color = TextSecondary,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                        Switch(
                                            checked = isFloatingActive,
                                            onCheckedChange = { viewModel.toggleFloatingGreenOrb(it) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = Color(0xFF00FF66)
                                            )
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    if (!hasOverlayPermission) {
                                        Button(
                                            onClick = {
                                                val intent = viewModel.getOverlaySettingsIntent()
                                                if (intent != null) context.startActivity(intent)
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                            modifier = Modifier.fillMaxWidth().height(36.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("⚠️ GRANT OVERLAY PERMISSION (Appear on Top)", color = Color.White, fontSize = 10.5.sp)
                                        }
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { viewModel.toggleFloatingGreenOrb(true) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF003816)),
                                                modifier = Modifier.weight(1f).height(36.dp),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("LAUNCH ORB", color = Color(0xFF00FF66), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.toggleFloatingGreenOrb(false) },
                                                modifier = Modifier.weight(1f).height(36.dp),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("CLOSE ORB", color = Color(0xFFFF5252), fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: 10 Core Visual Styles
                        item {
                            Text("🔮 10 Core Visual Styles:", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Select preferred animated visual theme:", color = TextSecondary, fontSize = 10.5.sp)
                            Spacer(modifier = Modifier.height(6.dp))

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PriyaCoreStyle.values().forEach { style ->
                                    val isSelected = selectedCoreStyle == style
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (isSelected) Color(0xFF2A1520) else Color(0xFF141722)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        border = CardDefaults.outlinedCardBorder().copy(
                                            brush = SolidColor(if (isSelected) Color(style.primaryColorHex) else Color(0xFF232838))
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.setCoreStyle(style)
                                                viewModel.showToast("${style.title} theme applied!")
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(style.primaryColorHex))
                                                )
                                                Column {
                                                    Text(style.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    Text(style.nepaliTitle, color = TextSecondary, fontSize = 10.sp)
                                                }
                                            }

                                            if (isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(style.primaryColorHex))
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                ) {
                                                    Text("ACTIVE", color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Done", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        "api" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Cloud, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("API & Cloud AI Providers", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Tabs row
                        item {
                            val tabs = listOf(
                                "gemini" to "⚡ Gemini",
                                "openai" to "🧠 ChatGPT",
                                "deepseek" to "🌊 DeepSeek",
                                "claude" to "🔮 Claude",
                                "groq" to "🚀 Groq"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                tabs.forEach { (tabId, label) ->
                                    val isTab = selectedApiTab == tabId
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isTab) Color(0xFFFF2D75) else Color(0xFF1E2232))
                                            .clickable {
                                                selectedApiTab = tabId
                                                testResultMsg = null
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(label, color = Color.White, fontSize = 9.5.sp, fontWeight = if (isTab) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                                    }
                                }
                            }
                        }

                        // Tab Content
                        item {
                            when (selectedApiTab) {
                                "gemini" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF0E2919))
                                                .border(1.dp, NeonGreen.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                                .padding(12.dp)
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = "⚡ Firebase AI Logic ACTIVE (No API Key Needed)",
                                                    color = NeonGreen,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Primary: gemini-4-hydrogen (Adaptive Low Thinking)\nFailover: gemini-3.5-flash-lite (Ultra-Fast)\nProtected automatically by Firebase App Check.",
                                                    color = Color(0xFFD0FFE2),
                                                    fontSize = 10.5.sp,
                                                    lineHeight = 15.sp
                                                )
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.setPrimaryProvider("gemini_profile")
                                                    viewModel.showToast("Gemini 4 Hydrogen activated as Primary AI!")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D4A26)),
                                                modifier = Modifier.weight(1f).testTag("activate_gemini_button")
                                            ) {
                                                Text("SET PRIMARY", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    testResultMsg = "Testing Gemini 4 Hydrogen..."
                                                    coroutineScope.launch {
                                                        val test = viewModel.testProviderConnection("gemini_profile")
                                                        testResultMsg = test.second
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                                modifier = Modifier.weight(1f).testTag("test_gemini_button")
                                            ) {
                                                Text("TEST CLOUD AI", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                "openai" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("OpenAI ChatGPT API Key (GPT-4o):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        OutlinedTextField(
                                            value = openaiKeyInput,
                                            onValueChange = { openaiKeyInput = it },
                                            placeholder = { Text("sk-proj-...", color = TextTertiary, fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFFFF2233),
                                                unfocusedBorderColor = CharcoalBorder,
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.updateProviderConfig(
                                                        id = "openai_profile",
                                                        apiKey = openaiKeyInput.trim(),
                                                        baseUrl = "https://api.openai.com/v1",
                                                        model = "gpt-4o-mini",
                                                        isEnabled = true,
                                                        isPrimary = false,
                                                        isFallback = true
                                                    )
                                                    viewModel.showToast("OpenAI API Key saved successfully!")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("SAVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val test = viewModel.testProviderConnection("openai_profile")
                                                        testResultMsg = test.second
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("TEST", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                "deepseek" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("DeepSeek API Key (V3 / R1):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        OutlinedTextField(
                                            value = deepseekKeyInput,
                                            onValueChange = { deepseekKeyInput = it },
                                            placeholder = { Text("sk-...", color = TextTertiary, fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFFFF2233),
                                                unfocusedBorderColor = CharcoalBorder,
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.updateProviderConfig(
                                                        id = "deepseek_profile",
                                                        apiKey = deepseekKeyInput.trim(),
                                                        baseUrl = "https://api.deepseek.com",
                                                        model = "deepseek-chat",
                                                        isEnabled = true,
                                                        isPrimary = false,
                                                        isFallback = true
                                                    )
                                                    viewModel.showToast("DeepSeek API Key saved successfully!")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("SAVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val test = viewModel.testProviderConnection("deepseek_profile")
                                                        testResultMsg = test.second
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("TEST", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                "claude" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Anthropic Claude API Key:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        OutlinedTextField(
                                            value = claudeKeyInput,
                                            onValueChange = { claudeKeyInput = it },
                                            placeholder = { Text("sk-ant-...", color = TextTertiary, fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFFFF2233),
                                                unfocusedBorderColor = CharcoalBorder,
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.updateProviderConfig(
                                                        id = "claude_profile",
                                                        apiKey = claudeKeyInput.trim(),
                                                        baseUrl = "https://api.anthropic.com/v1",
                                                        model = "claude-3-5-sonnet-20241022",
                                                        isEnabled = true,
                                                        isPrimary = false,
                                                        isFallback = false
                                                    )
                                                    viewModel.showToast("Claude API Key saved successfully!")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("SAVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val test = viewModel.testProviderConnection("claude_profile")
                                                        testResultMsg = test.second
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("TEST", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                "groq" -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Groq Ultra-Fast API Key (Llama 3.3):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        OutlinedTextField(
                                            value = groqKeyInput,
                                            onValueChange = { groqKeyInput = it },
                                            placeholder = { Text("gsk_...", color = TextTertiary, fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFFFF2233),
                                                unfocusedBorderColor = CharcoalBorder,
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.updateProviderConfig(
                                                        id = "groq_profile",
                                                        apiKey = groqKeyInput.trim(),
                                                        baseUrl = "https://api.groq.com/openai/v1",
                                                        model = "llama-3.3-70b-versatile",
                                                        isEnabled = true,
                                                        isPrimary = false,
                                                        isFallback = false
                                                    )
                                                    viewModel.showToast("Groq API Key saved successfully!")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("SAVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val test = viewModel.testProviderConnection("groq_profile")
                                                        testResultMsg = test.second
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2234)),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("TEST", color = Color.White, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!testResultMsg.isNullOrBlank()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1B202E))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = testResultMsg ?: "",
                                        color = if (testResultMsg?.contains("success", ignoreCase = true) == true) NeonGreen else Color(0xFFFFB74D),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Close", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        "connectors" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("Android App Connectors", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("Connected device applications controllable by hands-free voice commands:", color = TextSecondary, fontSize = 11.5.sp)
                        }

                        val appConnectors = listOf(
                            Triple("🎥 YouTube", "Direct Song Search & Play Intent", "com.google.android.youtube"),
                            Triple("💬 WhatsApp", "Hands-Free Voice Chat & Calling", "com.whatsapp"),
                            Triple("🎮 Game Launcher", "Launch Installed Mobile Games", "com.dts.freefireth"),
                            Triple("📞 Phone & Contacts", "Hands-Free Calling Automation", "com.android.dialer"),
                            Triple("📷 AI Camera Vision", "Realtime Multimodal Camera Eye", "com.android.camera"),
                            Triple("🗺️ Google Maps", "Realtime GPS Navigation & Route", "com.google.android.apps.maps"),
                            Triple("🎵 Spotify / Music", "Background High-Quality Music Stream", "com.spotify.music"),
                            Triple("🌐 Background Search", "Silent Realtime Fact Retrieval (1s)", "internal://search")
                        )

                        items(appConnectors.size) { idx ->
                            val (name, desc, pkg) = appConnectors[idx]
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF181C28)),
                                shape = RoundedCornerShape(12.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = SolidColor(Color(0xFF262C3E))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(desc, color = TextSecondary, fontSize = 10.sp)
                                    }

                                    Button(
                                        onClick = {
                                            if (pkg == "internal://search") {
                                                viewModel.handleVoiceCommand("search who is prime minister of nepal")
                                                viewModel.showToast("Background search active!")
                                            } else {
                                                val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                                                if (intent != null) {
                                                    context.startActivity(intent)
                                                } else {
                                                    viewModel.showToast("$name is not installed locally, web fallback active")
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF003816)),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("TEST LAUNCH", color = Color(0xFF00FF66), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Done", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        "permissions" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("Permissions Manager Hub", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                },
                text = {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Text("System runtime permissions required for J.A.R.V.I.S. automation features:", color = TextSecondary, fontSize = 11.sp)
                        }

                        val permsList = listOf(
                            Triple("🤖 Accessibility Service", "Full Phone Control (Tap, Scroll, Home, Back, Screen Read)", Settings.ACTION_ACCESSIBILITY_SETTINGS),
                            Triple("🪟 Display Over Other Apps", "Floating Orb on Home Screen & Game HUD", Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                            Triple("🎤 Microphone & Audio", "Continuous Live Voice Listening & Interruption", Settings.ACTION_APPLICATION_DETAILS_SETTINGS),
                            Triple("🔔 Notification Listener", "Daily 5 Companion Notifications & Call Alerts", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                            Triple("📷 Camera Vision", "Priya AI Multimodal Seeing Eye", Settings.ACTION_APPLICATION_DETAILS_SETTINGS),
                            Triple("📞 Phone Calls & Contacts", "Hands-Free Auto Answer & Calling", Settings.ACTION_APPLICATION_DETAILS_SETTINGS),
                            Triple("⚡ Battery Optimization", "Run 24/7 in Background without being killed", Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        )

                        items(permsList.size) { idx ->
                            val (title, desc, action) = permsList[idx]
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF181C28)),
                                shape = RoundedCornerShape(12.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = SolidColor(Color(0xFF262C3E))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(desc, color = TextSecondary, fontSize = 9.5.sp)
                                    }

                                    Button(
                                        onClick = {
                                            try {
                                                val intent = Intent(action).apply {
                                                    if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS || action == Settings.ACTION_MANAGE_OVERLAY_PERMISSION) {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                }
                                                context.startActivity(intent)
                                            } catch (e: Exception) {
                                                viewModel.showToast("Could not open device settings")
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("OPEN", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Done", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
        "privacy" -> {
            AlertDialog(
                onDismissRequest = { activeModal = null },
                containerColor = Color(0xFF13151F),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFF2D75))
                        Text("Privacy & Data Controls", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Manage your stored conversations, local memories, and encrypted API keys:",
                            color = TextSecondary,
                            fontSize = 11.5.sp
                        )

                        Button(
                            onClick = { confirmPrivacyAction = "chat" },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF231828)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🗑️ Clear All Chat History", color = Color.White, fontSize = 12.sp)
                        }

                        Button(
                            onClick = { confirmPrivacyAction = "memory" },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF231828)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🧠 Clear Saved Personal Memories", color = Color.White, fontSize = 12.sp)
                        }

                        Button(
                            onClick = { confirmPrivacyAction = "keys" },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF231828)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🔑 Delete Saved AI API Keys", color = Color(0xFFFFB74D), fontSize = 12.sp)
                        }

                        Button(
                            onClick = { confirmPrivacyAction = "reset" },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3E0E17)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("⚠️ Reset Local App Data", color = Color(0xFFFF5252), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeModal = null }) {
                        Text("Close", color = Color(0xFFFF2233), fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }

    confirmPrivacyAction?.let { action ->
        val (title, body) = when (action) {
            "chat" -> "Clear Chat History?" to "This deletes all local chat conversations and messages from this device."
            "memory" -> "Clear All Memories?" to "This deletes all personal facts saved in Priya's local memory database."
            "keys" -> "Delete API Keys?" to "This clears your custom saved OpenAI, DeepSeek, Claude, Groq, and ElevenLabs keys."
            else -> "Reset All Local Data?" to "This clears local chat history, memories, and preferences on this device."
        }
        AlertDialog(
            onDismissRequest = { confirmPrivacyAction = null },
            containerColor = Color(0xFF18121E),
            title = { Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text(body, color = TextSecondary, fontSize = 12.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        when (action) {
                            "chat" -> {
                                viewModel.clearAllChatHistory()
                                viewModel.showToast("All chat history cleared")
                            }
                            "memory" -> {
                                viewModel.clearAllMemories()
                                viewModel.showToast("All memories cleared")
                            }
                            "keys" -> {
                                viewModel.deleteAllApiKeys()
                                viewModel.showToast("Saved API keys cleared")
                            }
                            "reset" -> {
                                viewModel.resetPriyaApp()
                                viewModel.showToast("Local app data reset")
                            }
                        }
                        confirmPrivacyAction = null
                        activeModal = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF2233))
                ) {
                    Text("CONFIRM", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPrivacyAction = null }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }

    // ==========================================
    // PHOTO SOURCE SELECTION DIALOG (CAMERA / GALLERY)
    // ==========================================
    if (showPhotoSourceDialog) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            containerColor = Color(0xFF16131D),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = CrimsonBright)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Profile Photo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Capture a new photo with camera or choose from gallery to save directly to your Firebase Auth profile:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    // Option 1: Take Photo with Camera
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF22162B)),
                        shape = RoundedCornerShape(12.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(CrimsonBright.copy(alpha = 0.5f))
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showPhotoSourceDialog = false
                                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    cameraCaptureLauncher.launch(null)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(CrimsonDark),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("Take Photo with Camera", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text("Capture real-time photo with device camera", color = TextSecondary, fontSize = 10.5.sp)
                            }
                        }
                    }

                    // Option 2: Pick Visual Media from Gallery
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1F2C)),
                        shape = RoundedCornerShape(12.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(NeonCyan.copy(alpha = 0.5f))
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showPhotoSourceDialog = false
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0D2833)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text("Choose from Gallery", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text("Select from device photos zero-permission picker", color = TextSecondary, fontSize = 10.5.sp)
                            }
                        }
                    }

                    // Option 3: Remove custom photo (if exists)
                    if (currentUser?.photoUrl?.isNotBlank() == true) {
                        TextButton(
                            onClick = {
                                viewModel.removeProfilePhoto()
                                showPhotoSourceDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color.Red, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Custom Photo", color = Color.Red, fontSize = 11.5.sp)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPhotoSourceDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }

    // ==========================================
    // EDIT PROFILE & BOSS TITLE DIALOG
    // ==========================================
    if (showEditProfileDialog) {
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = Color(0xFF16131D),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = CrimsonBright)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("User Profile & Calling Title", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Customize how Priya addresses you in voice responses:",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    OutlinedTextField(
                        value = editCallingName,
                        onValueChange = { editCallingName = it },
                        label = { Text("Calling Name (e.g. Abishek, Boss)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title (e.g. Boss, Sir, भाई)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    val previewFull = com.example.data.security.UserNameHelper.getFullSalutation(editCallingName, editTitle)
                    val previewHindi = com.example.data.security.UserNameHelper.toHindiSalutation(editCallingName, editTitle)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(CharcoalElevated)
                            .padding(10.dp)
                    ) {
                        Column {
                            Text("PREVIEW VOICE SALUTATION:", color = CrimsonBright, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Text("English: \"$previewFull\"", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("हिंदी: \"नमस्ते $previewHindi!\"", color = Color(0xFFFFB2C9), fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateProfile(editCallingName, editTitle)
                        showEditProfileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright)
                ) {
                    Text("SAVE & SYNC")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
fun SettingsItemCard(
    icon: ImageVector,
    iconBgColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF11131B)),
        shape = RoundedCornerShape(20.dp),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = SolidColor(Color(0xFF1E2334))
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(iconBgColor, Color(0xFF990011))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = Color(0xFF8E95A5),
                        fontSize = 11.5.sp
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = "Navigate",
                tint = Color(0xFF555B6E),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Animated User Profile Card with interactive Camera Photo capture / selection
 */
@Composable
fun AnimaticUserProfileCard(
    user: com.example.data.security.PriyaUser?,
    onCameraClick: () -> Unit,
    onCustomizeClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "ProfileGlow")
    val borderAlpha by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "borderGlow"
    )

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = CrimsonBright.copy(alpha = borderAlpha)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar with Camera Overlay Badge
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clickable(onClick = onCameraClick),
                    contentAlignment = Alignment.BottomEnd
                ) {
                    // Profile Photo or Initials
                    if (!user?.photoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = user?.photoUrl,
                            contentDescription = "Firebase Profile Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .border(
                                    2.dp,
                                    Brush.linearGradient(
                                        listOf(CrimsonBright, NeonCyan)
                                    ),
                                    CircleShape
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(CrimsonDark)
                                .border(
                                    2.dp,
                                    Brush.linearGradient(
                                        listOf(CrimsonBright, NeonCyan)
                                    ),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (user?.name?.takeIf { it.isNotBlank() } ?: user?.callingName ?: "B").take(1).uppercase(),
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Interactive Camera Badge
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CrimsonBright)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = "Capture Profile Photo",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user?.name?.ifBlank { user.callingName } ?: "Boss",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(CrimsonBright.copy(alpha = 0.2f))
                                .border(1.dp, CrimsonBright, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = (user?.title ?: "BOSS").uppercase(),
                                color = CrimsonBright,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Text(
                        text = user?.email?.ifBlank { "Google Verified Account" } ?: "Not Signed In",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = NeonGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "FIREBASE AUTH & FIRESTORE ACTIVE",
                            color = NeonGreen,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // SALUTATION PREVIEW
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E1122))
                    .border(1.dp, CrimsonBright.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "PRIYA WILL CALL YOU:",
                            color = CrimsonBright,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = user?.callingSalutation ?: "Boss",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "हिंदी: \"${user?.hindiSalutation ?: "बॉस"}\"",
                            color = Color(0xFFFFB2C9),
                            fontSize = 11.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onCameraClick,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E1538)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, CrimsonBright.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PHOTO", fontSize = 10.sp, color = CrimsonBright, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = onCustomizeClick,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12242D)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("EDIT", fontSize = 10.sp, color = NeonCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Quick Sign Out Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onSignOutClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SIGN OUT ACCOUNT", color = Color(0xFFFF5252), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

/**
 * Living Animated Cyber Ambient Background for Settings
 */
@Composable
fun SettingsAmbientCanvas() {
    val transition = rememberInfiniteTransition(label = "SettingsAmbient")

    val pulseScale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(4500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particles"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Soft Crimson Nebula top-left
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x28FF0055), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.15f, h * 0.18f),
                radius = w * 0.65f * pulseScale
            )
        )

        // 2. Soft Cyber Cyan Nebula bottom-right
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x1C00E5FF), Color.Transparent),
                center = androidx.compose.ui.geometry.Offset(w * 0.85f, h * 0.65f),
                radius = w * 0.7f * pulseScale
            )
        )

        // 3. Subtle floating cyber dust
        for (i in 0 until 16) {
            val seedX = ((i * 123.7f) % 1f)
            val seedY = ((i * 87.1f) % 1f)
            val currentY = ((seedY - time + 1f) % 1f) * h
            val currentX = (seedX * w) + kotlin.math.sin((time * 6.28f + i).toDouble()).toFloat() * 12f
            val alpha = (0.2f + 0.5f * kotlin.math.sin((time * 6.28f * 2 + i).toDouble()).toFloat().coerceIn(0f, 1f))
            val color = if (i % 2 == 0) Color(0xFFFF2D75) else Color(0xFF00E5FF)

            drawCircle(
                color = color.copy(alpha = alpha * 0.6f),
                radius = 2.2f,
                center = androidx.compose.ui.geometry.Offset(currentX, currentY)
            )
        }
    }
}
