package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.MemoryEntity
import com.example.data.local.UserPreferenceEntity
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import kotlinx.coroutines.launch

enum class ContinuumDashboardTab(val label: String) {
    MEMORIES("Memories"),
    PREFERENCES("Preferences"),
    CONTEXT_INSPECTOR("Context Inspector"),
    AUDIT_EXPORT("Privacy & Export")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(viewModel: PriyaViewModel) {
    val coroutineScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    val memories by viewModel.allMemories.collectAsState()
    val preferences by viewModel.allPreferences.collectAsState()
    val auditLogs by viewModel.recentAuditLogs.collectAsState()
    val activeContext by viewModel.lastContinuumContext.collectAsState()

    var selectedTab by remember { mutableStateOf(ContinuumDashboardTab.MEMORIES) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    // Dialog States
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showAddPrefDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showPurgeConfirmDialog by remember { mutableStateOf(false) }
    var exportedJsonText by remember { mutableStateOf("") }

    // New Memory Inputs
    var newCategory by remember { mutableStateOf("Preferences") }
    var newTitle by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }

    // New Preference Inputs
    var newPrefKey by remember { mutableStateOf("") }
    var newPrefValue by remember { mutableStateOf("") }
    var newPrefCategory by remember { mutableStateOf("language") }

    val categories = listOf("All", "Preferences", "Projects", "Goals", "Important notes", "Favorites", "Routines", "Custom commands")

    val filteredMemories = memories.filter { mem ->
        (selectedCategory == "All" || mem.category.equals(selectedCategory, ignoreCase = true)) &&
                (searchQuery.isBlank() || mem.title.contains(searchQuery, ignoreCase = true) || mem.content.contains(searchQuery, ignoreCase = true))
    }

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "PRIYA CONTINUUM",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1B0A26))
                                    .border(1.dp, NeonPurple, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("LOCAL-FIRST", color = NeonPurple, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            "Persistent Intelligence & Context Engine",
                            color = NeonCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateTo(PriyaScreen.HOME) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (selectedTab == ContinuumDashboardTab.PREFERENCES) {
                            showAddPrefDialog = true
                        } else {
                            showAddMemoryDialog = true
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Add Item", tint = CrimsonBright)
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
                .padding(horizontal = 16.dp)
        ) {
            // Continuum Navigation Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ContinuumDashboardTab.values().forEach { tab ->
                    val isSelected = selectedTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) CrimsonPrimary else CharcoalSurface)
                            .border(1.dp, if (isSelected) CrimsonBright else CharcoalBorder, RoundedCornerShape(10.dp))
                            .clickable { selectedTab = tab }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (isSelected) Color.White else TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            when (selectedTab) {
                // =============================================================
                // TAB 1: MEMORIES
                // =============================================================
                ContinuumDashboardTab.MEMORIES -> {
                    // Privacy Shield Banner
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "LOCAL STORAGE • ZERO CLOUD SYNC",
                                color = NeonCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            "Continuum scores and retrieves approved memories to personalize conversation context with strict privacy guarantees.",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search indexed memories...", color = TextTertiary, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextTertiary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CrimsonBright,
                            unfocusedBorderColor = CharcoalBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Category Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            val isSel = selectedCategory == cat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) CrimsonPrimary else CharcoalSurface)
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(cat, color = if (isSel) Color.White else TextSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (filteredMemories.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No Memories Found", color = TextSecondary, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = { showAddMemoryDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                                ) {
                                    Text("+ ADD NEW MEMORY", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredMemories) { mem ->
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(CrimsonDark)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(mem.category, color = CrimsonBright, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(mem.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        }

                                        IconButton(onClick = { viewModel.deleteMemory(mem) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TextTertiary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(mem.content, color = TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Provenance: ${mem.provenance}", color = NeonCyan, fontSize = 10.sp)
                                        Text("Importance: ${(mem.importanceScore * 100).toInt()}%", color = NeonGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 2: USER PREFERENCES
                // =============================================================
                ContinuumDashboardTab.PREFERENCES -> {
                    Text("Configured User Preferences", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (preferences.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No explicit user preferences yet. Add one below or speak your preferences to PRIYA.", color = TextSecondary, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { showAddPrefDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                            ) {
                                Text("+ Add Preference", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(preferences) { pref ->
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pref.preferenceKey, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Value: ${pref.typedValue}", color = NeonCyan, fontSize = 12.sp)
                                            Text("Category: ${pref.category} • Source: ${pref.source}", color = TextSecondary, fontSize = 10.sp)
                                        }
                                        IconButton(onClick = { viewModel.deletePreference(pref.preferenceKey) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = CrimsonBright)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 3: CONTEXT INSPECTOR
                // =============================================================
                ContinuumDashboardTab.CONTEXT_INSPECTOR -> {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Live Continuum Context Budget", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("~${activeContext?.estimatedTokenUsage ?: 0} Tokens", color = NeonCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            Divider(color = CharcoalBorder, thickness = 1.dp)

                            Text("User Preferences Injected:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CharcoalDark)
                                    .padding(8.dp)
                            ) {
                                Text(activeContext?.userPreferencesText ?: "No active preferences loaded", color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }

                            Text("Retrieved Ranked Memories:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(CharcoalDark)
                                    .padding(8.dp)
                            ) {
                                Text(activeContext?.retrievedMemoriesText?.ifBlank { "Zero relevant memories needed for last query" } ?: "No query executed yet", color = TextPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }

                            if (activeContext?.summariesText?.isNotBlank() == true) {
                                Text("Conversation History Snapshot:", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CharcoalDark)
                                        .padding(8.dp)
                                ) {
                                    Text(activeContext?.summariesText.orEmpty(), color = NeonAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // TAB 4: AUDIT & EXPORT
                // =============================================================
                ContinuumDashboardTab.AUDIT_EXPORT -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    exportedJsonText = viewModel.exportContinuumJson()
                                    showExportDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = NeonPurple),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export JSON", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { showPurgeConfirmDialog = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Zeroize Purge", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Tamper-Proof Memory Audit Logs", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(auditLogs) { log ->
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("${log.actionType} • ${log.entityType}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Text(log.detailsRedacted, color = TextSecondary, fontSize = 11.sp)
                                    }
                                    Text("Verified", color = NeonGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Memory Dialog
    if (showAddMemoryDialog) {
        AlertDialog(
            onDismissRequest = { showAddMemoryDialog = false },
            title = { Text("Archive New Memory", color = TextPrimary, fontFamily = FontFamily.Monospace) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newCategory,
                        onValueChange = { newCategory = it },
                        label = { Text("Category (e.g. Preferences, Goals)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonBright, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Title / Key Concept") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonBright, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newContent,
                        onValueChange = { newContent = it },
                        label = { Text("Content / Details") },
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = CrimsonBright, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            viewModel.addMemory(newCategory, newTitle, newContent)
                            showAddMemoryDialog = false
                            newTitle = ""
                            newContent = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("SAVE TO MEMORY")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemoryDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
            containerColor = CharcoalDark
        )
    }

    // Add Preference Dialog
    if (showAddPrefDialog) {
        AlertDialog(
            onDismissRequest = { showAddPrefDialog = false },
            title = { Text("Add User Preference", color = TextPrimary, fontFamily = FontFamily.Monospace) },
            text = {
                Column {
                    OutlinedTextField(
                        value = newPrefCategory,
                        onValueChange = { newPrefCategory = it },
                        label = { Text("Category (language, response_style, theme)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPrefKey,
                        onValueChange = { newPrefKey = it },
                        label = { Text("Preference Key (e.g. primary_language)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPrefValue,
                        onValueChange = { newPrefValue = it },
                        label = { Text("Value (e.g. Nepali)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPrefKey.isNotBlank()) {
                            viewModel.addOrUpdatePreference(newPrefKey, newPrefValue, newPrefCategory)
                            showAddPrefDialog = false
                            newPrefKey = ""
                            newPrefValue = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                ) {
                    Text("SAVE PREFERENCE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPrefDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
            containerColor = CharcoalDark
        )
    }

    // Export Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exported Continuum JSON", color = TextPrimary) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CharcoalDark)
                        .padding(10.dp)
                ) {
                    Text(exportedJsonText, color = NeonGreen, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(exportedJsonText))
                        showExportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonPurple)
                ) {
                    Text("COPY TO CLIPBOARD")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Close", color = TextSecondary) }
            },
            containerColor = CharcoalCard
        )
    }

    // Purge Confirmation Dialog
    if (showPurgeConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirmDialog = false },
            title = { Text("Zeroize / Purge All Data?", color = CrimsonBright, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently wipe all local memories and user preferences. This action cannot be undone.", color = TextPrimary) },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            viewModel.purgeAllContinuumData()
                            showPurgeConfirmDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("PERMANENTLY PURGE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirmDialog = false }) { Text("Cancel", color = TextSecondary) }
            },
            containerColor = CharcoalCard
        )
    }
}
