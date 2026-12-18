package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import com.example.ui.viewmodel.PriyaViewModelFactory

class MainActivity : ComponentActivity() {

    private val viewModel: PriyaViewModel by viewModels {
        PriyaViewModelFactory(application as PriyaApplication)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.ai.configureAppCheck(this, intent)
        enableEdgeToEdge()

        // Turn off annoying system beep/click sound on all buttons and touch interactions
        window.decorView.isSoundEffectsEnabled = false

        handleIncomingIntent(intent)

        setContent {
            PriyaTheme {
                // Permissions Launcher
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { /* results handled silently or in diagnostics */ }

                LaunchedEffect(Unit) {
                    val permissionsNeeded = mutableListOf<String>()
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        permissionsNeeded.add(Manifest.permission.RECORD_AUDIO)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionsNeeded.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (permissionsNeeded.isNotEmpty()) {
                        permissionLauncher.launch(permissionsNeeded.toTypedArray())
                    }
                }

                PriyaAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? PriyaApplication)?.backgroundManager?.startIfEnabledFromForeground()
        viewModel.checkPendingGoogleSignIn()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // When user leaves Priya to go to Home or another app, keep the green quantum reactor spinning outside!
        if (viewModel.hasOverlayPermission() && (viewModel.isFloatingActive.value || viewModel.isBackgroundActive.value)) {
            try {
                val intent = Intent(this, com.example.background.FloatingAssistantService::class.java).apply {
                    action = com.example.background.FloatingAssistantService.ACTION_START_FLOATING
                }
                startService(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val shouldStartVoice = intent.getBooleanExtra(
            com.example.background.PriyaBackgroundService.EXTRA_START_VOICE, false
        ) || intent.action == com.example.background.PriyaBackgroundService.ACTION_TRIGGER_VOICE ||
            intent.getBooleanExtra(com.example.notifications.DailyNotificationManager.EXTRA_START_VOICE, false)

        if (shouldStartVoice) {
            viewModel.navigateTo(PriyaScreen.LIVE_VOICE)
            viewModel.startVoiceListening()
            return
        }

        if (intent.action == com.example.notifications.DailyNotificationManager.ACTION_DAILY_NOTIFICATION) {
            val shouldOpenChat = intent.getBooleanExtra(
                com.example.notifications.DailyNotificationManager.EXTRA_OPEN_CHAT, false
            )
            val title = intent.getStringExtra(com.example.notifications.DailyNotificationManager.EXTRA_NOTIFICATION_TITLE)
            if (title != null) {
                viewModel.showToast(title)
            }
            if (shouldOpenChat) {
                viewModel.navigateTo(PriyaScreen.CHAT)
            } else {
                viewModel.navigateTo(PriyaScreen.HOME)
            }
        }
    }
}

@Composable
fun PriyaAppContent(viewModel: PriyaViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()
    val systemNotification by viewModel.systemNotification.collectAsState()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsState()

    // Back handling: If on sub-screen, return to HOME if logged in, or stay on AUTH if not
    BackHandler(enabled = currentScreen != PriyaScreen.HOME && currentScreen != PriyaScreen.SPLASH && currentScreen != PriyaScreen.AUTH) {
        if (currentUser != null) {
            viewModel.navigateTo(PriyaScreen.HOME)
        } else {
            viewModel.navigateTo(PriyaScreen.AUTH)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // Screen Switcher with cinematic scale and fade
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = {
                (fadeIn(animationSpec = tween(450, easing = FastOutSlowInEasing)) +
                 scaleIn(initialScale = 0.93f, animationSpec = tween(450, easing = FastOutSlowInEasing))) togetherWith
                (fadeOut(animationSpec = tween(350, easing = FastOutLinearInEasing)) +
                 scaleOut(targetScale = 1.04f, animationSpec = tween(350, easing = FastOutLinearInEasing)))
            },
            label = "ScreenTransition"
        ) { screen ->
            when (screen) {
                PriyaScreen.SPLASH -> SplashScreen()
                PriyaScreen.AUTH -> AuthScreen(viewModel = viewModel)
                PriyaScreen.HOME -> HomeScreen(viewModel = viewModel)
                PriyaScreen.LIVE_VOICE -> LiveVoiceScreen(viewModel = viewModel)
                PriyaScreen.CHAT -> ChatScreen(viewModel = viewModel)
                PriyaScreen.TRIGGERS -> TriggersScreen(viewModel = viewModel)
                PriyaScreen.SETTINGS -> SettingsScreen(viewModel = viewModel)
                PriyaScreen.MEMORY -> MemoryScreen(viewModel = viewModel)
                PriyaScreen.PROJECT_BRAIN -> ProjectBrainScreen(viewModel = viewModel)
                PriyaScreen.PRODUCTIVITY -> ProductivityScreen(viewModel = viewModel)
                PriyaScreen.SEARCH_HUB -> SearchHubScreen(viewModel = viewModel)
                PriyaScreen.DEVICE_DASHBOARD -> DeviceDashboardScreen(viewModel = viewModel)
                PriyaScreen.CREATIVE_STUDIO -> CreativeStudioScreen(viewModel = viewModel)
                PriyaScreen.HANDSFREE_STUDIO -> HandsFreeScreen(viewModel = viewModel)
                PriyaScreen.ARCADE_GAMES -> ArcadeScreen(viewModel = viewModel)
                PriyaScreen.SCREEN_INTELLIGENCE -> ScreenIntelligenceScreen(viewModel = viewModel)
                PriyaScreen.MOBILE_AUTH -> MobileAuthorizationScreen(viewModel = viewModel)
                PriyaScreen.DEVELOPER_VIP -> DeveloperVipScreen(viewModel = viewModel)
            }
        }

        // Global High-Risk Action Confirmation Dialog (works across Voice, Chat, Home, and Screen Intelligence)
        pendingConfirmation?.let { pending ->
            AlertDialog(
                onDismissRequest = { viewModel.confirmPendingAction(false) },
                title = {
                    Text(
                        text = "PRIYA ASKS PERMISSION",
                        color = CrimsonBright,
                        fontSize = 15.sp,
                        fontFamily = FontFamily.Monospace
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Boss, म यो काम गरूँ त? (Should I proceed?)",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CharcoalDark)
                                .border(1.dp, CrimsonBorder, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Action: ${pending.tool.id}",
                                    color = NeonCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Details: ${pending.arguments}",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        Text(
                            text = "Tap Confirm or say 'Yes / गर Boss' to proceed.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmPendingAction(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                        modifier = Modifier.testTag("global_confirm_action_button")
                    ) {
                        Text("CONFIRM (गर Boss)", color = PureBlack, fontSize = 12.sp)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { viewModel.confirmPendingAction(false) },
                        modifier = Modifier.testTag("global_cancel_action_button")
                    ) {
                        Text("CANCEL (रद्द)", color = Color.Red, fontSize = 12.sp)
                    }
                },
                containerColor = CharcoalDark
            )
        }

        // System Notification Banner
        AnimatedVisibility(
            visible = systemNotification != null,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
        ) {
            systemNotification?.let { note ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(CharcoalDark.copy(alpha = 0.95f))
                        .border(1.dp, CrimsonBright, RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(16.dp))
                        Text(
                            text = note,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
