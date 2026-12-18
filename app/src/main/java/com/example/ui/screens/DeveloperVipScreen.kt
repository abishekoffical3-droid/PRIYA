package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.config.DeveloperIdentityConfig
import com.example.developer.CodingLanguage
import com.example.developer.DeveloperNoteCategory
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperVipScreen(viewModel: PriyaViewModel) {
    val vipState by viewModel.developerVipState.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val backups by viewModel.codingBackups.collectAsState()
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0: VIP & Status, 1: Coding & GitHub, 2: History & Intel
    var pinInput by remember { mutableStateOf("") }

    // Coding assistant states
    var selectedLang by remember { mutableStateOf(CodingLanguage.KOTLIN) }
    var codingTaskMode by remember { mutableStateOf("Debug / Fix Error Log") }
    var codingPrompt by remember { mutableStateOf("") }
    var codeOrLogInput by remember { mutableStateOf("") }
    var oldVersionInput by remember { mutableStateOf("") }
    var githubSlugInput by remember { mutableStateOf("") }
    var codingOutput by remember { mutableStateOf("") }
    var diffOutput by remember { mutableStateOf("") }
    var isCodingBusy by remember { mutableStateOf(false) }

    // Add note / history dialog
    var showAddNoteDialog by remember { mutableStateOf(false) }
    var noteTitle by remember { mutableStateOf("") }
    var noteDetails by remember { mutableStateOf("") }
    var noteCategory by remember { mutableStateOf(DeveloperNoteCategory.DECISION) }
    var confirmWipeDevData by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshDeveloperVipState()
    }

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "PRIYA DEVELOPER EDITION",
                            color = Color(0xFFFFD60A),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = if (vipState.isVipModeActive) "VIP MODE ACTIVE • KARAN (${DeveloperIdentityConfig.OFFICIAL_PROFILE.company})"
                            else "Dual-Factor Authentication Gate",
                            color = if (vipState.isVipModeActive) NeonGreen else TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateTo(PriyaScreen.SETTINGS) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    if (vipState.isVipModeActive) {
                        IconButton(onClick = { viewModel.lockDeveloperVip() }) {
                            Icon(Icons.Default.Lock, contentDescription = "Lock VIP Session", tint = CrimsonBright)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureBlack)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            // VIP WELCOME BANNER WHEN ACTIVE
            AnimatedVisibility(visible = vipState.isVipModeActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF2B1C04), Color(0xFF3A0A22), Color(0xFF0A2430))
                            )
                        )
                        .border(1.5.dp, Color(0xFFFFD60A), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                        .testTag("developer_vip_welcome_banner")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "👑 ${vipState.vipWelcomeMessage}",
                            color = Color(0xFFFFE57F),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Official Creator: ${DeveloperIdentityConfig.OFFICIAL_PROFILE.name} • ${DeveloperIdentityConfig.OFFICIAL_PROFILE.position}, ${DeveloperIdentityConfig.OFFICIAL_PROFILE.company}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // TAB SELECTOR
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("VIP Status", "Coding & GitHub", "Dev Memory").forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF2A1806) else Color(0xFF141722))
                            .border(
                                1.dp,
                                if (selected) Color(0xFFFFD60A) else Color(0xFF262C3E),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { activeTab = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color(0xFFFFD60A) else TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (activeTab == 0) {
                    // DUAL-FACTOR SECURITY GATE & PRAISE THE LORD TRIGGER
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (vipState.isVipModeActive) NeonGreen else Color(0xFFFFD60A)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Developer Authentication & Anti-Spoof Gate",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    text = "• Google Account: ${currentUser?.email ?: "Not signed in"} (${if (vipState.isEmailVerifiedDeveloper) "Verified Creator" else "Standard/Guest"})\n" +
                                        "• Developer PIN: ${if (vipState.isPasscodeUnlocked) "Unlocked" else if (vipState.hasDeveloperPasscode) "Locked (Set)" else "Not configured yet"}\n" +
                                        "• Voice Profile: ${if (vipState.isVoiceProfileEnrolled) (if (vipState.isVoiceMatchedSession) "Matched" else "Enrolled (Verify voice)") else "Not enrolled"}",
                                    color = TextSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp
                                )

                                OutlinedTextField(
                                    value = pinInput,
                                    onValueChange = { pinInput = it },
                                    label = { Text(if (vipState.hasDeveloperPasscode) "Enter Developer PIN" else "Set New Developer PIN (4+ chars)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("developer_pin_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val (_, msg) = if (vipState.hasDeveloperPasscode && !vipState.isPasscodeUnlocked) {
                                                viewModel.verifyDeveloperPin(pinInput)
                                            } else {
                                                viewModel.setDeveloperPin(pinInput)
                                            }
                                            pinInput = ""
                                            viewModel.showToast(msg)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD60A)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("developer_pin_submit_button")
                                    ) {
                                        Text(
                                            text = if (vipState.hasDeveloperPasscode && !vipState.isPasscodeUnlocked) "UNLOCK WITH PIN" else "SAVE & VERIFY PIN",
                                            color = PureBlack,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Button(
                                        onClick = { viewModel.triggerPraiseTheLordVipCheck() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF281024)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("praise_the_lord_test_button")
                                    ) {
                                        Text(
                                            text = "TEST VIP TRIGGER",
                                            color = Color(0xFFFF85B3),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Developer Special Voice Mode", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Dedicated warm VIP voice greeting for KARAN", color = TextSecondary, fontSize = 10.5.sp)
                                    }
                                    Switch(
                                        checked = vipState.vipSpecialVoiceEnabled,
                                        onCheckedChange = { viewModel.setDeveloperVipVoice(it) }
                                    )
                                }
                            }
                        }
                    }

                    // APP BUILD, VERSION, ERROR & SYSTEM STATUS TELEMETRY
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "System Build & Diagnostics",
                                    color = NeonCyan,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "App ID: ${vipState.applicationId}\nVersion: ${vipState.appVersionName} (Build ${vipState.appVersionCode})\nDevice: ${vipState.deviceSummary}\nAI Core: ${if (viewModel.isCloudAiReady) "Firebase AI Logic Active" else "Local Fallback Active"}",
                                    color = TextPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 16.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { viewModel.navigateTo(PriyaScreen.MOBILE_AUTH) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF122634)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("OPEN MOBILE AUTHORIZATION & VOICE PROFILE", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // PRIVATE DIAGNOSTIC LOGS
                    item {
                        Text(
                            text = "PRIVATE DEVELOPER DIAGNOSTIC LOGS (${vipState.diagnosticLogs.size})",
                            color = TextTertiary,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    items(vipState.diagnosticLogs.take(10)) { log ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (log.isError) Color(0xFF260D12) else Color(0xFF101620))
                                .border(1.dp, if (log.isError) CrimsonBright.copy(alpha = 0.5f) else Color(0xFF23293A), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Column {
                                Text(
                                    text = "[${log.tag}] ${viewModel.developerVipManager.formatTimestamp(log.timestampMs)}",
                                    color = if (log.isError) CrimsonBright else NeonCyan,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(log.message, color = Color.White, fontSize = 11.5.sp)
                            }
                        }
                    }
                } else if (activeTab == 1) {
                    // CODING, DEBUGGING, GITHUB & DIFF WORKSPACE
                    item {
                        if (!vipState.isVipModeActive) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF2A0C14))
                                    .border(1.dp, CrimsonBright, RoundedCornerShape(14.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "Coding & Developer Command Center requires Developer VIP verification (tab 1: Creator Account or Developer PIN).",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Coding, Debug & APK Intelligence", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)

                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CodingLanguage.entries.forEach { lang ->
                                            val sel = selectedLang == lang
                                            FilterChip(
                                                selected = sel,
                                                onClick = { selectedLang = lang },
                                                label = { Text(lang.label, fontSize = 10.5.sp) }
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf("Debug / Fix Error Log", "Write / Generate", "Explain", "Review & Improve", "APK Build Help").forEach { mode ->
                                            FilterChip(
                                                selected = codingTaskMode == mode,
                                                onClick = { codingTaskMode = mode },
                                                label = { Text(mode, fontSize = 10.5.sp) }
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = codingPrompt,
                                        onValueChange = { codingPrompt = it },
                                        label = { Text("What do you want to build, fix, or analyze?") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 2
                                    )

                                    OutlinedTextField(
                                        value = codeOrLogInput,
                                        onValueChange = { codeOrLogInput = it },
                                        label = { Text("Paste Source Code or Error Log (auto-backed up before run)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 3
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    isCodingBusy = true
                                                    codingOutput = viewModel.developerCodingAssistant.analyzeCodeOrError(
                                                        language = selectedLang,
                                                        taskMode = codingTaskMode,
                                                        promptOrInstruction = codingPrompt,
                                                        codeOrLogInput = codeOrLogInput
                                                    )
                                                    isCodingBusy = false
                                                }
                                            },
                                            enabled = !isCodingBusy && (codingPrompt.isNotBlank() || codeOrLogInput.isNotBlank()),
                                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("coding_analyze_button")
                                        ) {
                                            Text(if (isCodingBusy) "ANALYZING..." else "BACKUP & ANALYZE", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Button(
                                            onClick = {
                                                val diff = viewModel.developerCodingAssistant.compareVersions(oldVersionInput, codeOrLogInput)
                                                diffOutput = "+${diff.addedLines} / -${diff.removedLines} (${diff.unchangedLines} same)\n\n${diff.unifiedDiffPreview}"
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF132A34)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("COMPARE VERSIONS", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    OutlinedTextField(
                                        value = oldVersionInput,
                                        onValueChange = { oldVersionInput = it },
                                        label = { Text("Optional: Older Version Code (for Diff comparison)") },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 2
                                    )

                                    if (diffOutput.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF0D141C))
                                                .padding(10.dp)
                                        ) {
                                            Text(diffOutput, color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }

                                    if (codingOutput.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF12121D))
                                                .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                                .padding(12.dp)
                                        ) {
                                            Text(codingOutput, color = Color.White, fontSize = 12.sp, lineHeight = 17.sp)
                                        }
                                    }

                                    HorizontalDivider(color = CharcoalElevated)

                                    Text("GitHub Repository Analyzer", color = NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedTextField(
                                            value = githubSlugInput,
                                            onValueChange = { githubSlugInput = it },
                                            label = { Text("owner/repo or GitHub URL") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    isCodingBusy = true
                                                    val (summary, analysis) = viewModel.developerCodingAssistant.inspectGithubRepository(githubSlugInput)
                                                    codingOutput = buildString {
                                                        if (summary != null) {
                                                            appendLine("📦 ${summary.fullName} (${summary.primaryLanguage} • ⭐ ${summary.stars})")
                                                            appendLine("Branch: ${summary.defaultBranch}")
                                                            appendLine(summary.rootEntries.joinToString(" | "))
                                                            appendLine()
                                                        }
                                                        append(analysis)
                                                    }
                                                    isCodingBusy = false
                                                }
                                            },
                                            enabled = !isCodingBusy && githubSlugInput.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1A3420))
                                        ) {
                                            Text("INSPECT", color = NeonGreen, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (vipState.isVipModeActive && backups.isNotEmpty()) {
                        item {
                            Text("SOURCE CODE BACKUP SNAPSHOTS (${backups.size})", color = TextTertiary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                        }
                        items(backups.take(5), key = { it.id }) { snap ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF12151E)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(snap.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text("${snap.languageId} • ${snap.code.lines().size} lines", color = TextSecondary, fontSize = 10.sp)
                                    }
                                    TextButton(onClick = {
                                        oldVersionInput = codeOrLogInput
                                        codeOrLogInput = snap.code
                                        viewModel.showToast("Backup restored into code editor!")
                                    }) {
                                        Text("RESTORE", color = NeonCyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // TAB 2: DEEPER DEVELOPER KNOWLEDGE, HISTORY & PRIVACY RESET
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("PRIYA Developer Memory & History", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text("Tracks project versions, architecture decisions, bugs fixed & preferences.", color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = { showAddNoteDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text("+ ADD NOTE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text("PRIYA PROJECT VERSION HISTORY", color = Color(0xFFFFD60A), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    items(vipState.projectHistory, key = { it.id }) { hist ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF141622)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${hist.version} — ${hist.title}", color = NeonCyan, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                Text(hist.changesSummary, color = Color.White, fontSize = 11.5.sp)
                            }
                        }
                    }

                    item {
                        Text("DECISIONS, BUG FIXES & PREFERENCES", color = Color(0xFFFF85B3), fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    items(vipState.knowledgeNotes, key = { it.id }) { note ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF151220)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("[${note.category.label}] ${note.title}", color = Color(0xFFFFB2C9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(note.details, color = Color.White, fontSize = 11.sp)
                                }
                                IconButton(onClick = { viewModel.deleteDeveloperNote(note.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete note", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    item {
                        OutlinedButton(
                            onClick = { confirmWipeDevData = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Erase Custom Developer Notes & Voice Profile", color = Color(0xFFFF5252), fontSize = 11.5.sp)
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showAddNoteDialog) {
        AlertDialog(
            onDismissRequest = { showAddNoteDialog = false },
            containerColor = CharcoalDark,
            title = { Text("Add Developer Memory", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DeveloperNoteCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = noteCategory == cat,
                                onClick = { noteCategory = cat },
                                label = { Text(cat.label, fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteTitle,
                        onValueChange = { noteTitle = it },
                        label = { Text("Title / Summary") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteDetails,
                        onValueChange = { noteDetails = it },
                        label = { Text("Details, Resolution, or Directive") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addDeveloperNote(noteCategory, noteTitle, noteDetails)
                        noteTitle = ""
                        noteDetails = ""
                        showAddNoteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("SAVE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddNoteDialog = false }) { Text("CANCEL", color = TextSecondary) }
            }
        )
    }

    if (confirmWipeDevData) {
        AlertDialog(
            onDismissRequest = { confirmWipeDevData = false },
            containerColor = CharcoalDark,
            title = { Text("Erase Custom Developer & Voice Data?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes all custom Developer Notes, PIN, diagnostic logs, and Voice Profile from this device. Official creator info (KARAN, AB DEV STUDIO) stays safely in app config.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearDeveloperCustomAndVoiceData()
                        confirmWipeDevData = false
                        viewModel.showToast("Custom Developer & Voice data erased.")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("ERASE", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipeDevData = false }) { Text("CANCEL", color = TextSecondary) }
            }
        )
    }
}
