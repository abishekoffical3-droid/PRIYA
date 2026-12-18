package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.GlassCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

data class CreativeTool(
    val title: String,
    val description: String,
    val promptTemplate: String,
    val icon: ImageVector,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreativeStudioScreen(viewModel: PriyaViewModel) {
    val tools = listOf(
        CreativeTool(
            "Caption Generator",
            "Generate catchy, viral captions for Instagram, TikTok, and X.",
            "Write 5 viral, engaging captions with relevant hashtags for: ",
            Icons.Default.Subtitles,
            CrimsonBright
        ),
        CreativeTool(
            "Writing Assistant",
            "Polish essays, draft professional emails, and summarize reports.",
            "Please review, enhance clarity, and polish the following text with elegance: ",
            Icons.Default.EditNote,
            NeonCyan
        ),
        CreativeTool(
            "Idea & Brainstorm Generator",
            "Generate innovative solutions, startup concepts, and creative angles.",
            "Brainstorm 7 creative, outside-the-box concepts and actionable angles for: ",
            Icons.Default.Lightbulb,
            NeonAmber
        ),
        CreativeTool(
            "AI Prompt Engineer",
            "Construct high-performance system prompts and persona instructions.",
            "Act as a Master Prompt Engineer. Craft a comprehensive, high-detail prompt for: ",
            Icons.Default.Tune,
            NeonPurple
        ),
        CreativeTool(
            "Code & Architecture Planner",
            "Plan clean architecture, database schemas, and Kotlin/Compose blueprints.",
            "Design a production-grade software architecture blueprint and class structure for: ",
            Icons.Default.Code,
            NeonGreen
        ),
        CreativeTool(
            "Python AI Automation Bot Builder",
            "Generate production Python scripts for WhatsApp, Email, Messenger, and Web Scraping automation.",
            "Write a complete, ready-to-run Python automation script using modern libraries (requests, pyautogui, selenium, smtplib) with step-by-step instructions for: ",
            Icons.Default.Terminal,
            Color(0xFF38BDF8)
        ),
        CreativeTool(
            "Python FastAPI AI Server Generator",
            "Generate a Python backend server that connects with Priya AI over REST API.",
            "Write a complete Python FastAPI AI backend server script with chat completions endpoint, CORS, and Gemini integration to run locally for: ",
            Icons.Default.DataObject,
            Color(0xFFFBBF24)
        ),
        CreativeTool(
            "Project Planner",
            "Break down ambitious goals into measurable weekly milestones and tasks.",
            "Construct a phased milestone roadmap with deliverables and risk mitigation for: ",
            Icons.Default.Flag,
            CrimsonGlow
        )
    )

    Scaffold(
        containerColor = PureBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "CREATIVE AI SUITE",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "SPECIALIZED GENERATIVE ENGINES",
                color = CrimsonBright,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp
            )

            tools.forEach { tool ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.selectOrCreateConversation()
                            viewModel.sendMessage(tool.promptTemplate)
                            viewModel.navigateTo(PriyaScreen.CHAT)
                        },
                    borderColor = tool.color.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(tool.color.copy(alpha = 0.15f), androidx.compose.foundation.shape.CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(tool.icon, contentDescription = null, tint = tool.color, modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tool.title, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(tool.description, color = TextSecondary, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextTertiary)
                    }
                }
            }
        }
    }
}
