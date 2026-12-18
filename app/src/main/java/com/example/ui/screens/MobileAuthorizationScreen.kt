package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.authorization.MobilePermissionDomain
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileAuthorizationScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authState by viewModel.mobileAuthState.collectAsState()
    val voiceStatus by viewModel.voiceProfileState.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    var showVoiceConsentDialog by remember { mutableStateOf(false) }
    var ownerLabelInput by remember { mutableStateOf(currentUser?.callingName?.ifBlank { "Boss" } ?: "Boss") }

    LaunchedEffect(Unit) {
        viewModel.refreshMobileAuthorization()
    }

    val runtimePermsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.refreshMobileAuthorization()
        viewModel.showToast("Mobile permissions refreshed!")
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.authorizeSafFolder(uri)
        }
    }

    val singlePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshMobileAuthorization()
    }

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "AUTHORIZE THIS MOBILE TO PRIYA",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${authState.grantedCount} / ${authState.totalCount} capabilities active",
                            color = NeonGreen,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.SETTINGS) },
                        modifier = Modifier.testTag("mobile_auth_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshMobileAuthorization() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh permissions", tint = NeonCyan)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureBlack)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. MASTER AUTHORIZATION TOGGLE CARD
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("master_mobile_auth_card"),
                    borderColor = if (authState.masterAuthorized) NeonGreen else CrimsonBright
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Authorize This Mobile to PRIYA",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (authState.masterAuthorized) {
                                        "User authorization ACTIVE — PRIYA runs within granted Android OS limits."
                                    } else {
                                        "Tap switch to authorize PRIYA & request missing runtime permissions."
                                    },
                                    color = if (authState.masterAuthorized) NeonGreen else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = authState.masterAuthorized,
                                onCheckedChange = { enabled ->
                                    viewModel.setMobileMasterAuthorized(enabled)
                                    if (enabled) {
                                        val missing = viewModel.mobileAuthorizationManager.getMissingRuntimePermissions()
                                        if (missing.isNotEmpty()) {
                                            runtimePermsLauncher.launch(missing)
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("master_mobile_auth_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PureBlack,
                                    checkedTrackColor = NeonGreen
                                )
                            )
                        }

                        LinearProgressIndicator(
                            progress = {
                                if (authState.totalCount == 0) 0f
                                else authState.grantedCount.toFloat() / authState.totalCount.toFloat()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = NeonGreen,
                            trackColor = CharcoalElevated
                        )

                        Button(
                            onClick = {
                                viewModel.setMobileMasterAuthorized(true)
                                val missing = viewModel.mobileAuthorizationManager.getMissingRuntimePermissions()
                                if (missing.isNotEmpty()) {
                                    runtimePermsLauncher.launch(missing)
                                } else {
                                    viewModel.showToast("All standard runtime permissions already granted!")
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("request_all_runtime_perms_button")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("GRANT ALL RUNTIME PERMISSIONS", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. HONEST ANDROID SECURITY BOUNDARY NOTICE
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1A1408))
                        .border(1.dp, NeonAmber.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(20.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "महत्त्वपूर्ण सुरक्षा जानकारी (Android Security Rule)",
                                color = NeonAmber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "एउटा Authorization बटन थिच्दैमा Android का सबै सुरक्षा प्रतिबन्ध हट्दैनन्। Notification Listener, Accessibility Service, र Folder Picker (Files) जस्ता काममा तपाईंको छुट्टै Android System अनुमति वा पुष्टि आवश्यक रहन्छ।",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // 3. 7-DOMAIN PERMISSION DASHBOARD ITEMS
            item {
                Text(
                    text = "PERMISSION DASHBOARD (7 CAPABILITIES)",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            items(authState.entries, key = { it.domain.id }) { entry ->
                val icon: ImageVector = when (entry.domain) {
                    MobilePermissionDomain.MICROPHONE -> Icons.Default.Mic
                    MobilePermissionDomain.CONTACTS -> Icons.Default.Contacts
                    MobilePermissionDomain.NOTIFICATIONS -> Icons.Default.Notifications
                    MobilePermissionDomain.CALENDAR -> Icons.Default.CalendarMonth
                    MobilePermissionDomain.FILES -> Icons.Default.FolderOpen
                    MobilePermissionDomain.ACCESSIBILITY -> Icons.Default.AccessibilityNew
                    MobilePermissionDomain.LOCATION -> Icons.Default.LocationOn
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF121520)),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = SolidColor(if (entry.isGranted) NeonGreen.copy(alpha = 0.55f) else Color(0xFF282E42))
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("perm_card_${entry.domain.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (entry.isGranted) Color(0xFF10331C) else Color(0xFF26121C)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = entry.domain.titleEn,
                                tint = if (entry.isGranted) NeonGreen else CrimsonBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = entry.domain.titleNp,
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = entry.domain.capabilityDescNp,
                                color = Color(0xFFFFB2C9),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = entry.statusDetail,
                                color = if (entry.isGranted) NeonGreen else TextSecondary,
                                fontSize = 10.sp
                            )
                        }

                        Button(
                            onClick = {
                                when (entry.domain) {
                                    MobilePermissionDomain.MICROPHONE ->
                                        singlePermLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                                    MobilePermissionDomain.CONTACTS ->
                                        singlePermLauncher.launch(android.Manifest.permission.READ_CONTACTS)
                                    MobilePermissionDomain.CALENDAR ->
                                        runtimePermsLauncher.launch(
                                            arrayOf(
                                                android.Manifest.permission.READ_CALENDAR,
                                                android.Manifest.permission.WRITE_CALENDAR
                                            )
                                        )
                                    MobilePermissionDomain.LOCATION ->
                                        singlePermLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                                    MobilePermissionDomain.NOTIFICATIONS -> {
                                        if (!viewModel.mobileAuthorizationManager.hasPostNotificationsPermission() &&
                                            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                                        ) {
                                            singlePermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.mobileAuthorizationManager.openNotificationListenerSettings()
                                        }
                                    }
                                    MobilePermissionDomain.ACCESSIBILITY ->
                                        viewModel.mobileAuthorizationManager.openAccessibilitySettings()
                                    MobilePermissionDomain.FILES -> {
                                        try {
                                            folderPickerLauncher.launch(null)
                                        } catch (_: Exception) {
                                            viewModel.showToast("Open Files picker failed on this device")
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (entry.isGranted) Color(0xFF133A22) else CrimsonPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("perm_btn_${entry.domain.id}")
                        ) {
                            Text(
                                text = entry.actionButtonLabel.uppercase(),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. PERSONAL VOICE RECOGNITION & ENROLLMENT CARD
            item {
                Spacer(modifier = Modifier.height(6.dp))
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("personal_voice_recognition_card"),
                    borderColor = NeonCyan.copy(alpha = 0.7f)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = NeonCyan)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Personal Voice Recognition (Voice Profile)",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = voiceStatus.statusMessage,
                                    color = if (voiceStatus.isEnrolled) NeonGreen else TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (!voiceStatus.hasConsent) {
                            Button(
                                onClick = { showVoiceConsentDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_consent_button")
                            ) {
                                Text("ENABLE WITH EXPLICIT CONSENT", color = PureBlack, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        } else {
                            OutlinedTextField(
                                value = ownerLabelInput,
                                onValueChange = { ownerLabelInput = it },
                                label = { Text("Primary User Name", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val (_, msg) = viewModel.enrollPersonalVoiceSample(ownerLabelInput)
                                            viewModel.showToast(msg)
                                        }
                                    },
                                    enabled = !voiceStatus.isRecordingSample,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("voice_enroll_sample_button")
                                ) {
                                    Text(
                                        if (voiceStatus.isRecordingSample) "RECORDING..." else "RECORD SAMPLE",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            val res = viewModel.verifyPersonalVoiceNow()
                                            viewModel.showToast(res.reason)
                                        }
                                    },
                                    enabled = voiceStatus.isEnrolled && !voiceStatus.isRecordingSample,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E2C3A)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("voice_verify_button")
                                ) {
                                    Text("VERIFY VOICE", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            AnimatedVisibility(visible = voiceStatus.isEnrolled) {
                                TextButton(
                                    onClick = {
                                        viewModel.deletePersonalVoiceProfile()
                                        viewModel.showToast("Voice profile deleted. Ready to re-register anytime.")
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("voice_delete_button")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Delete Voice Profile & Re-register", color = Color(0xFFFF5252), fontSize = 11.5.sp)
                                }
                            }
                        }

                        Text(
                            text = "Note: Voice Recognition alone is NEVER used as the sole lock for sensitive Developer or Account rights (anti-spoofing protection).",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showVoiceConsentDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceConsentDialog = false },
            containerColor = CharcoalDark,
            title = {
                Text("Voice Enrollment Consent", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Text(
                    "PRIYA will capture short microphone samples to store an encrypted local acoustic signature of your voice on this device so it recognizes you as the primary user.\n\nYou can delete and re-register your Voice Profile anytime. Voice matching will never replace strong authentication for Developer VIP mode.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.grantPersonalVoiceConsent()
                        showVoiceConsentDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                    modifier = Modifier.testTag("confirm_voice_consent_button")
                ) {
                    Text("I CONSENT", color = PureBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceConsentDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }
}
