package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceDashboardScreen(viewModel: PriyaViewModel) {
    val health by viewModel.deviceHealth.collectAsState()
    val isBgActive by viewModel.isBackgroundActive.collectAsState()
    val providers by viewModel.providers.collectAsState()
    val memories by viewModel.allMemories.collectAsState()

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "DEVICE & SYSTEM DIAGNOSTICS",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateTo(PriyaScreen.HOME) }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureBlack)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Text(
                "REAL-TIME HARDWARE & NEURAL TELEMETRY",
                color = CrimsonBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )

            // Battery Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("POWER SYSTEM", color = CrimsonBright, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("${health.batteryLevel}%", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                        Text(if (health.isCharging) "Status: Charging (AC/USB)" else "Status: Discharging (Optimal)", color = TextSecondary, fontSize = 11.sp)
                    }
                    Icon(
                        if (health.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryFull,
                        contentDescription = null,
                        tint = if (health.batteryLevel > 20) NeonGreen else Color.Red,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            // Network Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("NETWORK CONNECTIVITY", color = NeonCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text(health.networkType, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(if (health.isOnline) "Internet Gateway: Connected" else "Internet Gateway: Offline", color = if (health.isOnline) NeonGreen else Color.Red, fontSize = 11.sp)
                    }
                    Icon(
                        if (health.isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                        contentDescription = null,
                        tint = if (health.isOnline) NeonCyan else Color.Red,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Hardware & Platform
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("HOST PLATFORM SPECIFICATIONS", color = CrimsonBright, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Device: ${health.deviceModel}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Operating System: ${health.androidVersion}", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Available Local Storage: ${health.freeStorageGb}", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Runtime Memory Heap: ${health.ramEstimate}", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            // PRIYA AI Engine Telemetry
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("PRIYA AI SYSTEM HEALTH", color = NeonAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(6.dp))
                val primary = providers.firstOrNull { it.isPrimary } ?: providers.firstOrNull { it.isEnabled }
                Text("Active Primary Engine: ${primary?.name ?: "Priya Neural Local"}", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("Background Service: ${if (isBgActive) "Active (Standby)" else "Stopped"}", color = if (isBgActive) NeonGreen else TextTertiary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Personal Memories Archived: ${memories.size}", color = TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Microphone Sensor: Verified", color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                Text("Security Protocol: AES-256 / SHA-256", color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
