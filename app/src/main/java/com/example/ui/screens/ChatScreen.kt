package com.example.ui.screens

import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.ui.components.FuturisticBottomBar
import com.example.ui.components.SpeechToTextInputSheet
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ChatScreen(viewModel: PriyaViewModel) {
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = androidx.compose.ui.platform.LocalContext.current

    // State bindings
    val messages by viewModel.currentMessages.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val streamingChatReply by viewModel.streamingChatReply.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val liveTranscription by viewModel.liveTranscription.collectAsState()
    val rmsLevel by viewModel.rmsLevel.collectAsState()
    val voiceStatusMessage by viewModel.voiceStatusMessage.collectAsState()
    val selectedSpeechLanguage by viewModel.voiceLanguage.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var showVoiceSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    var hasMicPermission by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            showVoiceSheet = true
            viewModel.startVoiceListening()
        }
    }

    val speechDialogLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                inputText = spokenText
                viewModel.sendMessage(spokenText, isVoiceInput = true)
            }
        }
    }

    // Ensure active conversation is loaded on enter
    LaunchedEffect(Unit) {
        if (viewModel.currentConversationId.value == null) {
            val existing = viewModel.activeConversations.value.firstOrNull()
            if (existing != null) {
                viewModel.selectOrCreateConversation(existing.id)
            } else {
                viewModel.selectOrCreateConversation()
            }
        }
    }

    // Auto-update input text if voice recognition transcribes words
    LaunchedEffect(liveTranscription) {
        if (liveTranscription.isNotBlank()) {
            inputText = liveTranscription
        }
    }

    // Auto-scroll to bottom on new message or live streaming growth
    LaunchedEffect(messages.size, isGenerating, streamingChatReply.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    BackHandler {
        viewModel.navigateTo(PriyaScreen.HOME)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .testTag("chat_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            // ==========================================
            // TOP HEADER
            // ==========================================
            val currentEmotion by viewModel.currentEmotion.collectAsState()
            val nakharaLevel by viewModel.nakharaLevel.collectAsState()
            ChatTopHeader(
                isGenerating = isGenerating,
                currentEmotion = currentEmotion,
                nakharaLevel = nakharaLevel,
                onEmotionClick = {
                    val next = viewModel.cycleEmotion()
                    viewModel.showToast("${next.emoji} Priya Emotion: ${next.labelNp}")
                },
                onBackClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                onNewChatClick = {
                    viewModel.selectOrCreateConversation()
                    viewModel.showToast("Started a new conversation session")
                }
            )

            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.6f), thickness = 1.dp)

            // ==========================================
            // MAIN CONTENT: LAZYCOLUMN FOR MESSAGES
            // ==========================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (messages.isEmpty()) {
                    // Empty state with interactive suggestion chips
                    ChatEmptySuggestions(
                        onSelectSuggestion = { suggestion ->
                            inputText = suggestion
                            viewModel.sendMessage(suggestion)
                            keyboardController?.hide()
                        }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("chat_messages_list"),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = messages,
                            key = { it.id }
                        ) { msg ->
                            val isUser = msg.role == "user" && !msg.content.startsWith("PRIYA AI:")
                            ChatMessageBubble(
                                message = msg,
                                isUser = isUser,
                                onCopy = {
                                    clipboardManager.setText(AnnotatedString(msg.content))
                                    viewModel.showToast("Message copied to clipboard")
                                },
                                onSpeak = {
                                    val cleaned = msg.content.removePrefix("PRIYA AI: ")
                                    viewModel.voiceManager.speak(cleaned)
                                }
                            )
                        }

                        // Live Streaming Bubble or Animated Typing Indicator
                        if (isGenerating) {
                            if (streamingChatReply.isNotBlank()) {
                                item(key = "streaming_reply_bubble") {
                                    ChatMessageBubble(
                                        message = ChatMessageEntity(
                                            id = "streaming",
                                            conversationId = "",
                                            role = "priya",
                                            content = streamingChatReply,
                                            status = "streaming",
                                            timestamp = System.currentTimeMillis()
                                        ),
                                        isUser = false,
                                        onCopy = {},
                                        onSpeak = {}
                                    )
                                }
                            } else {
                                item(key = "typing_indicator") {
                                    TypingIndicatorBubble()
                                }
                            }
                        }
                    }
                }
            }

            // Quick suggestion chips bar when conversation is active
            if (messages.isNotEmpty()) {
                QuickChipsBar(
                    onSelect = { chipText ->
                        inputText = chipText
                    }
                )
            }



            // ==========================================
            // ROW FOR TEXT INPUT AND SEND BUTTON
            // ==========================================
            ChatInputRow(
                inputText = inputText,
                onInputTextChange = { inputText = it },
                isGenerating = isGenerating,
                isListening = isListening,
                onMicClick = {
                    if (!hasMicPermission) {
                        micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    } else {
                        showVoiceSheet = true
                        viewModel.startVoiceListening()
                    }
                },
                onSendClick = {
                    if (inputText.isNotBlank()) {
                        val textToSend = inputText.trim()
                        inputText = ""
                        keyboardController?.hide()
                        viewModel.sendMessage(textToSend)
                    }
                }
            )

            // ==========================================
            // FUTURISTIC BOTTOM NAVIGATION BAR
            // ==========================================
            FuturisticBottomBar(
                currentScreen = PriyaScreen.CHAT,
                onHomeClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                onChatClick = { /* Already on chat */ },
                onVoiceClick = { viewModel.navigateTo(PriyaScreen.LIVE_VOICE) },
                onTriggersClick = { viewModel.navigateTo(PriyaScreen.TRIGGERS) },
                onSettingsClick = { viewModel.navigateTo(PriyaScreen.SETTINGS) },
                isListening = isListening
            )
        }

        // ==========================================
        // SPEECH-TO-TEXT VOICE INPUT BOTTOM SHEET
        // ==========================================
        if (showVoiceSheet) {
            SpeechToTextInputSheet(
                isListening = isListening,
                liveTranscription = liveTranscription,
                rmsLevel = rmsLevel,
                statusMessage = voiceStatusMessage,
                selectedLanguage = selectedSpeechLanguage,
                hasMicPermission = hasMicPermission,
                onDismissRequest = {
                    showVoiceSheet = false
                    viewModel.stopVoiceListening()
                },
                onStartListening = {
                    viewModel.startVoiceListening()
                },
                onStopListening = {
                    viewModel.stopVoiceListening()
                },
                onLanguageSelected = { lang ->
                    viewModel.setSpeechLanguage(lang)
                },
                onSendQuery = { query ->
                    showVoiceSheet = false
                    viewModel.sendMessage(query, isVoiceInput = true)
                },
                onInsertText = { text ->
                    inputText = text
                    showVoiceSheet = false
                },
                onRequestPermission = {
                    micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                },
                onLaunchSystemSpeechDialog = {
                    if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        showVoiceSheet = false
                        runCatching {
                            speechDialogLauncher.launch(viewModel.voiceManager.createSpeechRecognizerIntent(selectedSpeechLanguage))
                        }.onFailure {
                            viewModel.showToast("System speech dialog unavailable — using live mic.")
                            viewModel.startVoiceListening()
                        }
                    } else {
                        micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        }
    }
}

/**
 * Top Header composable with avatar, status, mode tabs, and new conversation button.
 */
@Composable
private fun ChatTopHeader(
    isGenerating: Boolean,
    currentEmotion: com.example.agent.PriyaEmotionState,
    nakharaLevel: Int,
    onEmotionClick: () -> Unit,
    onBackClick: () -> Unit,
    onNewChatClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Back Button & Avatar Info
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("chat_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }

            // Avatar with pulse border
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, CrimsonBright, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.priya_logo),
                    contentDescription = "Priya Avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "PRIYA",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    // Status dot
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (isGenerating) CrimsonBright else NeonGreen)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(currentEmotion.colorHex).copy(alpha = 0.20f))
                        .clickable { onEmotionClick() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isGenerating) "Thinking..." else "${currentEmotion.emoji} ${currentEmotion.labelNp.substringBefore(" ")} (L$nakharaLevel)",
                        color = if (isGenerating) CrimsonBright else Color(currentEmotion.colorHex),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // New Conversation Action
        IconButton(
            onClick = onNewChatClick,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(CharcoalSurface)
                .testTag("chat_new_session_button")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "New Chat",
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Message bubble for LazyColumn.
 */
@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    isUser: Boolean,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    val timeFormat = remember { SimpleDateFormat("hh:mm a", Locale.getDefault()) }
    val formattedTime = remember(message.timestamp) { timeFormat.format(Date(message.timestamp)) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, top = 4.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(CrimsonDark),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SmartToy,
                    contentDescription = "AI",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 16.dp
                        )
                    )
                    .background(
                        if (isUser) {
                            Brush.linearGradient(
                                colors = listOf(Color(0xFFB71C1C), Color(0xFF8B0018))
                            )
                        } else {
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF181B24), Color(0xFF10121A))
                            )
                        }
                    )
                    .border(
                        1.dp,
                        if (isUser) Color(0xFFFF5252).copy(alpha = 0.5f) else CharcoalBorder,
                        RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 16.dp
                        )
                    )
                    .clickable { onCopy() }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = message.content,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }

            // Message Footer (Timestamp & Action Icons)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp)
            ) {
                Text(
                    text = formattedTime,
                    color = TextTertiary,
                    fontSize = 10.sp
                )

                if (!isUser) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Read aloud",
                        tint = TextTertiary,
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { onSpeak() }
                    )
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy",
                        tint = TextTertiary,
                        modifier = Modifier
                            .size(13.dp)
                            .clickable { onCopy() }
                    )
                }
            }
        }
    }
}

/**
 * Animated typing bubble displayed when AI response is generating.
 */
@Composable
private fun TypingIndicatorBubble() {
    val infiniteTransition = rememberInfiniteTransition(label = "dots")
    val alpha1 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot1"
    )
    val alpha2 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot2"
    )
    val alpha3 by infiniteTransition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, delayMillis = 400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot3"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .padding(end = 8.dp, top = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(CrimsonDark),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.SmartToy,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF181B24))
                .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(CrimsonBright.copy(alpha = alpha1)))
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(CrimsonBright.copy(alpha = alpha2)))
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(CrimsonBright.copy(alpha = alpha3)))
            }
        }
    }
}

/**
 * Empty state welcoming the user with interactive suggestion prompts.
 */
@Composable
private fun ChatEmptySuggestions(
    onSelectSuggestion: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(CrimsonDark.copy(alpha = 0.4f))
                .border(1.dp, CrimsonBright, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.SmartToy,
                contentDescription = null,
                tint = CrimsonBright,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Welcome to PRIYA AI",
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Your smart companion for tasks, conversation, and real-time automation. Ask anything!",
            color = TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(24.dp))

        val suggestions = listOf(
            "💅 कस्तो नखरा देखाएको तिमीले Priya!",
            "💖 I love you Priya, तिमी मेरो मुटु हौ",
            "😾 म अर्को केटीसँग बोल्छु अब",
            "🥺 खाना खायौ त? कस्तो छ तिमीलाई?",
            "🥰 Sorry म माफी माग्छु, नरिसाउ न!",
            "📅 आज कुन दिन, मिति र बार हो?",
            "🎵 मिठो रोमान्टिक नेपाली गीत बजाइदेउ"
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            suggestions.forEach { suggestion ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CharcoalSurface)
                        .border(1.dp, CharcoalBorder, RoundedCornerShape(12.dp))
                        .clickable { onSelectSuggestion(suggestion) }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = suggestion,
                            color = TextPrimary,
                            fontSize = 13.sp
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Horizontal quick chips bar for quick context prompts.
 */
@Composable
private fun QuickChipsBar(
    onSelect: (String) -> Unit
) {
    val chips = listOf(
        "💅 नखरा देखाउ",
        "💖 I love you",
        "😾 अर्को केटीसँग बोल्छु",
        "🥺 खाना खायौ?",
        "🙈 तिमी साह्रै राम्री छौ",
        "😤 म रिसाएँ ल!",
        "🥰 Sorry म माफी माग्छु",
        "📅 आज कुन दिन र गते हो?",
        "🎵 रोमान्टिक गीत बजाउ",
        "💡 टर्च बाल"
    )

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(chips) { chip ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(CharcoalDark)
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(12.dp))
                    .clickable { onSelect(chip) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = chip,
                    color = TextSecondary,
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

/**
 * Text input row with text field, voice mic, and send button.
 */
@Composable
private fun ChatInputRow(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    isGenerating: Boolean,
    isListening: Boolean,
    onMicClick: () -> Unit,
    onSendClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Voice Dictation Button
        IconButton(
            onClick = onMicClick,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (isListening) CrimsonBright else CharcoalSurface)
                .border(1.dp, if (isListening) CrimsonPrimary else CharcoalBorder, CircleShape)
                .testTag("chat_mic_button")
        ) {
            Icon(
                imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                contentDescription = if (isListening) "Stop Listening" else "Voice Dictation",
                tint = if (isListening) Color.White else TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }

        // Text Input Field
        OutlinedTextField(
            value = inputText,
            onValueChange = onInputTextChange,
            placeholder = {
                Text(
                    text = if (isListening) "Listening to voice..." else "Message PRIYA...",
                    color = TextTertiary,
                    fontSize = 13.5.sp
                )
            },
            singleLine = false,
            maxLines = 4,
            shape = RoundedCornerShape(22.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CrimsonBright,
                unfocusedBorderColor = CharcoalBorder,
                focusedContainerColor = CharcoalDark,
                unfocusedContainerColor = CharcoalDark,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSendClick() }),
            modifier = Modifier
                .weight(1f)
                .testTag("chat_text_input")
        )

        // Send Button
        IconButton(
            onClick = onSendClick,
            enabled = inputText.isNotBlank() && !isGenerating,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (inputText.isNotBlank() && !isGenerating) CrimsonPrimary else CharcoalBorder
                )
                .testTag("send_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = "Send Message",
                tint = if (inputText.isNotBlank() && !isGenerating) Color.White else TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
