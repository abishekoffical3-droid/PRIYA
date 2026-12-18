package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.PriyaApplication
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchHubScreen(viewModel: PriyaViewModel) {
    val actionManager = remember { PriyaApplication.instance.actionManager }
    val installedApps by viewModel.installedApps.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedEngine by remember { mutableStateOf("ALL") }

    val engines = listOf("ALL", "GOOGLE", "YOUTUBE", "MAPS", "APPS")

    val matchedApps = remember(searchQuery, installedApps) {
        if (searchQuery.isBlank()) emptyList()
        else installedApps.filter { it.appName.contains(searchQuery, ignoreCase = true) }
    }

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "UNIFIED SEARCH HUB",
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
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search query, topic, or app name...", color = TextTertiary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CrimsonBright) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CrimsonBright,
                    unfocusedBorderColor = CrimsonBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Actions based on query
            if (searchQuery.isNotBlank()) {
                Text(
                    "EXTERNAL SEARCH ENGINES",
                    color = CrimsonBright,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { actionManager.searchGoogle(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Google", fontSize = 11.sp)
                    }
                    Button(
                        onClick = { actionManager.searchYouTube(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonDark),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("YouTube", fontSize = 11.sp, color = Color.White)
                    }
                    Button(
                        onClick = { actionManager.searchMaps(searchQuery) },
                        colors = ButtonDefaults.buttonColors(containerColor = CharcoalElevated),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Maps", fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Matched Installed Apps
                if (matchedApps.isNotEmpty()) {
                    Text(
                        "MATCHED INSTALLED APPLICATIONS",
                        color = NeonCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(matchedApps) { app ->
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { actionManager.launchAppByPackage(app.packageName) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(app.appName, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(app.packageName, color = TextTertiary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    Icon(Icons.Default.Launch, contentDescription = "Launch", tint = CrimsonBright, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Quick Services shortcuts
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "POPULAR COMMAND SHORTCUTS",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))

                actionManager.quickServices.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { service ->
                            GlassCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { actionManager.launchQuickService(service.id) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(service.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
