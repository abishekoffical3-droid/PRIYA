package com.example.actions

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayableGame(
    val id: String,
    val title: String,
    val nepaliTitle: String,
    val description: String,
    val htmlCode: String
)

class WebGameManager(private val context: Context) {

    private val _currentGameHtml = MutableStateFlow<String?>(null)
    val currentGameHtml: StateFlow<String?> = _currentGameHtml.asStateFlow()

    private val _activeGameTitle = MutableStateFlow("PRIYA NEON ARCADE")
    val activeGameTitle: StateFlow<String> = _activeGameTitle.asStateFlow()

    val availableGames: List<PlayableGame> = listOf(
        PlayableGame(
            id = "snake",
            title = "Neon Snake Odyssey",
            nepaliTitle = "Snake Retro Classic",
            description = "Classic arcade snake with neon glow aesthetics and touch controls.",
            htmlCode = getSnakeGameHtml()
        ),
        PlayableGame(
            id = "brick_breaker",
            title = "Crimson Brick Breaker",
            nepaliTitle = "Breakout Neon Arcade",
            description = "Smash neon bricks with high-velocity laser balls and paddle.",
            htmlCode = getBrickBreakerHtml()
        ),
        PlayableGame(
            id = "space_dodger",
            title = "Quantum Space Dodger",
            nepaliTitle = "Space Runner Galaxy",
            description = "Navigate through incoming meteor storms using touch steering.",
            htmlCode = getSpaceDodgerHtml()
        )
    )

    fun loadGame(gameId: String) {
        val game = availableGames.find { it.id == gameId } ?: availableGames.first()
        _activeGameTitle.value = "${game.title} - ${game.nepaliTitle}"
        _currentGameHtml.value = game.htmlCode
    }

    fun loadCustomGame(title: String, customHtml: String) {
        _activeGameTitle.value = title
        _currentGameHtml.value = customHtml
    }

    fun openInBrowser(htmlContent: String? = null) {
        val htmlToOpen = htmlContent ?: _currentGameHtml.value ?: getSnakeGameHtml()
        try {
            // Encode as data URL
            val encodedHtml = Uri.encode(htmlToOpen)
            val dataUri = Uri.parse("data:text/html;charset=utf-8,$encodedHtml")
            val intent = Intent(Intent.ACTION_VIEW, dataUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            // Fallback to web arcade
            val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://poki.com")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
        }
    }

    companion object {
        fun getSnakeGameHtml(): String {
            return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }
              body { background: #0A0A0C; color: #FFF; font-family: monospace; text-align: center; overflow: hidden; }
              #header { padding: 12px; display: flex; justify-content: space-around; font-size: 16px; border-bottom: 1px solid #E50914; }
              canvas { background: #121216; display: block; margin: 10px auto; border: 2px solid #E50914; border-radius: 8px; box-shadow: 0 0 15px rgba(229,9,20,0.4); }
              .controls { display: grid; grid-template-columns: repeat(3, 70px); gap: 10px; justify-content: center; margin-top: 10px; }
              .btn { background: #1E1E24; border: 1px solid #E50914; color: #FFF; font-size: 20px; font-weight: bold; border-radius: 8px; height: 50px; display: flex; align-items: center; justify-content: center; touch-action: manipulation; }
              .btn:active { background: #E50914; }
            </style>
            </head>
            <body>
            <div id="header">
              <span>PRIYA NEON SNAKE</span>
              <span>SCORE: <span id="score">0</span></span>
            </div>
            <canvas id="gameCanvas" width="320" height="320"></canvas>
            <div class="controls">
              <div></div>
              <div class="btn" onclick="setDir(0, -1)">▲</div>
              <div></div>
              <div class="btn" onclick="setDir(-1, 0)">◀</div>
              <div class="btn" onclick="togglePause()">⏯</div>
              <div class="btn" onclick="setDir(1, 0)">▶</div>
              <div></div>
              <div class="btn" onclick="setDir(0, 1)">▼</div>
              <div></div>
            </div>
            <script>
              const canvas = document.getElementById('gameCanvas');
              const ctx = canvas.getContext('2d');
              const gridSize = 16;
              const tileCount = canvas.width / gridSize;
              let snake = [{x: 10, y: 10}, {x: 9, y: 10}];
              let food = {x: 15, y: 15};
              let dx = 1, dy = 0;
              let score = 0;
              let paused = false;

              function drawGame() {
                if (paused) return;
                const head = { x: snake[0].x + dx, y: snake[0].y + dy };
                if (head.x < 0) head.x = tileCount - 1;
                if (head.x >= tileCount) head.x = 0;
                if (head.y < 0) head.y = tileCount - 1;
                if (head.y >= tileCount) head.y = 0;

                for (let i = 1; i < snake.length; i++) {
                  if (snake[i].x === head.x && snake[i].y === head.y) {
                    snake = [{x: 10, y: 10}];
                    dx = 1; dy = 0;
                    score = 0;
                    document.getElementById('score').innerText = score;
                    return;
                  }
                }

                snake.unshift(head);
                if (head.x === food.x && head.y === food.y) {
                  score += 10;
                  document.getElementById('score').innerText = score;
                  food = {
                    x: Math.floor(Math.random() * tileCount),
                    y: Math.floor(Math.random() * tileCount)
                  };
                } else {
                  snake.pop();
                }

                ctx.fillStyle = '#121216';
                ctx.fillRect(0, 0, canvas.width, canvas.height);

                // Draw food
                ctx.fillStyle = '#00F5FF';
                ctx.shadowColor = '#00F5FF';
                ctx.shadowBlur = 10;
                ctx.fillRect(food.x * gridSize + 1, food.y * gridSize + 1, gridSize - 2, gridSize - 2);

                // Draw snake
                snake.forEach((part, idx) => {
                  ctx.fillStyle = idx === 0 ? '#FF2A36' : '#E50914';
                  ctx.shadowColor = '#FF2A36';
                  ctx.shadowBlur = idx === 0 ? 8 : 4;
                  ctx.fillRect(part.x * gridSize + 1, part.y * gridSize + 1, gridSize - 2, gridSize - 2);
                });
                ctx.shadowBlur = 0;
              }

              function setDir(nx, ny) {
                if (dx !== -nx && dy !== -ny) {
                  dx = nx; dy = ny;
                }
              }

              function togglePause() { paused = !paused; }

              // Touch swipe support
              let startX = 0, startY = 0;
              canvas.addEventListener('touchstart', e => {
                startX = e.touches[0].clientX;
                startY = e.touches[0].clientY;
              });
              canvas.addEventListener('touchend', e => {
                const diffX = e.changedTouches[0].clientX - startX;
                const diffY = e.changedTouches[0].clientY - startY;
                if (Math.abs(diffX) > Math.abs(diffY)) {
                  if (diffX > 20) setDir(1, 0);
                  else if (diffX < -20) setDir(-1, 0);
                } else {
                  if (diffY > 20) setDir(0, 1);
                  else if (diffY < -20) setDir(0, -1);
                }
              });

              setInterval(drawGame, 120);
            </script>
            </body>
            </html>
            """.trimIndent()
        }

        fun getBrickBreakerHtml(): String {
            return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }
              body { background: #0A0A0C; color: #FFF; font-family: monospace; text-align: center; }
              #header { padding: 12px; display: flex; justify-content: space-around; font-size: 16px; border-bottom: 1px solid #E50914; }
              canvas { background: #121216; display: block; margin: 10px auto; border: 2px solid #E50914; border-radius: 8px; }
              .hint { color: #888; font-size: 12px; margin-top: 6px; }
            </style>
            </head>
            <body>
            <div id="header">
              <span>BRICK BREAKER</span>
              <span>SCORE: <span id="score">0</span></span>
            </div>
            <canvas id="gameCanvas" width="320" height="380"></canvas>
            <div class="hint">Slide finger left/right on screen to control paddle</div>
            <script>
              const canvas = document.getElementById('gameCanvas');
              const ctx = canvas.getContext('2d');
              let paddleWidth = 70, paddleHeight = 10;
              let paddleX = (canvas.width - paddleWidth) / 2;
              let x = canvas.width / 2, y = canvas.height - 30;
              let dx = 2.5, dy = -2.5;
              let ballRadius = 6;
              let score = 0;

              const brickRowCount = 4, brickColumnCount = 5;
              const brickWidth = 54, brickHeight = 16, brickPadding = 8, brickOffsetTop = 20, brickOffsetLeft = 10;
              const bricks = [];
              for (let c = 0; c < brickColumnCount; c++) {
                bricks[c] = [];
                for (let r = 0; r < brickRowCount; r++) {
                  bricks[c][r] = { x: 0, y: 0, status: 1 };
                }
              }

              canvas.addEventListener('touchmove', e => {
                const rect = canvas.getBoundingClientRect();
                const touchX = e.touches[0].clientX - rect.left;
                paddleX = Math.max(0, Math.min(canvas.width - paddleWidth, touchX - paddleWidth / 2));
              });

              function draw() {
                ctx.clearRect(0, 0, canvas.width, canvas.height);

                // Bricks
                for (let c = 0; c < brickColumnCount; c++) {
                  for (let r = 0; r < brickRowCount; r++) {
                    if (bricks[c][r].status === 1) {
                      const brickX = c * (brickWidth + brickPadding) + brickOffsetLeft;
                      const brickY = r * (brickHeight + brickPadding) + brickOffsetTop;
                      bricks[c][r].x = brickX;
                      bricks[c][r].y = brickY;
                      ctx.fillStyle = r % 2 === 0 ? '#E50914' : '#FF5763';
                      ctx.fillRect(brickX, brickY, brickWidth, brickHeight);
                    }
                  }
                }

                // Ball
                ctx.beginPath();
                ctx.arc(x, y, ballRadius, 0, Math.PI * 2);
                ctx.fillStyle = '#00F5FF';
                ctx.fill();
                ctx.closePath();

                // Paddle
                ctx.fillStyle = '#FFF';
                ctx.fillRect(paddleX, canvas.height - paddleHeight - 8, paddleWidth, paddleHeight);

                // Collision
                for (let c = 0; c < brickColumnCount; c++) {
                  for (let r = 0; r < brickRowCount; r++) {
                    const b = bricks[c][r];
                    if (b.status === 1) {
                      if (x > b.x && x < b.x + brickWidth && y > b.y && y < b.y + brickHeight) {
                        dy = -dy;
                        b.status = 0;
                        score += 15;
                        document.getElementById('score').innerText = score;
                      }
                    }
                  }
                }

                if (x + dx > canvas.width - ballRadius || x + dx < ballRadius) dx = -dx;
                if (y + dy < ballRadius) dy = -dy;
                else if (y + dy > canvas.height - paddleHeight - 8 - ballRadius) {
                  if (x > paddleX && x < paddleX + paddleWidth) {
                    dy = -dy;
                  } else if (y + dy > canvas.height) {
                    // Reset
                    x = canvas.width / 2; y = canvas.height - 30;
                    dx = 2.5; dy = -2.5;
                  }
                }

                x += dx; y += dy;
                requestAnimationFrame(draw);
              }
              draw();
            </script>
            </body>
            </html>
            """.trimIndent()
        }

        fun getSpaceDodgerHtml(): String {
            return """
            <!DOCTYPE html>
            <html>
            <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <style>
              * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; }
              body { background: #0A0A0C; color: #FFF; font-family: monospace; text-align: center; }
              #header { padding: 12px; display: flex; justify-content: space-around; font-size: 16px; border-bottom: 1px solid #E50914; }
              canvas { background: #0D0D12; display: block; margin: 10px auto; border: 2px solid #E50914; border-radius: 8px; }
            </style>
            </head>
            <body>
            <div id="header">
              <span>SPACE DODGER</span>
              <span>DODGED: <span id="score">0</span></span>
            </div>
            <canvas id="gameCanvas" width="320" height="380"></canvas>
            <script>
              const canvas = document.getElementById('gameCanvas');
              const ctx = canvas.getContext('2d');
              let playerX = 145, playerY = 320;
              let meteors = [];
              let score = 0;

              canvas.addEventListener('touchmove', e => {
                const rect = canvas.getBoundingClientRect();
                playerX = e.touches[0].clientX - rect.left - 15;
              });

              function update() {
                ctx.fillStyle = '#0D0D12';
                ctx.fillRect(0, 0, canvas.width, canvas.height);

                // Spawn meteor
                if (Math.random() < 0.08) {
                  meteors.push({ x: Math.random() * (canvas.width - 20), y: -20, speed: 3 + Math.random() * 3 });
                }

                // Draw meteors
                for (let i = meteors.length - 1; i >= 0; i--) {
                  const m = meteors[i];
                  m.y += m.speed;
                  ctx.fillStyle = '#E50914';
                  ctx.beginPath();
                  ctx.arc(m.x, m.y, 8, 0, Math.PI * 2);
                  ctx.fill();

                  // Collision check
                  if (Math.abs(m.x - (playerX + 15)) < 18 && Math.abs(m.y - playerY) < 18) {
                    score = 0;
                    meteors = [];
                    document.getElementById('score').innerText = score;
                    break;
                  }

                  if (m.y > canvas.height) {
                    meteors.splice(i, 1);
                    score++;
                    document.getElementById('score').innerText = score;
                  }
                }

                // Draw player spaceship
                ctx.fillStyle = '#00F5FF';
                ctx.beginPath();
                ctx.moveTo(playerX + 15, playerY);
                ctx.lineTo(playerX, playerY + 25);
                ctx.lineTo(playerX + 30, playerY + 25);
                ctx.closePath();
                ctx.fill();

                requestAnimationFrame(update);
              }
              update();
            </script>
            </body>
            </html>
            """.trimIndent()
        }
    }
}
