package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HandsFreeScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val isAutoMicOnLaunch by viewModel.isAutoMicOnLaunch.collectAsState()
    val isContinuousMic by viewModel.isContinuousVoice.collectAsState()
    val isAccessibilityActive by viewModel.isAccessibilityActive.collectAsState()
    val isBackgroundActive by viewModel.isBackgroundActive.collectAsState()
    val isFloatingActive by viewModel.isFloatingActive.collectAsState()
    val isMusicPlaying by viewModel.isMusicPlaying.collectAsState()
    val currentTrack by viewModel.currentMusicTrack.collectAsState()
    val isWaveToWake by viewModel.isWaveToWakeEnabled.collectAsState()
    val isShakeToWake by viewModel.isShakeToWakeEnabled.collectAsState()
    val isCallAnnouncerEnabled by viewModel.isCallAnnouncerEnabled.collectAsState()

    val isSentryArmed by viewModel.isSentryArmed.collectAsState()
    val isArmingCountdown by viewModel.isArmingCountdown.collectAsState()
    val sentryCountdownSeconds by viewModel.sentryCountdownSeconds.collectAsState()
    val isIntruderTriggered by viewModel.isIntruderTriggered.collectAsState()

    val isClapFinderActive by viewModel.isClapFinderActive.collectAsState()
    val isLocatorAlertRinging by viewModel.isLocatorAlertRinging.collectAsState()

    val isVisionAnalyzing by viewModel.isVisionAnalyzing.collectAsState()
    val lastVisionResult by viewModel.lastVisionResult.collectAsState()

    val isPocketGuardArmed by viewModel.isPocketGuardArmed.collectAsState()
    val isChargerGuardArmed by viewModel.isChargerGuardArmed.collectAsState()
    val intruderLogs by viewModel.intruderLogs.collectAsState()
    val nepaliExpenses by viewModel.nepaliExpenses.collectAsState()
    val totalExpenseNpr by viewModel.totalExpenseNpr.collectAsState()
    val isHealthNudgeEnabled by viewModel.isHealthNudgeEnabled.collectAsState()
    val isWhisperMode by viewModel.isWhisperMode.collectAsState()

    var visionMode by remember { mutableStateOf("general") }
    var showIntruderDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var expenseTitleInput by remember { mutableStateOf("") }
    var expenseAmountInput by remember { mutableStateOf("") }
    var showMessengerDialog by remember { mutableStateOf(false) }
    var messengerRecipient by remember { mutableStateOf("") }
    var messengerMessage by remember { mutableStateOf("") }
    var showEmailDialog by remember { mutableStateOf(false) }
    var emailRecipient by remember { mutableStateOf("") }
    var emailSubject by remember { mutableStateOf("") }
    var emailBody by remember { mutableStateOf("") }
    var selectedRashi by remember { mutableStateOf("Aries") }

    val cameraVisionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            when (visionMode) {
                "currency" -> viewModel.readNepaliCurrency(bitmap)
                "homework" -> viewModel.solveHomework(bitmap)
                "price" -> viewModel.findProductPrice(bitmap)
                "translator" -> viewModel.translateDocument(bitmap)
                else -> viewModel.analyzeCameraVision(bitmap)
            }
        }
    }

    var contactPermissionGranted by remember {
        mutableStateOf(viewModel.permissionHelper.hasContactPermission())
    }
    var callPermissionGranted by remember {
        mutableStateOf(viewModel.permissionHelper.hasCallPermission())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        contactPermissionGranted = viewModel.permissionHelper.hasContactPermission()
        callPermissionGranted = viewModel.permissionHelper.hasCallPermission()
    }

    var showCallDialog by remember { mutableStateOf(false) }
    var callInput by remember { mutableStateOf("") }

    var showTapDialog by remember { mutableStateOf(false) }
    var tapInput by remember { mutableStateOf("") }

    val lastProtocol by viewModel.lastProtocolExecution.collectAsState()
    val isFlashlightOn by viewModel.isFlashlightOn.collectAsState()
    val isRedAlertActive by viewModel.isRedAlertActive.collectAsState()
    val isBatteryAnnouncerEnabled by viewModel.isBatteryAnnouncerEnabled.collectAsState()
    var telemetryData by remember { mutableStateOf(viewModel.jarvisProtocolManager.getTelemetry()) }
    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var whatsAppContactInput by remember { mutableStateOf("") }
    var whatsAppMsgInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "HANDS-FREE & ACCESSIBILITY",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Screen Vision, Auto-Tap, Calls & Music Control",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                        modifier = Modifier.testTag("handsfree_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.openAccessibilitySettings() }) {
                        Icon(Icons.Default.SettingsAccessibility, contentDescription = "Settings", tint = CrimsonBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CharcoalDark)
            )
        },
        containerColor = PureBlack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            // 1. Accessibility Service Status Banner
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isAccessibilityActive) Color(0xFF0F2615) else Color(0xFF261214)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(
                            if (isAccessibilityActive) NeonGreen else CrimsonBorder
                        )
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("accessibility_status_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (isAccessibilityActive) NeonGreen.copy(alpha = 0.2f) else CrimsonPrimary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isAccessibilityActive) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (isAccessibilityActive) NeonGreen else CrimsonBright,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isAccessibilityActive) "ACCESSIBILITY SERVICE: ACTIVE" else "ACCESSIBILITY SERVICE: DISABLED",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (isAccessibilityActive)
                                        "Priya is ready to inspect screen, tap elements, and scroll seamlessly."
                                    else
                                        "Accessibility permission is required for reading screen and performing voice taps.",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Button(
                            onClick = { viewModel.openAccessibilitySettings() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAccessibilityActive) Color(0xFF1E3A20) else CrimsonPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("open_accessibility_settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isAccessibilityActive) "MANAGE ACCESSIBILITY SETTINGS" else "ENABLE IN ANDROID SETTINGS",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // ==========================================
            // 100% ZERO-TOUCH HANDS-FREE SUITE
            // ==========================================
            item {
                Text(
                    text = "100% ZERO-TOUCH HANDS-FREE SUITE",
                    color = NeonGreen,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1C12)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(NeonGreen.copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("zero_touch_suite_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

                        // 1. Proximity Wave-to-Wake
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isWaveToWake) NeonGreen.copy(alpha = 0.2f) else CharcoalSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🖐️", fontSize = 18.sp)
                                }
                                Column {
                                    Text("Wave-to-Wake Gesture", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("Wave hand over proximity sensor to start listening without touching phone", color = TextSecondary, fontSize = 10.sp)
                                }
                            }
                            Switch(
                                checked = isWaveToWake,
                                onCheckedChange = { viewModel.toggleWaveToWake(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = NeonGreen
                                )
                            )
                        }

                        HorizontalDivider(color = NeonGreen.copy(alpha = 0.2f))

                        // 2. Shake-to-Wake
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isShakeToWake) Color(0xFF00E5FF).copy(alpha = 0.2f) else CharcoalSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("📳", fontSize = 18.sp)
                                }
                                Column {
                                    Text("Shake-to-Wake Gesture", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("Gently shake device twice to instantly wake Priya", color = TextSecondary, fontSize = 10.sp)
                                }
                            }
                            Switch(
                                checked = isShakeToWake,
                                onCheckedChange = { viewModel.toggleShakeToWake(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF00E5FF)
                                )
                            )
                        }

                        HorizontalDivider(color = NeonGreen.copy(alpha = 0.2f))

                        // 3. Hands-Free Incoming Call Announcer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (isCallAnnouncerEnabled) CrimsonBright.copy(alpha = 0.2f) else CharcoalSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("📞", fontSize = 18.sp)
                                }
                                Column {
                                    Text("Voice Call Announcer & Answer", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("Announces caller name and pick/decline hands-free by voice", color = TextSecondary, fontSize = 10.sp)
                                }
                            }
                            Switch(
                                checked = isCallAnnouncerEnabled,
                                onCheckedChange = { viewModel.toggleCallAnnouncer(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = CrimsonBright
                                )
                            )
                        }

                        HorizontalDivider(color = NeonGreen.copy(alpha = 0.2f))

                        // 4. Voice Screen Gestures Quick Guide
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CharcoalDark)
                                .border(1.dp, CharcoalBorder, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Voice Navigation & OS Commands:", color = NeonGreen, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("• 'Scroll Down' ➡️ Scroll screen down", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Scroll Up' ➡️ Scroll screen up", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Go Home' ➡️ Return to home screen", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Go Back' ➡️ Navigate back", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Recent Apps' ➡️ View active apps", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Answer Call' / 'Decline Call' ➡️ Manage calls", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("• 'Switch Orb' ➡️ Change visual theme", color = TextSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }



            // ==========================================
            // ULTRA MAX LEVEL 1: ANTI-THEFT AI PHONE SENTRY
            // ==========================================
            item {
                Text(
                    text = "🛡️ ANTI-THEFT AI SENTRY SHIELD",
                    color = if (isIntruderTriggered) CrimsonBright else Color(0xFFFF9800),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isIntruderTriggered) Color(0xFF330909) else if (isSentryArmed) Color(0xFF1E1405) else Color(0xFF131518)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(
                            if (isIntruderTriggered) CrimsonBright else if (isSentryArmed) Color(0xFFFF9800) else CharcoalBorder
                        )
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("sentry_guard_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isIntruderTriggered) CrimsonBright.copy(alpha = 0.25f)
                                        else if (isSentryArmed) Color(0xFFFF9800).copy(alpha = 0.25f)
                                        else CharcoalSurface
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (isIntruderTriggered) "🚨" else if (isSentryArmed) "🛡️" else "🔒", fontSize = 22.sp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isIntruderTriggered) "🚨 INTRUDER DETECTED! (DEVICE MOVED!)"
                                    else if (isArmingCountdown) "⏳ Arming Sentry in: ${sentryCountdownSeconds}s"
                                    else if (isSentryArmed) "🛡️ SENTRY GUARD: ARMED & WATCHING"
                                    else "SENTRY GUARD: STANDBY",
                                    color = if (isIntruderTriggered) CrimsonBright else if (isSentryArmed) Color(0xFFFF9800) else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (isSentryArmed) "Device is guarded. Any touch or movement triggers acoustic siren!"
                                    else "Place on table and arm sentry; any unauthorized movement triggers siren.",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isSentryArmed && !isArmingCountdown) {
                                Button(
                                    onClick = { viewModel.armSentry(5) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(42.dp)
                                ) {
                                    Text("🛡️ ARM SENTRY (5 SEC DELAY)", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.disarmSentry() },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(42.dp)
                                ) {
                                    Text("DISARM SENTRY", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFFF9800).copy(alpha = 0.2f))

                        // Pocket Pickpocket Guard
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🎒 Pocket Pickpocket Guard", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Acoustic alarm triggers when device is extracted from pocket or bag", color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = isPocketGuardArmed,
                                onCheckedChange = { viewModel.togglePocketGuard(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF9800))
                            )
                        }

                        // Charger Unplug Guard
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("⚡ Charger Disconnect Siren", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Triggers security siren if power cable is unplugged without authorization", color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = isChargerGuardArmed,
                                onCheckedChange = { viewModel.toggleChargerGuard(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFF9800))
                            )
                        }

                        // Anti-Theft Event Logs Button
                        Button(
                            onClick = { showIntruderDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D1619)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "📋 Anti-Theft Event Logs (${intruderLogs.size} Incidents Logged)",
                                color = CrimsonBright,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // ==========================================
            // ULTRA MAX LEVEL 2: CLAP TO FIND PHONE
            // ==========================================
            item {
                Text(
                    text = "👏 CLAP TO FIND PHONE",
                    color = Color(0xFF00E5FF),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isLocatorAlertRinging) Color(0xFF08282B) else Color(0xFF0C191E)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF00E5FF).copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("clap_finder_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isClapFinderActive) Color(0xFF00E5FF).copy(alpha = 0.2f) else CharcoalSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("👏", fontSize = 20.sp)
                                }
                                Column {
                                    Text("Clap or Whistle to Locate", color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("Clap twice to trigger strobe flashlight and acoustic locator beacon", color = TextSecondary, fontSize = 10.5.sp)
                                }
                            }
                            Switch(
                                checked = isClapFinderActive,
                                onCheckedChange = { viewModel.toggleClapFinder(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF00E5FF)
                                )
                            )
                        }

                        if (isLocatorAlertRinging) {
                            Button(
                                onClick = { viewModel.stopLocatorAlert() },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Text("STOP ALARM", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            // ==========================================
            // ULTRA MAX LEVEL 3: AI LIVE VISION STUDIO
            // ==========================================
            item {
                Text(
                    text = "👁️ AI LIVE VISION STUDIO",
                    color = Color(0xFFFF69B4),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E0E1B)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFF69B4).copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("ai_vision_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF69B4).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("📷", fontSize = 20.sp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Multimodal Live Eye", color = Color(0xFFFF69B4), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                Text("Point camera at objects, currency notes, math equations, or documents", color = TextSecondary, fontSize = 10.5.sp)
                            }
                        }

                        // 4 Specialized AI Camera Vision Mode Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    visionMode = "currency"
                                    cameraVisionLauncher.launch(null)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("💵 Currency Note Reader", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    visionMode = "homework"
                                    cameraVisionLauncher.launch(null)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("📐 Math & Homework Solver", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    visionMode = "price"
                                    cameraVisionLauncher.launch(null)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("🛍️ Live Price Finder", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    visionMode = "translator"
                                    cameraVisionLauncher.launch(null)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text("📄 Live Doc Translator", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = {
                                visionMode = "general"
                                cameraVisionLauncher.launch(null)
                            },
                            enabled = !isVisionAnalyzing,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF69B4)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            if (isVisionAnalyzing) {
                                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("ANALYZING SCENE...", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            } else {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("TAKE PHOTO & ANALYZE", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                        }

                        if (!lastVisionResult.isNullOrBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CharcoalDark)
                                    .border(1.dp, Color(0xFFFF69B4).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(10.dp)
                            ) {
                                Text("Vision Analysis Result:", color = Color(0xFFFF69B4), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(lastVisionResult ?: "", color = TextPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }



            // ==========================================
            // MODULE 3: NEPALI COMPANION, CALENDAR & KHATA
            // ==========================================
            item {
                Text(
                    text = "📅 LIFESTYLE, CALENDAR & EXPENSE KHATA",
                    color = Color(0xFF10B981),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0B2117)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF10B981).copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("nepali_companion_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981).copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🇳🇵", fontSize = 20.sp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Calendar, Horoscope & Daily Expense Khata", color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(viewModel.getTodayNepaliDate(), color = TextPrimary, fontSize = 10.5.sp)
                            }
                        }

                        // Rashifal selector
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Zodiac Sign:", color = TextSecondary, fontSize = 11.sp)
                            val rashiList = listOf("Aries", "Taurus", "Gemini", "Cancer", "Leo", "Virgo", "Libra", "Scorpio", "Sagittarius", "Capricorn", "Aquarius", "Pisces")
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(rashiList.size) { i ->
                                    val r = rashiList[i]
                                    val isSel = r == selectedRashi
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isSel) Color(0xFF10B981) else CharcoalSurface)
                                            .clickable {
                                                selectedRashi = r
                                                viewModel.getDailyRashifal(r)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(r, color = if (isSel) Color.Black else TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Expense Khata summary
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CharcoalDark).padding(10.dp)
                        ) {
                            Column {
                                Text("Total Monthly Expenses:", color = TextSecondary, fontSize = 10.sp)
                                Text("NPR ${totalExpenseNpr.toInt()}", color = Color(0xFF10B981), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { showExpenseDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("+ Add Expense", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Smart Health Nudge Switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("💧 Hydration & Eye-Rest Reminder", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Reminds you to drink water and take a 5-minute eye break during long sessions", color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = isHealthNudgeEnabled,
                                onCheckedChange = { viewModel.toggleHealthNudge(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF10B981))
                            )
                        }
                    }
                }
            }

            // ==========================================
            // MODULE 4: SMART COMMUNICATION & WHISPER MODE
            // ==========================================
            item {
                Text(
                    text = "🎙️ SMART COMMUNICATION & WHISPER MODE",
                    color = Color(0xFFF43F5E),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF260C14)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFF43F5E).copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("secret_agent_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF43F5E).copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🎙️", fontSize = 20.sp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Whisper Mode & Message Automation", color = Color(0xFFF43F5E), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("Quiet whisper responses, Messenger replies, and Email composer", color = TextSecondary, fontSize = 10.5.sp)
                            }
                        }

                        // Whisper Mode Switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🤫 Whisper Mode (Quiet Responses)", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Priya speaks softly when you whisper during quiet nighttime hours", color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = isWhisperMode,
                                onCheckedChange = { viewModel.toggleWhisperMode(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFF43F5E))
                            )
                        }

                        // Messenger and Email buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showMessengerDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0084FF)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("💬 Messenger Reply", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { showEmailDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93025)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("✉️ Email Automation", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // ==========================================
            // ULTRA MAX LEVEL 4: IRON MAN EXECUTIVE BRIEFINGS
            // ==========================================
            item {
                Text(
                    text = "🌅 EXECUTIVE BRIEFING PROTOCOLS",
                    color = Color(0xFFFFD700),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF241D08)),
                        shape = RoundedCornerShape(12.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFFD700).copy(alpha = 0.5f))
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.executeMorningBriefing() }
                            .padding(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🌅 Morning Briefing", color = Color(0xFFFFD700), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("Greeting, battery status, weather, and schedule overview", color = TextSecondary, fontSize = 10.sp)
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1626)),
                        shape = RoundedCornerShape(12.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF4A90E2).copy(alpha = 0.5f))
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.executeBedtimeBriefing() }
                            .padding(2.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("🌙 Bedtime Briefing", color = Color(0xFF4A90E2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("Night status, alarm check, and sleep wind-down", color = TextSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }

            // J.A.R.V.I.S. PROTOCOLS & HARDWARE TELEMETRY DECK
            item {
                Text(
                    text = "J.A.R.V.I.S. PROTOCOLS & TELEMETRY",
                    color = Color(0xFF00E5FF),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0A141D)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF00E5FF).copy(alpha = 0.6f))
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("jarvis_telemetry_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF00E5FF).copy(alpha = 0.15f))
                                        .border(1.dp, Color(0xFF00E5FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Speed,
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "J.A.R.V.I.S. CORE: ONLINE",
                                        color = Color(0xFF00E5FF),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "Live Hardware Telemetry & Automation Protocols",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    telemetryData = viewModel.jarvisProtocolManager.getTelemetry()
                                    viewModel.runJarvisProtocol(com.example.jarvis.JarvisProtocolType.STATUS_REPORT)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Telemetry",
                                    tint = Color(0xFF00E5FF)
                                )
                            }
                        }

                        // Telemetry Metrics Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1E2B)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("BATTERY", fontSize = 10.sp, color = TextSecondary, fontFamily = FontFamily.Monospace)
                                    Text(
                                        text = "${telemetryData.batteryPercent}%",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (telemetryData.batteryPercent <= 20) CrimsonBright else Color(0xFF00E5FF)
                                    )
                                    Text(
                                        text = if (telemetryData.isCharging) "⚡ Charging" else "${telemetryData.batteryTemperatureC}°C",
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1E2B)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("RAM AVAIL", fontSize = 10.sp, color = TextSecondary, fontFamily = FontFamily.Monospace)
                                    Text(
                                        text = "${(telemetryData.availableRamMb / 1024.0).let { "%.1f".format(it) }} GB",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF58A6FF)
                                    )
                                    Text(
                                        text = "${telemetryData.ramUsedPercent}% used",
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                }
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D1E2B)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("STORAGE", fontSize = 10.sp, color = TextSecondary, fontFamily = FontFamily.Monospace)
                                    Text(
                                        text = "${telemetryData.availableStorageGb} GB",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFE3B341)
                                    )
                                    Text(
                                        text = "of ${telemetryData.totalStorageGb} GB",
                                        fontSize = 10.sp,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        // J.A.R.V.I.S. Quick Protocols Grid
                        Text(
                            text = "PROTOCOL EXECUTION (One-Click Automated):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.runJarvisProtocol(com.example.jarvis.JarvisProtocolType.MORNING) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("🌅 Morning", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { viewModel.runJarvisProtocol(com.example.jarvis.JarvisProtocolType.GAMING) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("🎮 Gaming", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = { viewModel.runJarvisProtocol(com.example.jarvis.JarvisProtocolType.NIGHT_REST) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("🌙 Night", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.toggleFlashlight() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isFlashlightOn) Color(0xFFF59E0B) else Color(0xFF27272A)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (isFlashlightOn) "🔦 Torch: ON" else "🔦 Torch: OFF",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isFlashlightOn) Color.Black else TextPrimary
                                )
                            }

                            Button(
                                onClick = { showWhatsAppDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1.2f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("💬 WhatsApp Hands-Free", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Emergency Red Alert / SOS Button
                        Button(
                            onClick = {
                                if (isRedAlertActive) viewModel.disarmEmergencySos()
                                else viewModel.triggerEmergencySos()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRedAlertActive) Color(0xFFDC2626) else Color(0xFF7F1D1D)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isRedAlertActive) "🚨 DISARM RED ALERT" else "🚨 RED ALERT / SOS PROTOCOL",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        // Battery Voice Announcer Switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(20.dp))
                                Column {
                                    Text("Battery Voice Announcer", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    Text("Voice announcements when charger connects, unplugs, and at 100%/15%", fontSize = 10.sp, color = TextSecondary)
                                }
                            }
                            Switch(
                                checked = isBatteryAnnouncerEnabled,
                                onCheckedChange = { viewModel.toggleBatteryAnnouncer(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF00E5FF))
                            )
                        }

                        // Hands-Free Alarms & Quick Timers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.setVoiceAlarm(6, 0) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E3A8A)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("⏰ 6:00 AM Alarm", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { viewModel.setVoiceTimer(15 * 60) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text("⏳ 15 Min Timer", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Last Protocol Spoken Output Readout
                        lastProtocol?.let { exec ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF0F261F)),
                                shape = RoundedCornerShape(10.dp),
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = androidx.compose.ui.graphics.SolidColor(Color(0xFF10B981).copy(alpha = 0.5f))
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "${exec.protocol.emoji} ${exec.protocol.protocolNameEnglish} EXECUTED",
                                        color = Color(0xFF10B981),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = exec.spokenResponse,
                                        color = TextPrimary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. BACKGROUND STANDBY RUNTIME
            item {
                Text(
                    text = "BACKGROUND ASSISTANT RUNTIME",
                    color = Color(0xFF58A6FF),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isBackgroundActive) Color(0xFF0F1A2C) else CharcoalDark
                    ),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(
                            if (isBackgroundActive) Color(0xFF388BFD) else CharcoalBorder
                        )
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("background_active_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (isBackgroundActive) Color(0xFF1F6FEB).copy(alpha = 0.25f) else Color.DarkGray),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AllInclusive,
                                        contentDescription = null,
                                        tint = if (isBackgroundActive) Color(0xFF58A6FF) else Color.LightGray,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Background Standby Active",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isBackgroundActive)
                                            "Priya is active in background. Notification panel provides instant voice access."
                                        else
                                            "Disabled. When enabled, Priya stays standby even when app is minimized.",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Switch(
                                checked = isBackgroundActive,
                                onCheckedChange = { viewModel.toggleBackgroundAssistant(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF58A6FF),
                                    checkedTrackColor = Color(0xFF1F6FEB)
                                )
                            )
                        }

                        HorizontalDivider(color = CharcoalBorder)

                        // Notification quick actions info
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = Color(0xFF58A6FF), modifier = Modifier.size(16.dp))
                            Text(
                                text = "Notification Quick Actions: '🎤 Speak' and '👁️ Read Screen'",
                                color = TextPrimary,
                                fontSize = 11.sp
                            )
                        }

                        // Floating Overlay Bubble toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Floating Mic Bubble Overlay",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Display floating assistant orb over any active app",
                                    color = TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Switch(
                                checked = isFloatingActive,
                                onCheckedChange = { enable ->
                                    if (enable && !viewModel.hasOverlayPermission()) {
                                        val intent = viewModel.getOverlaySettingsIntent()
                                        if (intent != null) context.startActivity(intent)
                                    } else {
                                        viewModel.toggleFloatingBubble(enable)
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = CrimsonBright,
                                    checkedTrackColor = CrimsonDark
                                )
                            )
                        }

                        // Battery Optimization helper
                        Button(
                            onClick = {
                                val intent = viewModel.getBatteryOptimizationIntent()
                                if (intent != null) {
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        context.startActivity(viewModel.permissionHelper.createAppSettingsIntent())
                                    }
                                } else {
                                    context.startActivity(viewModel.permissionHelper.createAppSettingsIntent())
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A2638)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF58A6FF))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Battery Optimization Exemption (Prevent System Kill)",
                                color = Color(0xFF58A6FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 2. Auto-Mic on Open & Continuous Controls
            item {
                Text(
                    text = "VOICE AUTOMATION CONTROLS",
                    color = CrimsonBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalDark),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Mic on App Open",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Automatically start listening when app opens",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = isAutoMicOnLaunch,
                                onCheckedChange = { viewModel.setAutoMicOnLaunch(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = CrimsonBright, checkedTrackColor = CrimsonDark),
                                modifier = Modifier.testTag("auto_mic_switch")
                            )
                        }

                        HorizontalDivider(color = CharcoalBorder)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Continuous Listening (Auto-Rearm)",
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Automatically resume listening after Priya finishes speaking",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = isContinuousMic,
                                onCheckedChange = { viewModel.toggleContinuousVoice(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = CrimsonBright, checkedTrackColor = CrimsonDark),
                                modifier = Modifier.testTag("continuous_mic_switch")
                            )
                        }
                    }
                }
            }

            // 3. Permissions Hub (Contacts, Phone Call, Audio)
            item {
                Text(
                    text = "DEVICE PERMISSIONS",
                    color = CrimsonBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalDark),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PermissionRow(
                            title = "Contacts Permission",
                            subtitle = "Required for hands-free voice calling by name",
                            isGranted = contactPermissionGranted,
                            onGrantClick = {
                                permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                            }
                        )

                        HorizontalDivider(color = CharcoalBorder)

                        PermissionRow(
                            title = "Phone Calls Permission",
                            subtitle = "Required for direct voice dialer execution",
                            isGranted = callPermissionGranted,
                            onGrantClick = {
                                permissionLauncher.launch(arrayOf(Manifest.permission.CALL_PHONE))
                            }
                        )
                    }
                }
            }

            // 4. Hands-Free Action Testpad
            item {
                Text(
                    text = "HANDS-FREE QUICK TESTPAD",
                    color = CrimsonBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionTile(
                        icon = Icons.Default.Visibility,
                        title = "Read Screen",
                        nepali = "Read Screen",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.readCurrentScreen() }
                    )
                    ActionTile(
                        icon = Icons.Default.TouchApp,
                        title = "Tap Text",
                        nepali = "Tap Screen",
                        modifier = Modifier.weight(1f),
                        onClick = { showTapDialog = true }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionTile(
                        icon = Icons.Default.ArrowDownward,
                        title = "Scroll Down",
                        nepali = "Scroll Down",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.scrollScreen(true) }
                    )
                    ActionTile(
                        icon = Icons.Default.ArrowUpward,
                        title = "Scroll Up",
                        nepali = "Scroll Up",
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.scrollScreen(false) }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionTile(
                        icon = Icons.Default.Phone,
                        title = "Phone Call",
                        nepali = "Place Call",
                        modifier = Modifier.weight(1f),
                        onClick = { showCallDialog = true }
                    )
                    ActionTile(
                        icon = if (isMusicPlaying) Icons.Default.Stop else Icons.Default.MusicNote,
                        title = if (isMusicPlaying) "Stop Music" else "Play Music",
                        nepali = if (isMusicPlaying) "Stop Music" else "Play Music",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isMusicPlaying) viewModel.stopMusic()
                            else viewModel.playMusic("music")
                        }
                    )
                }
            }

            item {
                ActionTile(
                    icon = Icons.Default.SportsEsports,
                    title = "Browser Arcade Games",
                    nepali = "Launch Web Arcade Game",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { viewModel.navigateTo(PriyaScreen.ARCADE_GAMES) }
                )
            }

            // 5. Voice Commands Cheatsheet
            item {
                Text(
                    text = "NEPALI VOICE COMMANDS CHEATSHEET",
                    color = CrimsonBright,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CharcoalDark),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CommandTip("🚨 \"help me\" or \"emergency / SOS\"", "Triggers emergency acoustic siren, strobe flash, and emergency dispatch")
                        CommandTip("⏰ \"Set alarm for 6:00 AM tomorrow\"", "Automatically configures device system alarm")
                        CommandTip("⏳ \"Set a 20-minute timer\"", "Starts hands-free countdown timer")
                        CommandTip("🎵 \"Play songs on YouTube\"", "Finds and plays tracks directly on YouTube or Spotify")
                        CommandTip("📊 \"Status report\" or \"Phone status\"", "Audits battery, RAM usage, storage, and device thermals")
                        CommandTip("🌅 \"Morning protocol\" or \"Good morning\"", "Briefs weather, date, battery status, and schedule")
                        CommandTip("🎮 \"Gaming mode\" or \"Free Fire mode\"", "Boosts audio to 85% and launches gaming optimization")
                        CommandTip("🔦 \"Turn on torch\" or \"Flashlight off\"", "Toggles hardware camera flashlight on or off")
                        CommandTip("💬 \"Send WhatsApp message to Ram: Hello\"", "Dispatches WhatsApp message completely hands-free")
                        CommandTip("🔊 \"Volume up / down / mute\"", "Adjusts media playback stream volume")
                        CommandTip("📞 \"Call Ram\" or \"Dial 9800000000\"", "Places direct phone call to contact or number")
                        CommandTip("👁️ \"What is on screen\" or \"Read screen\"", "Reads on-screen text and summarizes accessibility content")
                        CommandTip("👆 \"Tap YouTube\" or \"Click Login\"", "Performs voice-directed tap gesture on named UI element")
                        CommandTip("📜 \"Scroll down\" or \"Scroll up\"", "Performs scroll gestures across active application")
                        CommandTip("🎵 \"Play music\" or \"Play lofi\"", "Streams lofi beats or requested song queries")
                        CommandTip("🚀 \"Open WhatsApp\" or \"Launch Free Fire\"", "Opens any installed application via voice")
                        CommandTip("🏠 \"Go home\" or \"Go back\"", "Navigates to home screen or returns back")
                    }
                }
            }
        }
    }

    // Call Dialog
    if (showCallDialog) {
        AlertDialog(
            onDismissRequest = { showCallDialog = false },
            title = { Text("MAKE PHONE CALL", fontFamily = FontFamily.Monospace) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter contact name (e.g. 'Ram', 'Mom') or phone number:")
                    OutlinedTextField(
                        value = callInput,
                        onValueChange = { callInput = it },
                        placeholder = { Text("Name or Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("call_input_field")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCallDialog = false
                        if (callInput.isNotBlank()) {
                            viewModel.makePhoneCall(callInput)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("CALL NOW")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCallDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }

    // Tap Dialog
    if (showTapDialog) {
        AlertDialog(
            onDismissRequest = { showTapDialog = false },
            title = { Text("TAP ON SCREEN ELEMENT", fontFamily = FontFamily.Monospace) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Type the text of button or element to tap:")
                    OutlinedTextField(
                        value = tapInput,
                        onValueChange = { tapInput = it },
                        placeholder = { Text("e.g. 'Submit', 'Next', 'Play'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("tap_input_field")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTapDialog = false
                        if (tapInput.isNotBlank()) {
                            viewModel.clickScreenElement(tapInput)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("TAP ELEMENT")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTapDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }

    // WhatsApp Direct Voice & Text Dialog
    if (showWhatsAppDialog) {
        AlertDialog(
            onDismissRequest = { showWhatsAppDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = Color(0xFF25D366))
                    Text("WHATSAPP HANDS-FREE", fontFamily = FontFamily.Monospace, fontSize = 14.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Contact Name or Phone Number:", fontSize = 12.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = whatsAppContactInput,
                        onValueChange = { whatsAppContactInput = it },
                        placeholder = { Text("e.g. 'Ram', 'Mom', '98xxxxxxxx'") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("whatsapp_contact_input")
                    )
                    Text("Message Content:", fontSize = 12.sp, color = TextSecondary)
                    OutlinedTextField(
                        value = whatsAppMsgInput,
                        onValueChange = { whatsAppMsgInput = it },
                        placeholder = { Text("e.g. 'Hello, reaching there in 10 minutes!'") },
                        modifier = Modifier.fillMaxWidth().testTag("whatsapp_msg_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWhatsAppDialog = false
                        if (whatsAppContactInput.isNotBlank()) {
                            viewModel.sendJarvisWhatsApp(whatsAppContactInput, whatsAppMsgInput)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                ) {
                    Text("SEND MESSAGE", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWhatsAppDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }

    // Intruder Logs Dialog
    if (showIntruderDialog) {
        AlertDialog(
            onDismissRequest = { showIntruderDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("🛡️", fontSize = 18.sp)
                    Text("ANTI-THEFT SECURITY LOGS", fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = CrimsonBright)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 350.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (intruderLogs.isEmpty()) {
                        Text("No unauthorized intrusion or theft detected. Device is fully secured!", color = TextSecondary, fontSize = 12.sp)
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(intruderLogs.size) { i ->
                                val log = intruderLogs[i]
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CharcoalSurface),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(log.reason, color = CrimsonBright, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        Text("Time: ${log.formattedTime}", color = TextSecondary, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showIntruderDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("CLOSE")
                }
            },
            containerColor = CharcoalDark
        )
    }



    // Nepali Expense Khata Quick Add Dialog
    if (showExpenseDialog) {
        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = {
                Text("💰 Daily Expense Khata (Add Expense)", color = Color(0xFF10B981), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = expenseTitleInput,
                        onValueChange = { expenseTitleInput = it },
                        placeholder = { Text("Title (e.g. Fuel, Snacks, Recharge)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = expenseAmountInput,
                        onValueChange = { expenseAmountInput = it },
                        placeholder = { Text("Amount (NPR)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = expenseAmountInput.toDoubleOrNull() ?: 0.0
                        if (expenseTitleInput.isNotBlank() && amt > 0) {
                            viewModel.addNepaliExpense(expenseTitleInput, amt)
                            expenseTitleInput = ""
                            expenseAmountInput = ""
                            showExpenseDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("SAVE EXPENSE", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExpenseDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }

    // Messenger Dialog
    if (showMessengerDialog) {
        AlertDialog(
            onDismissRequest = { showMessengerDialog = false },
            title = {
                Text("💬 Facebook Messenger Reply", color = Color(0xFF0084FF), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = messengerRecipient,
                        onValueChange = { messengerRecipient = it },
                        placeholder = { Text("Recipient Name / Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = messengerMessage,
                        onValueChange = { messengerMessage = it },
                        placeholder = { Text("Reply Message") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (messengerRecipient.isNotBlank() && messengerMessage.isNotBlank()) {
                            viewModel.sendJarvisMessenger(messengerRecipient, messengerMessage)
                            messengerRecipient = ""
                            messengerMessage = ""
                            showMessengerDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0084FF))
                ) {
                    Text("SEND MESSAGE", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMessengerDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }

    // Email Dialog
    if (showEmailDialog) {
        AlertDialog(
            onDismissRequest = { showEmailDialog = false },
            title = {
                Text("✉️ Email Automation", color = Color(0xFFD93025), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emailRecipient,
                        onValueChange = { emailRecipient = it },
                        placeholder = { Text("Email Address (recipient@example.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailSubject,
                        onValueChange = { emailSubject = it },
                        placeholder = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emailBody,
                        onValueChange = { emailBody = it },
                        placeholder = { Text("Message Body") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (emailRecipient.isNotBlank() && emailBody.isNotBlank()) {
                            viewModel.sendJarvisEmail(emailRecipient, emailSubject, emailBody)
                            emailRecipient = ""
                            emailSubject = ""
                            emailBody = ""
                            showEmailDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD93025))
                ) {
                    Text("COMPOSE & SEND", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmailDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    isGranted: Boolean,
    onGrantClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp)
        }
        if (isGranted) {
            Badge(containerColor = NeonGreen.copy(alpha = 0.2f), contentColor = NeonGreen) {
                Text("GRANTED", fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        } else {
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("GRANT", fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    title: String,
    nepali: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CharcoalDark),
        shape = RoundedCornerShape(12.dp),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(CharcoalBorder)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(CrimsonDark.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(nepali, color = TextSecondary, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CommandTip(command: String, explanation: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(command, color = CrimsonBright, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text(explanation, color = TextSecondary, fontSize = 11.sp)
    }
}
