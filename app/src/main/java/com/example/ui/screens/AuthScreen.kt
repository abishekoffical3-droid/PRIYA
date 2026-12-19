package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.core.content.ContextCompat
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.components.GlassCard
import com.example.ui.components.PriyaAiCore
import com.example.ui.components.PriyaAiState
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AuthScreen(viewModel: PriyaViewModel) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val isAuthLoading by viewModel.isAuthLoading.collectAsState()
    val googleAuthError by viewModel.googleAuthError.collectAsState()
    val isCelebrationActive by viewModel.isLoginCelebrationActive.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val authGreetingText by viewModel.authGreetingText.collectAsState()
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }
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

    // Smooth Entrance Animatable + Auto-Welcome Voice Greeting when reaching Login Screen
    val contentAlpha = remember { Animatable(0f) }
    val contentScale = remember { Animatable(0.9f) }

    LaunchedEffect(Unit) {
        contentAlpha.animateTo(1f, animationSpec = tween(700, easing = FastOutSlowInEasing))
        contentScale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow))
        viewModel.playLoginScreenWelcomeGreeting(forceReplay = false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // 1. DYNAMIC CYBER AMBIENT MOTION BACKGROUND
        AnimaticCyberBackground()

        // 2. MAIN SCROLLABLE CONTENT
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 18.dp)
                .scale(contentScale.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // TOP STATUS CHIP: Futuristic Glowing Badge
            AnimaticHudBadge()

            Spacer(modifier = Modifier.height(2.dp))

            // ==========================================
            // PRIYA HOLOGRAPHIC HEART-CORE CENTERPIECE
            // ==========================================
            Box(
                modifier = Modifier
                    .size(226.dp),
                contentAlignment = Alignment.Center
            ) {
                // Orbital Cyber Gyroscope Rings
                AnimaticCyberGyroscope()

                // Priya AI Living Core (reacts live to speaking state)
                PriyaAiCore(
                    state = when {
                        isCelebrationActive -> PriyaAiState.EXECUTING
                        isAuthLoading -> PriyaAiState.THINKING
                        isSpeaking || currentUser != null -> PriyaAiState.SPEAKING
                        else -> PriyaAiState.IDLE
                    },
                    coreSize = 158.dp
                )
            }

            // Real-Time Animated Soundwave Equalizer Bars
            AnimaticAudioEqualizerBars(
                isActive = isSpeaking || isAuthLoading || currentUser != null,
                modifier = Modifier
                    .fillMaxWidth(0.60f)
                    .height(24.dp)
            )

            // HERO BRANDING HEADLINE
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "PRIYA AI",
                    color = Color.White,
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 5.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Welcome back my Boss, मेरो मुटु 💕",
                    color = Color(0xFFFF85B3),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    textAlign = TextAlign.Center
                )
            }

            // LIVE WARM VOICE GREETING CARD + REPLAY PILL
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF280D21).copy(alpha = 0.92f),
                                Color(0xFF150B1C).copy(alpha = 0.95f)
                            )
                        )
                    )
                    .border(
                        width = if (isSpeaking) 1.6.dp else 1.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFF2D75).copy(alpha = if (isSpeaking) 0.95f else 0.55f),
                                Color(0xFFFF85B3).copy(alpha = if (isSpeaking) 0.95f else 0.45f),
                                Color(0xFF00E5FF).copy(alpha = 0.45f)
                            )
                        ),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable {
                        viewModel.playLoginScreenWelcomeGreeting(forceReplay = true)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("auth_greeting_card")
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isSpeaking) Color(0xFFFF2D75) else Color(0xFF00E676))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSpeaking) "PRIYA IS SPEAKING TO YOU..." else "HUMAN VOICE • TAP TO HEAR PRIYA AGAIN",
                            color = Color(0xFFFFB2C9),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.7.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Play Priya Greeting Voice",
                            tint = Color(0xFFFF4D8D),
                            modifier = Modifier
                                .size(16.dp)
                                .testTag("auth_voice_replay_button")
                        )
                    }

                    Text(
                        text = "“$authGreetingText”",
                        color = Color.White.copy(alpha = 0.95f),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // ==========================================
            // IF NOT AUTHENTICATED: SHOW ANIMATIC GOOGLE LOGIN
            // ==========================================
            if (currentUser == null) {
                // FEATURE CAPABILITIES PILLS ROW
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimaticFeatureCard(
                        icon = Icons.Default.Favorite,
                        title = "Deep Emotion",
                        subtitle = "Caring & Mutu",
                        accent = Color(0xFFFF4D8D),
                        modifier = Modifier.weight(1f)
                    )
                    AnimaticFeatureCard(
                        icon = Icons.Default.RecordVoiceOver,
                        title = "Real Voice",
                        subtitle = "Soft Female AI",
                        accent = NeonCyan,
                        modifier = Modifier.weight(1f)
                    )
                    AnimaticFeatureCard(
                        icon = Icons.Default.CloudSync,
                        title = "Cloud Memory",
                        subtitle = "Google Sync",
                        accent = NeonGreen,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Error Banner if Google Auth failed
                if (!googleAuthError.isNullOrBlank()) {
                    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = Color.Red.copy(alpha = 0.8f),
                        backgroundColor = Color(0xFF220A0A)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Error, contentDescription = "Sign-In Error", tint = Color.Red, modifier = Modifier.size(20.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Google Sign-In Alert",
                                        color = Color.Red,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = googleAuthError ?: "",
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(googleAuthError ?: ""))
                                        viewModel.showToast("Error details copied")
                                    },
                                    modifier = Modifier.testTag("copy_auth_error_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy error details", tint = NeonCyan, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("COPY DETAILS", color = NeonCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // ==========================================
                // HYPER-ANIMATED "CONTINUE WITH GOOGLE" BUTTON
                // ==========================================
                AnimaticGoogleSignInButton(
                    isLoading = isAuthLoading,
                    onClick = {
                        viewModel.clearGoogleAuthError()
                        viewModel.signInWithGoogle(context)
                    }
                )

                OutlinedButton(
                    onClick = {
                        viewModel.clearGoogleAuthError()
                        viewModel.signInWithGoogleBrowserFallback(context)
                    },
                    enabled = !isAuthLoading,
                    shape = RoundedCornerShape(14.dp),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = androidx.compose.ui.graphics.SolidColor(NeonCyan.copy(alpha = 0.65f))
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("google_browser_fallback_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = "Browser Google Sign-In",
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sign in with Google (Browser)",
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // Sub-caption reassuring the user
                Text(
                    text = "🔒 Official Firebase Authentication • No passwords needed",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center
                )
            } else {
                // ==========================================
                // AUTHENTICATED USER DASHBOARD
                // ==========================================
                val user = currentUser!!

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = NeonGreen.copy(alpha = 0.8f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clickable { showPhotoSourceDialog = true },
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                if (user.photoUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = user.photoUrl,
                                        contentDescription = "Google Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, NeonGreen, CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .background(CrimsonDark)
                                            .border(1.5.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = (user.name.takeIf { it.isNotBlank() } ?: user.callingName).take(1).uppercase(),
                                            color = Color.White,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(CrimsonBright)
                                        .border(1.5.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Capture Profile Photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.name.ifBlank { user.callingName },
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(NeonGreen.copy(alpha = 0.2f))
                                            .border(1.dp, NeonGreen, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "ONLINE",
                                            color = NeonGreen,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                Text(
                                    text = user.email,
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // PRIYA CALLING SALUTATION
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1B1124))
                                .border(1.dp, CrimsonBright.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "PRIYA SPEAKS TO YOU AS:",
                                        color = CrimsonBright,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = user.callingSalutation,
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "हिंदी: \"${user.hindiSalutation}\"",
                                        color = Color(0xFFFFB2C9),
                                        fontSize = 12.sp
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        editCallingName = user.callingName
                                        editTitle = user.title
                                        showEditProfileDialog = true
                                    }
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("CUSTOMIZE", fontSize = 10.sp, color = NeonCyan)
                                }
                            }
                        }

                        // PRIMARY BUTTON: ENTER PRIYA COMPANION
                        Button(
                            onClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("enter_priya_home_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CrimsonBright,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "OPEN PRIYA COMPANION",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                        }

                        // Sign Out Button
                        OutlinedButton(
                            onClick = { viewModel.signOutUser() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("auth_sign_out_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                            border = ButtonDefaults.outlinedButtonBorder.copy(
                                brush = androidx.compose.ui.graphics.SolidColor(Color(0xFFFF5252).copy(alpha = 0.5f))
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SIGN OUT / SWITCH GOOGLE ACCOUNT", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        // 3. FULL SCREEN CELEBRATION UNLOCK OVERLAY
        AnimatedVisibility(
            visible = isCelebrationActive,
            enter = fadeIn(tween(300)) + scaleIn(tween(400)),
            exit = fadeOut(tween(300)) + scaleOut(tween(300))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    PriyaAiCore(
                        state = PriyaAiState.EXECUTING,
                        coreSize = 200.dp
                    )
                    Text(
                        text = "ACCESS GRANTED",
                        color = NeonGreen,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 3.sp
                    )
                    Text(
                        text = "NEURAL MEMORY SYNCHRONIZED • WELCOME BOSS!",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .width(220.dp)
                            .height(4.dp)
                            .clip(CircleShape),
                        color = NeonGreen,
                        trackColor = Color(0xFF1E2F1E)
                    )
                }
            }
        }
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
                            brush = androidx.compose.ui.graphics.SolidColor(CrimsonBright.copy(alpha = 0.5f))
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
                            brush = androidx.compose.ui.graphics.SolidColor(NeonCyan.copy(alpha = 0.5f))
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
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = CrimsonBright)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("User Profile & Boss Title", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
            },
            containerColor = CharcoalDark
        )
    }
}

/**
 * Animated Cyber Space Background with floating particles and radial auroras
 */
@Composable
private fun AnimaticCyberBackground() {
    val transition = rememberInfiniteTransition(label = "BackgroundParticles")

    // Particle time cycle
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particleCycle"
    )

    // Pulsing aura scale
    val auraScale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraScale"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Warm Romantic Rose-Crimson & Cyan Ambient Radial Auroras
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x4DFF1E6E), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.24f),
                radius = w * 0.78f * auraScale
            )
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x2EFF85B3), Color.Transparent),
                center = Offset(w * 0.2f, h * 0.45f),
                radius = w * 0.55f * auraScale
            )
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x2600E5FF), Color.Transparent),
                center = Offset(w * 0.82f, h * 0.78f),
                radius = w * 0.72f * auraScale
            )
        )

        // 2. Cyber Matrix Grid Lines (subtle alpha)
        val gridStep = 48.dp.toPx()
        val gridColor = Color(0x0CFFFFFF)
        var x = 0f
        while (x < w) {
            drawLine(
                color = gridColor,
                start = Offset(x, 0f),
                end = Offset(x, h),
                strokeWidth = 1f
            )
            x += gridStep
        }
        var y = 0f
        while (y < h) {
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
            y += gridStep
        }

        // 3. Drifting Cyber Star Particles (24 seeded particles)
        for (i in 0 until 24) {
            val seedX = ((i * 137.5f) % 1f)
            val seedY = ((i * 93.3f) % 1f)
            val seedSize = 1.8f + (i % 3) * 1.4f

            // Animate position drifting upward
            val currentY = ((seedY - time + 1f) % 1f) * h
            val currentX = (seedX * w) + sin((time * 6.28f + i).toDouble()).toFloat() * 14f

            val alpha = (0.25f + 0.65f * sin((time * 6.28f * 2 + i).toDouble()).toFloat().coerceIn(0f, 1f))
            val particleColor = if (i % 2 == 0) Color(0xFFFF2D75) else Color(0xFF00E5FF)

            drawCircle(
                color = particleColor.copy(alpha = alpha * 0.8f),
                radius = seedSize,
                center = Offset(currentX, currentY)
            )
        }
    }
}

/**
 * Rotating Orbital Cyber Rings around Priya's Core
 */
@Composable
private fun AnimaticCyberGyroscope() {
    val transition = rememberInfiniteTransition(label = "Gyroscope")
    val angle1 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gyro1"
    )
    val angle2 by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gyro2"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerRadius = size.width * 0.46f
        val innerRadius = size.width * 0.40f

        // Outer Dashed Cyan Ring
        rotate(angle1, center) {
            drawCircle(
                color = Color(0x3300E5FF),
                radius = outerRadius,
                center = center,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(24f, 18f), 0f)
                )
            )

            // Orbiting cyber dots
            val dotX = center.x + outerRadius * cos(Math.toRadians(45.0)).toFloat()
            val dotY = center.y + outerRadius * sin(Math.toRadians(45.0)).toFloat()
            drawCircle(color = Color(0xFF00E5FF), radius = 3.dp.toPx(), center = Offset(dotX, dotY))
        }

        // Inner Dashed Crimson Ring
        rotate(angle2, center) {
            drawCircle(
                color = Color(0x44FF2D75),
                radius = innerRadius,
                center = center,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(30f, 20f), 0f)
                )
            )

            val dotX2 = center.x + innerRadius * cos(Math.toRadians(180.0)).toFloat()
            val dotY2 = center.y + innerRadius * sin(Math.toRadians(180.0)).toFloat()
            drawCircle(color = Color(0xFFFF2D75), radius = 3.dp.toPx(), center = Offset(dotX2, dotY2))
        }
    }
}

/**
 * Animated Soundwave Equalizer Bars beneath the core
 */
@Composable
private fun AnimaticAudioEqualizerBars(
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "EqualizerTransition")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(modifier = modifier) {
        val count = 20
        val barWidth = 4.dp.toPx()
        val spacing = (size.width - (count * barWidth)) / (count - 1)

        for (i in 0 until count) {
            val progress = i.toFloat() / count
            val factor = if (isActive) {
                0.3f + 0.7f * ((sin(wavePhase + i * 0.45).toFloat() + 1f) / 2f)
            } else {
                0.2f + 0.3f * ((sin(wavePhase * 0.5 + i * 0.3).toFloat() + 1f) / 2f)
            }
            val barHeight = size.height * factor.coerceIn(0.15f, 1f)

            val x = i * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f

            val color = if (i % 2 == 0) Color(0xFFFF2D75) else Color(0xFF00E5FF)

            drawRoundRect(
                color = color.copy(alpha = 0.85f),
                topLeft = Offset(x, y),
                size = androidx.compose.ui.geometry.Size(barWidth, barHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Futuristic Glowing Top Status Badge
 */
@Composable
private fun AnimaticHudBadge() {
    val transition = rememberInfiniteTransition(label = "HudGlow")
    val borderAlpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "borderGlow"
    )

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF140718))
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFFFF2D75).copy(alpha = borderAlpha),
                        Color(0xFF00E5FF).copy(alpha = borderAlpha)
                    )
                ),
                RoundedCornerShape(20.dp)
            )
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(NeonGreen)
            )
            Text(
                text = "PRIYA NEURAL SYSTEM • SECURE CLOUD AUTH",
                color = TextPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp
            )
        }
    }
}

/**
 * Animated Feature Card
 */
@Composable
private fun AnimaticFeatureCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF160D1E))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .padding(10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 9.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Ultra-Premium Futuristic Google Sign-In Button with 60 FPS GPU-friendly animations:
 * glowing holographic gradient aura, subtle 3D beveled depth, interactive press & hover spring physics,
 * diagonal aurora shimmer beam, custom Canvas multicolor Google 'G', and orbiting neural loading ring.
 */
@Composable
private fun AnimaticGoogleSignInButton(
    isLoading: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val transition = rememberInfiniteTransition(label = "PriyaFuturisticAuthBtn")

    val borderPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "borderPhase"
    )

    val auraPulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "auraPulse"
    )

    val shimmerProgress by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerProgress"
    )

    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbitAngle"
    )

    val buttonScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.968f
            isHovered && !isLoading -> 1.016f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "buttonScale"
    )

    val pressTranslateDp by animateFloatAsState(
        targetValue = if (isPressed) 2.5f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh
        ),
        label = "pressTranslate"
    )

    val chevronNudge by animateFloatAsState(
        targetValue = if (isHovered && !isLoading) 4f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "chevronNudge"
    )

    val glowStrength = (if (isHovered || isPressed) 1.0f else auraPulse) * (if (isLoading) 0.72f else 1f)
    val buttonShape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .drawBehind {
                // Soft ambient multi-color holographic floor halo
                val haloColorLeft = Color(0xFFFF2D75).copy(alpha = 0.24f * glowStrength)
                val haloColorMid = Color(0xFF9D4EDD).copy(alpha = 0.20f * glowStrength)
                val haloColorRight = Color(0xFF00E5FF).copy(alpha = 0.24f * glowStrength)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(haloColorLeft, haloColorMid, haloColorRight)
                    ),
                    topLeft = Offset(-6f, 6f),
                    size = Size(size.width + 12f, size.height + 6f),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
            }
    ) {
        // Subtle 3D bottom depth pedestal lip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .offset(y = 3.dp)
                .clip(buttonShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF3E0A2A),
                            Color(0xFF1A0F38),
                            Color(0xFF063144)
                        )
                    )
                )
        )

        // Elevated interactive obsidian glass button surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                    translationY = pressTranslateDp * density
                }
                .clip(buttonShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isPressed) {
                            listOf(Color(0xFF140B24), Color(0xFF0C0717), Color(0xFF080512))
                        } else if (isHovered) {
                            listOf(Color(0xFF23133D), Color(0xFF130B27), Color(0xFF0B0718))
                        } else {
                            listOf(Color(0xFF1B0F31), Color(0xFF100921), Color(0xFF080513))
                        }
                    )
                )
                .hoverable(interactionSource = interactionSource, enabled = !isLoading)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = Color(0xFF00E5FF)),
                    enabled = !isLoading,
                    onClick = onClick
                )
                .semantics {
                    role = Role.Button
                    contentDescription = if (isLoading) {
                        "Connecting to Google and Firebase"
                    } else {
                        "Continue with Google. One-tap cloud sign in"
                    }
                }
                .testTag("google_login_button"),
            contentAlignment = Alignment.Center
        ) {
            // 60 FPS Border, Top Specular Bevel & Diagonal Aurora Shimmer drawn in single Canvas pass
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeWidthPx = 2.dp.toPx()
                val radiusPx = 18.dp.toPx()
                val w = size.width
                val h = size.height

                // Diagonal aurora shimmer sweep across glass interior
                val beamCenter = shimmerProgress * (w + h) - h * 0.35f
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF00E5FF).copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.17f),
                            Color(0xFFFF2D75).copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        start = Offset(beamCenter - 150f, 0f),
                        end = Offset(beamCenter + 150f, h)
                    )
                )

                // Top crisp glass specular rim
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isHovered) 0.42f else 0.28f),
                            Color(0xFF00E5FF).copy(alpha = 0.32f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(radiusPx, 1.5f),
                    end = Offset(w - radiusPx, 1.5f),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Flowing neon gradient outer stroke
                val shift = borderPhase * w
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFFF2D75).copy(alpha = 0.92f),
                            Color(0xFF9D4EDD).copy(alpha = 0.92f),
                            Color(0xFF00E5FF).copy(alpha = 0.95f),
                            Color(0xFFFF2D75).copy(alpha = 0.92f)
                        ),
                        startX = -w + shift,
                        endX = w + shift
                    ),
                    topLeft = Offset(strokeWidthPx / 2f, strokeWidthPx / 2f),
                    size = Size(w - strokeWidthPx, h - strokeWidthPx),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokeWidthPx)
                )
            }

            AnimatedContent(
                targetState = isLoading,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(220)) + scaleIn(initialScale = 0.94f, animationSpec = tween(220)))
                        .togetherWith(fadeOut(animationSpec = tween(180)) + scaleOut(targetScale = 0.94f, animationSpec = tween(180)))
                },
                label = "GoogleAuthButtonState"
            ) { loadingState ->
                if (loadingState) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        // Orbiting dual-arc futuristic neural ring loader
                        Canvas(modifier = Modifier.size(28.dp)) {
                            val outerStroke = 2.6.dp.toPx()
                            val innerStroke = 2.0.dp.toPx()
                            rotate(orbitAngle) {
                                drawArc(
                                    brush = Brush.sweepGradient(
                                        listOf(Color(0xFF00E5FF), Color(0xFF9D4EDD), Color.Transparent)
                                    ),
                                    startAngle = 0f,
                                    sweepAngle = 250f,
                                    useCenter = false,
                                    style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                                )
                            }
                            rotate(-orbitAngle * 1.4f) {
                                drawArc(
                                    color = Color(0xFFFF2D75),
                                    startAngle = 30f,
                                    sweepAngle = 150f,
                                    useCenter = false,
                                    topLeft = Offset(5.dp.toPx(), 5.dp.toPx()),
                                    size = Size(size.width - 10.dp.toPx(), size.height - 10.dp.toPx()),
                                    style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Text(
                                text = "Authenticating Session...",
                                color = Color.White,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.SansSerif
                            )
                            Text(
                                text = "Securing Google & Firebase Neural Link",
                                color = Color(0xFF7CEEFF),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Luminous frosted pill housing sharp Canvas multicolor Google 'G'
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(
                                        1.dp,
                                        Brush.linearGradient(
                                            listOf(Color(0xFF00E5FF).copy(alpha = 0.6f), Color(0xFFFF2D75).copy(alpha = 0.6f))
                                        ),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.size(20.dp)) {
                                    val stroke = size.width * 0.21f
                                    val inset = stroke / 2f
                                    val arcSize = Size(size.width - stroke, size.height - stroke)
                                    // Blue right+bottom arc
                                    drawArc(
                                        color = Color(0xFF4285F4),
                                        startAngle = -10f,
                                        sweepAngle = 72f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                    )
                                    // Green bottom-left arc
                                    drawArc(
                                        color = Color(0xFF34A853),
                                        startAngle = 55f,
                                        sweepAngle = 95f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                    )
                                    // Yellow left arc
                                    drawArc(
                                        color = Color(0xFFFBBC05),
                                        startAngle = 148f,
                                        sweepAngle = 68f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                    )
                                    // Red top arc
                                    drawArc(
                                        color = Color(0xFFEA4335),
                                        startAngle = 214f,
                                        sweepAngle = 98f,
                                        useCenter = false,
                                        topLeft = Offset(inset, inset),
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                                    )
                                    // Horizontal Google blue bar
                                    drawLine(
                                        color = Color(0xFF4285F4),
                                        start = Offset(size.width * 0.50f, size.height * 0.50f),
                                        end = Offset(size.width * 0.94f, size.height * 0.50f),
                                        strokeWidth = stroke,
                                        cap = StrokeCap.Butt
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column {
                                Text(
                                    text = "Continue with Google",
                                    color = Color.White,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.SansSerif,
                                    letterSpacing = 0.2.sp
                                )
                                Text(
                                    text = "PRIYA CLOUD IDENTITY • ONE-TAP",
                                    color = Color(0xFFB3C7E6),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.6.sp
                                )
                            }
                        }

                        // Sleek glowing directional orb pill on the trailing edge
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .graphicsLayer {
                                    translationX = chevronNudge * density
                                }
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFFFF2D75).copy(alpha = 0.28f),
                                            Color(0xFF00E5FF).copy(alpha = 0.28f)
                                        )
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = null,
                                tint = Color(0xFF8BE9FD),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
