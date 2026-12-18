package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FuturisticBottomBar
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@Composable
fun TriggersScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val isContinuousVoice by viewModel.isContinuousVoice.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isWaveToWake by viewModel.isWaveToWakeEnabled.collectAsState()
    val isShakeToWake by viewModel.isShakeToWakeEnabled.collectAsState()
    val isCallAnnouncer by viewModel.isCallAnnouncerEnabled.collectAsState()

    val isBatteryAnnouncerEnabled by viewModel.jarvisBatteryAnnouncer.isVoiceAnnouncerEnabled.collectAsState()
    val chargingVoiceText by viewModel.jarvisBatteryAnnouncer.chargingVoiceText.collectAsState()
    val dischargingVoiceText by viewModel.jarvisBatteryAnnouncer.dischargingVoiceText.collectAsState()
    val fullChargeVoiceText by viewModel.jarvisBatteryAnnouncer.fullChargeVoiceText.collectAsState()
    val lowBatteryVoiceText by viewModel.jarvisBatteryAnnouncer.lowBatteryVoiceText.collectAsState()

    val pythonScriptOutput by viewModel.pythonScriptOutput.collectAsState()
    val isPythonRunning by viewModel.isPythonRunning.collectAsState()
    val pythonPresets = remember { com.example.automation.PythonAutomationEngine.PRESETS }
    var selectedPresetId by remember { mutableStateOf(pythonPresets.first().id) }
    var pythonCodeInput by remember { mutableStateOf(pythonPresets.first().script) }

    var triggersEnabled by remember { mutableStateOf(true) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingTriggerType by remember { mutableStateOf<String?>(null) }
    var customMessageInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // ==========================================
            // TOP BAR: <- My Triggers
            // ==========================================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                        modifier = Modifier.testTag("triggers_back_button")
                    ) {
                        Icon(
                            Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = "My Triggers",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Automation that works for you",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF131722))
                        .border(1.dp, Color(0xFF22283A), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = "Tips",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Scrollable Content
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Card 1: Enable Triggers
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF13141C)),
                        shape = RoundedCornerShape(20.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF33161C))
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("enable_triggers_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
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
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1E1015))
                                        .border(1.dp, CrimsonBright.copy(alpha = 0.5f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Enable Triggers",
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Allow PRIYA to automatically respond to your custom triggers.",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }

                            Switch(
                                checked = triggersEnabled,
                                onCheckedChange = { triggersEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = CrimsonBright,
                                    uncheckedThumbColor = TextTertiary,
                                    uncheckedTrackColor = CharcoalSurface
                                )
                            )
                        }
                    }
                }

                // ==========================================
                // SECTION: Python 3 Automation Engine Runner
                // ==========================================
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0E1713)),
                        shape = RoundedCornerShape(20.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF1E5E38))
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("python_automation_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF143822)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Code,
                                            contentDescription = "Python 3 Engine",
                                            tint = NeonGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "🐍 Python 3 Phone Automation",
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Run Python scripts controlling apps, browser & notifications",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }

                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(pythonPresets.size) { idx ->
                                    val preset = pythonPresets[idx]
                                    val isSel = selectedPresetId == preset.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSel) Color(0xFF1B4D2E) else Color(0xFF141C18))
                                            .border(1.dp, if (isSel) NeonGreen else Color(0xFF283A30), RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedPresetId = preset.id
                                                pythonCodeInput = preset.script
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = preset.title,
                                            color = if (isSel) NeonGreen else TextSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = pythonCodeInput,
                                onValueChange = { pythonCodeInput = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 110.dp, max = 200.dp)
                                    .testTag("python_script_input"),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    color = Color(0xFFE0FFE8),
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonGreen,
                                    unfocusedBorderColor = Color(0xFF2A4435),
                                    focusedContainerColor = Color(0xFF090E0B),
                                    unfocusedContainerColor = Color(0xFF090E0B)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Button(
                                onClick = { viewModel.runPythonAutomationScript(pythonCodeInput) },
                                enabled = !isPythonRunning && pythonCodeInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF145C2E)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("run_python_script_button")
                            ) {
                                if (isPythonRunning) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("RUNNING PYTHON...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("RUN PYTHON SCRIPT", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                            }

                            pythonScriptOutput?.let { out ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF080B0E))
                                        .border(1.dp, Color(0xFF24333F), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = out,
                                        color = Color(0xFFA7F3D0),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // ==========================================
                // SECTION: Smart Charging & Power Voice Triggers
                // ==========================================
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "⚡ Charging & Power Voice Triggers",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Voice announcements on charger connect and disconnect events",
                                color = TextSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        Switch(
                            checked = isBatteryAnnouncerEnabled,
                            onCheckedChange = { viewModel.jarvisBatteryAnnouncer.setAnnouncerEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF00E676),
                                uncheckedThumbColor = TextTertiary,
                                uncheckedTrackColor = CharcoalSurface
                            )
                        )
                    }
                }

                // Trigger 1: Charger Connected
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11141F)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF1E2838))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF003318)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Power,
                                        contentDescription = null,
                                        tint = Color(0xFF00E676),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🔌 Charger Connected Announcement",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "\"$chargingVoiceText\"",
                                        color = Color(0xFF90CAF9),
                                        fontSize = 11.5.sp,
                                        maxLines = 2
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.jarvisBatteryAnnouncer.testChargingAlert() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF004D25)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("🔊 TEST VOICE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        editingTriggerType = "charging"
                                        customMessageInput = chargingVoiceText
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("✏️ EDIT TEXT", color = Color(0xFF64B5F6), fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                // Trigger 2: Charger Disconnected
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11141F)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF1E2838))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3E1218)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PowerOff,
                                        contentDescription = null,
                                        tint = Color(0xFFFF5252),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🔋 Charger Disconnected Announcement",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "\"$dischargingVoiceText\"",
                                        color = Color(0xFFFFAB91),
                                        fontSize = 11.5.sp,
                                        maxLines = 2
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.jarvisBatteryAnnouncer.testDischargingAlert() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A1016)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("🔊 TEST VOICE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        editingTriggerType = "discharging"
                                        customMessageInput = dischargingVoiceText
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("✏️ EDIT TEXT", color = Color(0xFFFF8A80), fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                // Trigger 3: 100% Full Charge
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11141F)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF1E2838))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF00383D)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.BatteryChargingFull,
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "💯 Full Battery Alert (100% Charged)",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "\"$fullChargeVoiceText\"",
                                        color = Color(0xFF80DEEA),
                                        fontSize = 11.5.sp,
                                        maxLines = 2
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.jarvisBatteryAnnouncer.testFullChargeAlert() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF004D54)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("🔊 TEST VOICE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        editingTriggerType = "full_charge"
                                        customMessageInput = fullChargeVoiceText
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("✏️ EDIT TEXT", color = Color(0xFF4DD0E1), fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                // Trigger 4: Low Battery Warning (< 20%)
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11141F)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF1E2838))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3E2C00)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.BatteryAlert,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD54F),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "⚠️ Low Battery Warning Alert",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "\"$lowBatteryVoiceText\"",
                                        color = Color(0xFFFFE082),
                                        fontSize = 11.5.sp,
                                        maxLines = 2
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.jarvisBatteryAnnouncer.testLowBatteryAlert() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5D4200)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("🔊 TEST VOICE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = {
                                        editingTriggerType = "low_battery"
                                        customMessageInput = lowBatteryVoiceText
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f).height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("✏️ EDIT TEXT", color = Color(0xFFFFD54F), fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }

                // Section: System Permissions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "System Permissions",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1A1D27))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "Active",
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Permission Item 1: Battery Optimization
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF13141C)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF28181C))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF281015)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Battery Optimization",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "PRIYA needs to run in background",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        viewModel.showToast("Battery optimization settings opened")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Fix", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Permission Item 2: Notification Access
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF13141C)),
                        shape = RoundedCornerShape(16.dp),
                        border = CardDefaults.outlinedCardBorder().copy(
                            brush = SolidColor(Color(0xFF28181C))
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF281015)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Notifications,
                                        contentDescription = null,
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = "Notification Access",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Required for app-based triggers",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        viewModel.showToast("Notification settings opened")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("Fix", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Section: + Add New Trigger
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF0F1018))
                            .border(1.dp, CrimsonBright.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                            .clickable { showAddDialog = true }
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1E0E14))
                                    .border(1.5.dp, CrimsonBright, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Add",
                                    tint = CrimsonBright,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "Add New Trigger",
                                color = CrimsonBright,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Create a custom trigger for PRIYA",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(20.dp)) }
            }

            // Bottom Navigation Bar
            FuturisticBottomBar(
                currentScreen = PriyaScreen.TRIGGERS,
                onHomeClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                onChatClick = { viewModel.navigateTo(PriyaScreen.CHAT) },
                onVoiceClick = { viewModel.navigateTo(PriyaScreen.LIVE_VOICE) },
                onTriggersClick = { /* Already here */ },
                onSettingsClick = { viewModel.navigateTo(PriyaScreen.SETTINGS) },
                isListening = isListening
            )
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Color(0xFF161922),
            title = {
                Text("Create Custom Automation Trigger", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select a trigger condition:", color = TextSecondary, fontSize = 12.sp)
                    Button(
                        onClick = {
                            viewModel.toggleWaveToWake(true)
                            viewModel.showToast("Wave Trigger Active")
                            showAddDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222634)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("🖐️ Proximity Wave: Wake Priya", color = Color.White, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            viewModel.toggleShakeToWake(true)
                            viewModel.showToast("Shake Trigger Active")
                            showAddDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222634)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📳 Shake Device: Open Voice Assistant", color = Color.White, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            viewModel.toggleCallAnnouncer(true)
                            viewModel.showToast("Call Announcer Active")
                            showAddDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF222634)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📞 Incoming Call: Voice Announcer & Hands-Free Answer", color = Color.White, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Close", color = CrimsonBright)
                }
            }
        )
    }

    if (editingTriggerType != null) {
        val title = when (editingTriggerType) {
            "charging" -> "🔌 Charger Connected Voice"
            "discharging" -> "🔋 Charger Disconnected Voice"
            "full_charge" -> "💯 100% Full Battery Alert"
            "low_battery" -> "⚠️ Low Battery Alert"
            else -> "Custom Trigger Announcement"
        }

        AlertDialog(
            onDismissRequest = { editingTriggerType = null },
            containerColor = Color(0xFF161922),
            title = {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter custom announcement message to speak on this event:",
                        color = TextSecondary,
                        fontSize = 11.5.sp
                    )
                    OutlinedTextField(
                        value = customMessageInput,
                        onValueChange = { customMessageInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonBright,
                            unfocusedBorderColor = Color(0xFF2E3448),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customMessageInput.trim()
                        if (trimmed.isNotBlank()) {
                            when (editingTriggerType) {
                                "charging" -> viewModel.jarvisBatteryAnnouncer.setChargingVoiceText(trimmed)
                                "discharging" -> viewModel.jarvisBatteryAnnouncer.setDischargingVoiceText(trimmed)
                                "full_charge" -> viewModel.jarvisBatteryAnnouncer.setFullChargeVoiceText(trimmed)
                                "low_battery" -> viewModel.jarvisBatteryAnnouncer.setLowBatteryVoiceText(trimmed)
                            }
                            viewModel.showToast("Voice announcement saved!")
                        }
                        editingTriggerType = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))
                ) {
                    Text("SAVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTriggerType = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}
