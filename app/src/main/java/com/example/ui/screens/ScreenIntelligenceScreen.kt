package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.PriyaAccessibilityService
import com.example.agent.TimelineStatus
import com.example.agent.WindowsCompanionProtocol
import com.example.ui.components.FuturisticBottomBar
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenIntelligenceScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val isAccessibilityActive by viewModel.isAccessibilityActive.collectAsState()
    val actionTimeline by viewModel.actionExecutor.actionTimeline.collectAsState()
    val isExecuting by viewModel.actionExecutor.isExecuting.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val pcState by WindowsCompanionProtocol.connectionState.collectAsState()
    val pcName by WindowsCompanionProtocol.pairedPcName.collectAsState()
    val pcIp by WindowsCompanionProtocol.pairedPcIp.collectAsState()

    var activeTab by remember { mutableStateOf("INSPECTOR") } // INSPECTOR, TIMELINE, PERMISSIONS, PC_CONTROL
    var latestSnapshot by remember { mutableStateOf(viewModel.actionExecutor.automationEngine.captureScreenSnapshot()) }
    val latestInsight by viewModel.latestScreenInsight.collectAsState()
    var showPairingDialog by remember { mutableStateOf(false) }
    var pcIpInput by remember { mutableStateOf("192.168.1.100") }
    var pcCodeInput by remember { mutableStateOf("884210") }

    BackHandler {
        viewModel.navigateTo(PriyaScreen.HOME)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .testTag("screen_intelligence_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // ==========================================
            // TOP HEADER
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "PRIYA 3.0 SCREEN INTELLIGENCE",
                            color = CrimsonBright,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isAccessibilityActive) NeonGreen else Color.Red)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAccessibilityActive) "Accessibility Service ONLINE" else "Accessibility Service OFF",
                                color = if (isAccessibilityActive) NeonGreen else TextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // Refresh Snapshot button
                IconButton(
                    onClick = {
                        latestSnapshot = viewModel.actionExecutor.automationEngine.captureScreenSnapshot()
                        viewModel.refreshScreenIntelligence(speakResult = false)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Snapshot", tint = NeonCyan)
                }
            }

            // Tab Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Pair("INSPECTOR", "🔍 Screen"),
                    Pair("TIMELINE", "⚡ Action Timeline"),
                    Pair("PERMISSIONS", "🛡️ Setup"),
                    Pair("PC_CONTROL", "💻 Windows PC")
                ).forEach { (id, label) ->
                    val isSelected = activeTab == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) CrimsonPrimary else CharcoalElevated)
                            .clickable { activeTab = id }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) Color.White else TextSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // ==========================================
            // CONTENT BY TAB
            // ==========================================
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    "INSPECTOR" -> {
                        // Action Buttons: Read Visible Screen, Summarize, Screenshot
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        viewModel.executeAgentCommand("read my screen")
                                        latestSnapshot = viewModel.actionExecutor.automationEngine.captureScreenSnapshot()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.3f).testTag("read_screen_button")
                                ) {
                                    Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("READ SCREEN", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = {
                                        viewModel.executeAgentCommand("summarize screen")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("SUMMARIZE", fontSize = 11.sp, color = NeonCyan)
                                }
                            }
                        }

                        // Screen Metadata Card
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("ACTIVE FOREGROUND APP:", color = TextTertiary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    Text(
                                        text = latestSnapshot.appDisplayName.ifBlank { latestSnapshot.packageName }.ifBlank { "None / Protected Window" },
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text("Nodes: ${latestSnapshot.nodes.size}", color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        Text("Interactive: ${latestSnapshot.interactiveButtons.size}", color = NeonCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        Text("Editable: ${latestSnapshot.editableFields.size}", color = Color(0xFFFFB2C9), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    Text(
                                        text = "Readability Confidence: ${(latestSnapshot.confidenceScore * 100).toInt()}%",
                                        color = if (latestSnapshot.confidenceScore >= 0.75f) NeonGreen else Color(0xFFFFD60A),
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }

                        // Visual Screen Intelligence Reasoning Card
                        if (latestInsight != null) {
                            item {
                                val insight = latestInsight!!
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    borderColor = NeonCyan
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("VISUAL SCREEN INTELLIGENCE:", color = NeonCyan, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                        Text(text = insight.whatIsHappening, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
                                        Text(text = "Step Context: ${insight.userIntentAndStep}", color = TextSecondary, fontSize = 11.sp)
                                        if (!insight.errorOrConfusion.isNullOrBlank()) {
                                            Text(text = "Detected Issue: ${insight.errorOrConfusion}", color = Color(0xFFFF6B81), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text(text = "Next Step: ${insight.recommendedNextStep}", color = NeonGreen, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        if (!insight.uncertaintyNote.isNullOrBlank()) {
                                            Text(text = "Uncertainty: ${insight.uncertaintyNote}", color = Color(0xFFFFD60A), fontSize = 10.5.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Extracted Texts list
                        item {
                            Text("EXTRACTED VISIBLE TEXTS (${latestSnapshot.visibleTexts.size}):", color = TextTertiary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }

                        if (latestSnapshot.visibleTexts.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CharcoalElevated)
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (isAccessibilityActive) "No text detected on screen (or screen is in canvas/protected mode)." else "Accessibility Service is OFF. Turn ON in Setup tab to inspect screens.",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            items(latestSnapshot.visibleTexts.take(30)) { text ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF161922))
                                        .border(0.6.dp, CharcoalBorder, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(text = text, color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    "TIMELINE" -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("ACTION EXECUTION AUDIT TIMELINE:", color = TextTertiary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Row {
                                    if (isExecuting) {
                                        TextButton(onClick = { viewModel.actionExecutor.cancelActiveExecution() }) {
                                            Text("STOP", color = Color.Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(onClick = { viewModel.actionExecutor.clearTimeline() }) {
                                        Text("CLEAR", color = TextTertiary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        if (actionTimeline.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CharcoalElevated)
                                        .padding(20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("No actions executed yet. Speak or type an agent command!", color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                        } else {
                            items(actionTimeline.reversed()) { event ->
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    borderColor = when (event.status) {
                                        TimelineStatus.VERIFIED -> NeonGreen
                                        TimelineStatus.FAILED -> Color.Red
                                        TimelineStatus.AWAITING_CONFIRMATION -> Color(0xFFFF9800)
                                        TimelineStatus.RUNNING -> NeonCyan
                                        else -> CharcoalBorder
                                    }
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "#${event.stepIndex} ${event.stepTitle}",
                                                color = Color.White,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(
                                                        when (event.status) {
                                                            TimelineStatus.VERIFIED -> NeonGreen.copy(alpha = 0.2f)
                                                            TimelineStatus.FAILED -> Color.Red.copy(alpha = 0.2f)
                                                            TimelineStatus.AWAITING_CONFIRMATION -> Color(0xFFFF9800).copy(alpha = 0.2f)
                                                            TimelineStatus.RUNNING -> NeonCyan.copy(alpha = 0.2f)
                                                            else -> CharcoalBorder
                                                        }
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = event.status.name,
                                                    color = when (event.status) {
                                                        TimelineStatus.VERIFIED -> NeonGreen
                                                        TimelineStatus.FAILED -> Color.Red
                                                        TimelineStatus.AWAITING_CONFIRMATION -> Color(0xFFFF9800)
                                                        TimelineStatus.RUNNING -> NeonCyan
                                                        else -> TextSecondary
                                                    },
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }

                                        Text(text = event.details, color = TextSecondary, fontSize = 11.5.sp)
                                        if (event.verificationOutcome != null) {
                                            Text(
                                                text = "Outcome: ${event.verificationOutcome}",
                                                color = if (event.status == TimelineStatus.VERIFIED) NeonGreen else Color(0xFFFFB2C9),
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "PERMISSIONS" -> {
                        item {
                            Text("ANDROID PERMISSIONS & SETUP CHECKLIST:", color = TextTertiary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }

                        // Accessibility Service
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("1. Accessibility Service", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Allows PRIYA to read visible screen nodes and tap buttons on your behalf.", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = {
                                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isAccessibilityActive) NeonGreen.copy(alpha = 0.2f) else CrimsonBright
                                        )
                                    ) {
                                        Text(if (isAccessibilityActive) "ENABLED ✓" else "ENABLE", fontSize = 10.sp, color = Color.White)
                                    }
                                }
                            }
                        }

                        // Display Overlay
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("2. Display Over Other Apps", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Allows PRIYA voice sphere and visual lens to float outside the app.", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated)
                                    ) {
                                        Text("SETTINGS", fontSize = 10.sp, color = NeonCyan)
                                    }
                                }
                            }
                        }

                        // Notification Listener
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("3. Notification Listener", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Required to announce incoming WhatsApp calls and read alerts.", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = {
                                            val intent = Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated)
                                    ) {
                                        Text("SETTINGS", fontSize = 10.sp, color = NeonCyan)
                                    }
                                }
                            }
                        }

                        // App Details
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("4. App Permissions & Battery", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("Microphone, camera, storage, and unrestricted battery optimization.", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = android.net.Uri.fromParts("package", context.packageName, null)
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated)
                                    ) {
                                        Text("DETAILS", fontSize = 10.sp, color = NeonCyan)
                                    }
                                }
                            }
                        }
                    }

                    "PC_CONTROL" -> {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("WINDOWS PC COMPANION", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (pcState == WindowsCompanionProtocol.ConnectionState.CONNECTED) NeonGreen.copy(alpha = 0.2f) else Color.Red.copy(alpha = 0.2f))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = pcState.name,
                                                color = if (pcState == WindowsCompanionProtocol.ConnectionState.CONNECTED) NeonGreen else Color.Red,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    if (pcState == WindowsCompanionProtocol.ConnectionState.CONNECTED) {
                                        Text("Connected to: ${pcName ?: "Windows PC"} ($pcIp)", color = NeonGreen, fontSize = 12.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { WindowsCompanionProtocol.executeCommand("lock") },
                                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("LOCK PC", fontSize = 11.sp)
                                            }
                                            Button(
                                                onClick = { WindowsCompanionProtocol.disconnectAndRevoke() },
                                                colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("DISCONNECT", fontSize = 11.sp, color = Color.Red)
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "Control your Windows PC over local WiFi with Priya. Open media, lock screen, or launch programs hands-free.",
                                            color = TextSecondary,
                                            fontSize = 12.sp
                                        )
                                        Button(
                                            onClick = { showPairingDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("PAIR WINDOWS PC", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("COMPANION PROTOCOL SPECIFICATION:", color = NeonCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = WindowsCompanionProtocol.getSetupInstructions(),
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Bar
            FuturisticBottomBar(
                currentScreen = PriyaScreen.SCREEN_INTELLIGENCE,
                onHomeClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                onChatClick = { viewModel.navigateTo(PriyaScreen.CHAT) },
                onVoiceClick = { viewModel.navigateTo(PriyaScreen.LIVE_VOICE) },
                onTriggersClick = { viewModel.navigateTo(PriyaScreen.TRIGGERS) },
                onSettingsClick = { viewModel.navigateTo(PriyaScreen.SETTINGS) },
                isListening = isListening
            )
        }

        // Confirmation dialog is handled globally in MainActivity PriyaAppContent

        // Pair PC Dialog
        if (showPairingDialog) {
            AlertDialog(
                onDismissRequest = { showPairingDialog = false },
                title = { Text("Pair Windows PC Companion", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = pcIpInput,
                            onValueChange = { pcIpInput = it },
                            label = { Text("PC Local IP (e.g. 192.168.1.100)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pcCodeInput,
                            onValueChange = { pcCodeInput = it },
                            label = { Text("6-Digit Pairing Code") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            WindowsCompanionProtocol.pairWithHost(pcIpInput, "My Windows PC", pcCodeInput)
                            showPairingDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonBright)
                    ) {
                        Text("PAIR")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPairingDialog = false }) {
                        Text("CANCEL", color = TextSecondary)
                    }
                },
                containerColor = CharcoalDark
            )
        }
    }
}
