package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.actions.PlayableGame
import com.example.ui.theme.*
import com.example.ui.viewmodel.PriyaScreen
import com.example.ui.viewmodel.PriyaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArcadeScreen(viewModel: PriyaViewModel) {
    val webGameManager = viewModel.webGameManager
    val availableGames = webGameManager.availableGames
    val activeGameTitle by webGameManager.activeGameTitle.collectAsState()
    val currentGameHtml by webGameManager.currentGameHtml.collectAsState()

    var selectedGameId by remember { mutableStateOf("snake") }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customGamePrompt by remember { mutableStateOf("") }
    var isGeneratingGame by remember { mutableStateOf(false) }

    LaunchedEffect(selectedGameId) {
        webGameManager.loadGame(selectedGameId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "BROWSER GAME ARCADE",
                            color = TextPrimary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = activeGameTitle,
                            color = CrimsonBright,
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateTo(PriyaScreen.HOME) },
                        modifier = Modifier.testTag("arcade_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { webGameManager.openInBrowser() },
                        modifier = Modifier.testTag("open_in_browser_button")
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Open in Browser", tint = CrimsonBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CharcoalDark)
            )
        },
        containerColor = PureBlack
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Selector Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableGames.forEach { game ->
                    val isSelected = game.id == selectedGameId
                    Button(
                        onClick = { selectedGameId = game.id },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) CrimsonPrimary else CharcoalDark,
                            contentColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = game.title.split(" ").first(),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = { showCustomDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CharcoalDark),
                    shape = RoundedCornerShape(8.dp),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = androidx.compose.ui.graphics.SolidColor(CrimsonBorder)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create", tint = CrimsonBright, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("AI CREATE", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Game Sandbox / WebView Runner
            Card(
                colors = CardDefaults.cardColors(containerColor = CharcoalDark),
                shape = RoundedCornerShape(16.dp),
                border = CardDefaults.outlinedCardBorder().copy(
                    brush = androidx.compose.ui.graphics.SolidColor(CrimsonBorder)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    currentGameHtml?.let { htmlData ->
                        InAppGameWebView(html = htmlData)
                    }
                }
            }

            // Bottom Actions: Open in Chrome/Browser & Sound
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { webGameManager.openInBrowser() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                    border = ButtonDefaults.outlinedButtonBorder.copy(
                        brush = androidx.compose.ui.graphics.SolidColor(CrimsonBorder)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = CrimsonBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("OPEN IN BROWSER", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }

                Button(
                    onClick = { viewModel.playMusic("arcade retro beat") },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ARCADE MUSIC", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }

    // AI Game Creator Dialog
    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = {
                Text(
                    "AI WEB ARCADE GENERATOR",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Describe what kind of mini game you want Priya to build:",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = customGamePrompt,
                        onValueChange = { customGamePrompt = it },
                        placeholder = { Text("e.g. 'Bounce clicker', 'Pong with neon paddle', 'Runner'") },
                        modifier = Modifier.fillMaxWidth().testTag("custom_game_prompt_field"),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val prompt = customGamePrompt.trim()
                        if (prompt.isNotEmpty()) {
                            isGeneratingGame = true
                            showCustomDialog = false
                            // Build a custom HTML5 canvas game
                            val customHtml = generateCustomGameHtml(prompt)
                            webGameManager.loadCustomGame("AI: $prompt", customHtml)
                            isGeneratingGame = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    Text("BUILD & PLAY")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            },
            containerColor = CharcoalDark
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppGameWebView(html: String) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                webViewClient = WebViewClient()
                setBackgroundColor(0xFF0A0A0C.toInt())
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://priya.local", html, "text/html", "UTF-8", null)
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun generateCustomGameHtml(prompt: String): String {
    return """
    <!DOCTYPE html>
    <html>
    <head>
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
    <style>
      * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }
      body { background: #0A0A0C; color: #FFF; font-family: monospace; text-align: center; overflow: hidden; }
      #header { padding: 12px; border-bottom: 1px solid #E50914; display: flex; justify-content: space-around; }
      canvas { background: #121216; display: block; margin: 10px auto; border: 2px solid #E50914; border-radius: 8px; }
      .hint { color: #888; font-size: 11px; margin-top: 6px; }
    </style>
    </head>
    <body>
    <div id="header">
      <span>AI GAME: ${prompt.take(16).uppercase()}</span>
      <span>SCORE: <span id="score">0</span></span>
    </div>
    <canvas id="c" width="320" height="380"></canvas>
    <div class="hint">Tap glowing target circles to rack up score points!</div>
    <script>
      const c = document.getElementById('c');
      const ctx = c.getContext('2d');
      let score = 0;
      let targets = [];

      function spawn() {
        if (targets.length < 5) {
          targets.push({
            x: 30 + Math.random() * (c.width - 60),
            y: 30 + Math.random() * (c.height - 60),
            r: 18 + Math.random() * 12,
            color: Math.random() > 0.5 ? '#E50914' : '#00F5FF',
            life: 120
          });
        }
      }

      c.addEventListener('touchstart', e => {
        const rect = c.getBoundingClientRect();
        const tx = e.touches[0].clientX - rect.left;
        const ty = e.touches[0].clientY - rect.top;

        for (let i = targets.length - 1; i >= 0; i--) {
          const t = targets[i];
          const dist = Math.hypot(tx - t.x, ty - t.y);
          if (dist < t.r + 10) {
            score += 10;
            document.getElementById('score').innerText = score;
            targets.splice(i, 1);
            spawn();
            break;
          }
        }
      });

      function loop() {
        ctx.fillStyle = '#121216';
        ctx.fillRect(0, 0, c.width, c.height);

        if (Math.random() < 0.05) spawn();

        for (let i = targets.length - 1; i >= 0; i--) {
          const t = targets[i];
          t.life--;
          if (t.life <= 0) {
            targets.splice(i, 1);
            continue;
          }
          ctx.beginPath();
          ctx.arc(t.x, t.y, t.r, 0, Math.PI * 2);
          ctx.fillStyle = t.color;
          ctx.shadowColor = t.color;
          ctx.shadowBlur = 10;
          ctx.fill();
        }
        ctx.shadowBlur = 0;
        requestAnimationFrame(loop);
      }
      spawn();
      loop();
    </script>
    </body>
    </html>
    """.trimIndent()
}
