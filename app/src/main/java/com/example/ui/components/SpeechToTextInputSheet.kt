package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

/**
 * Speech-to-Text Voice Input Sheet for PRIYA AI.
 * Enables users to speak their queries naturally in Hindi, Nepali, or English
 * instead of typing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeechToTextInputSheet(
    isListening: Boolean,
    liveTranscription: String,
    rmsLevel: Float,
    statusMessage: String,
    selectedLanguage: String,
    hasMicPermission: Boolean,
    onDismissRequest: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onLanguageSelected: (String) -> Unit,
    onSendQuery: (String) -> Unit,
    onInsertText: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onLaunchSystemSpeechDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editableTranscript by remember(liveTranscription) {
        mutableStateOf(liveTranscription)
    }

    val sampleVoiceQueries = remember {
        listOf(
            "आजको मौसम कस्तो छ?",
            "यूट्यूबमा नयाँ नेपाली गीत लगाउ",
            "Free Fire मा हेडशट कसरी हान्ने?",
            "नमस्ते प्रिया, तिमीलाई कस्तो छ?",
            "एक मिठो रमाइलो शायरी सुनाउ",
            "फेसबुक खोल्देउ",
            "Tell me an interesting science fact",
            "मलाई मोटिभेसनल भनाइ सुनाउ"
        )
    }

    // Infinite breathing/pulsing animation for listening state
    val infiniteTransition = rememberInfiniteTransition(label = "stt_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.25f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = if (isListening) 0.85f else 0.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    ModalBottomSheet(
        onDismissRequest = {
            if (isListening) onStopListening()
            onDismissRequest()
        },
        containerColor = Color(0xFF10121A),
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = Color(0xFF374151))
        },
        modifier = modifier.testTag("speech_to_text_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ==========================================
            // HEADER & LANGUAGE SELECTOR
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isListening) CrimsonBright else NeonCyan)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "PRIYA SPEECH-TO-TEXT",
                        color = CrimsonBright,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                }

                IconButton(
                    onClick = {
                        if (isListening) onStopListening()
                        onDismissRequest()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Voice Input",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Language Switcher Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LANGUAGE:",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                val languages = listOf(
                    Triple("hi-IN", "हिन्दी (Hindi)", "🇮🇳"),
                    Triple("ne-NP", "नेपाली (Nepali)", "🇳🇵"),
                    Triple("en-IN", "English", "🌐")
                )

                languages.forEach { (code, label, flag) ->
                    val isSelected = selectedLanguage.startsWith(code.take(2))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) CrimsonPrimary.copy(alpha = 0.35f) else CharcoalElevated)
                            .border(
                                1.dp,
                                if (isSelected) CrimsonBright else CharcoalBorder,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { onLanguageSelected(code) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$flag $label",
                            color = if (isSelected) Color.White else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // ==========================================
            // PERMISSION ALERT (IF NOT GRANTED)
            // ==========================================
            if (!hasMicPermission) {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = Color(0xFFFF9800),
                    backgroundColor = Color(0xFF26190B)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MicOff, contentDescription = null, tint = Color(0xFFFF9800))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Microphone Permission Required",
                                color = Color(0xFFFF9800),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Text(
                            text = "PRIYA AI needs microphone permission so you can speak your questions directly.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("stt_grant_permission_button")
                        ) {
                            Text("GRANT PERMISSION", fontWeight = FontWeight.Bold, color = PureBlack)
                        }
                    }
                }
            }

            // ==========================================
            // CENTRAL PULSING MIC & SOUNDWAVE VISUALIZER
            // ==========================================
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                // Outer glowing pulse ring
                if (isListening) {
                    Box(
                        modifier = Modifier
                            .size(130.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        CrimsonBright.copy(alpha = pulseGlow * 0.5f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                // Middle ring
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(if (isListening) Color(0xFF2E0916) else CharcoalElevated)
                        .border(
                            2.dp,
                            if (isListening) CrimsonBright else CharcoalBorder,
                            CircleShape
                        )
                )

                // Interactive Mic Button
                IconButton(
                    onClick = {
                        if (!hasMicPermission) {
                            onRequestPermission()
                        } else if (isListening) {
                            onStopListening()
                        } else {
                            onStartListening()
                        }
                    },
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) {
                                Brush.linearGradient(listOf(CrimsonBright, CrimsonPrimary))
                            } else {
                                Brush.linearGradient(listOf(Color(0xFF232734), Color(0xFF161922)))
                            }
                        )
                        .shadow(
                            elevation = if (isListening) 12.dp else 2.dp,
                            shape = CircleShape,
                            spotColor = CrimsonBright
                        )
                        .testTag("speech_sheet_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicNone,
                        contentDescription = if (isListening) "Stop Listening" else "Start Speaking",
                        tint = if (isListening) Color.White else NeonCyan,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            // Real-time Soundwave Equalizer Bars (5 dynamic animated bars)
            Row(
                modifier = Modifier
                    .height(28.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val effectiveRms = if (isListening) rmsLevel.coerceIn(0.1f, 1f) else 0f
                val multipliers = listOf(0.6f, 1.2f, 1.8f, 1.1f, 0.7f)

                multipliers.forEach { mult ->
                    val barHeight = if (isListening) {
                        (6 + (effectiveRms * 20f * mult)).coerceIn(4f, 26f).dp
                    } else {
                        4.dp
                    }
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(
                                if (isListening) CrimsonBright else Color(0xFF4B5563)
                            )
                    )
                }
            }

            // Status message
            Text(
                text = if (isListening) {
                    if (liveTranscription.isNotBlank()) "🎙️ Hearing your query..." else "म सुन्दै छु, बोल्नुहोस्... (Listening...)"
                } else {
                    statusMessage.ifBlank { "Tap microphone above to speak" }
                },
                color = if (isListening) CrimsonBright else TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )

            // ==========================================
            // REAL-TIME TRANSCRIBED TEXT CARD
            // ==========================================
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF171B26))
                    .border(
                        1.dp,
                        if (editableTranscript.isNotBlank()) CrimsonBright.copy(alpha = 0.6f) else CharcoalBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "VOICE TRANSCRIPTION:",
                            color = if (editableTranscript.isNotBlank()) NeonCyan else TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        )

                        if (editableTranscript.isNotBlank()) {
                            Text(
                                text = "EDITABLE",
                                color = TextTertiary,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    OutlinedTextField(
                        value = editableTranscript,
                        onValueChange = { editableTranscript = it },
                        placeholder = {
                            Text(
                                text = "Your spoken words will appear here in real-time...\n(बोलिए, मैं सुन रही हूँ 💕)",
                                color = TextTertiary,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("stt_transcript_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        maxLines = 4
                    )
                }
            }

            // ==========================================
            // ACTION BUTTONS: SEND / USE AS TEXT / CLEAR
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Secondary Action: Insert into text input
                OutlinedButton(
                    onClick = {
                        val text = editableTranscript.trim()
                        if (text.isNotBlank()) {
                            if (isListening) onStopListening()
                            onInsertText(text)
                            onDismissRequest()
                        }
                    },
                    enabled = editableTranscript.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("speech_sheet_insert_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = NeonCyan,
                        disabledContentColor = TextTertiary
                    )
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("USE AS TEXT", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                // Primary Action: Directly send spoken query to PRIYA AI
                Button(
                    onClick = {
                        val text = editableTranscript.trim()
                        if (text.isNotBlank()) {
                            if (isListening) onStopListening()
                            onSendQuery(text)
                            onDismissRequest()
                        }
                    },
                    enabled = editableTranscript.isNotBlank(),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("speech_sheet_send_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonBright,
                        disabledContainerColor = CharcoalElevated
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ASK PRIYA AI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // ==========================================
            // QUICK SPOKEN VOICE PROMPTS (1-TAP SPEAK)
            // ==========================================
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "QUICK VOICE QUERIES:",
                    color = TextTertiary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(sampleVoiceQueries) { query ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CharcoalElevated)
                                .border(1.dp, CharcoalBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    editableTranscript = query
                                    if (isListening) onStopListening()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("💬", fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = query,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // System STT Dialog Fallback button
            TextButton(
                onClick = onLaunchSystemSpeechDialog,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Icon(Icons.Default.SettingsVoice, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Use Android System Speech Dialog",
                    color = TextTertiary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
