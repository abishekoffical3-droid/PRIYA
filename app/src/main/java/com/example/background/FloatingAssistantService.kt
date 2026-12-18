package com.example.background

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.example.MainActivity
import com.example.PriyaApplication
import com.example.accessibility.PriyaAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FloatingAssistantService : Service() {

    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var isMenuExpanded = false
    private var statusPill: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    companion object {
        const val ACTION_START_FLOATING = "ACTION_START_FLOATING"
        const val ACTION_STOP_FLOATING = "ACTION_STOP_FLOATING"
        var isFloatingActive = false
            private set
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_FLOATING) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (floatingView == null) {
            setupFloatingView()
        }

        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupFloatingView() {
        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 30
                y = 300
            }

            val density = resources.displayMetrics.density
            val orbSizePx = (72 * density).toInt()

            val container = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(4, 4, 4, 4)
                setBackgroundColor(Color.TRANSPARENT)
            }

            // Green Quantum Orbital Reactor View
            val bubbleOrb = QuantumOrbFloatingView(this).apply {
                layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                }
            }

            // Action row (expanded menu)
            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                visibility = View.GONE
                setPadding(10, 6, 10, 6)
                val shape = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xDD0D1117.toInt())
                    cornerRadius = 24 * density
                    setStroke((1 * density).toInt(), 0xFF00FF66.toInt())
                }
                background = shape
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = (6 * density).toInt()
                }
            }

            // In-Place Floating Status / Transcription Pill
            statusPill = TextView(this).apply {
                text = "🎙️ Priya Ready"
                setTextColor(Color.WHITE)
                textSize = 10f
                visibility = View.GONE
                setPadding((12 * density).toInt(), (4 * density).toInt(), (12 * density).toInt(), (4 * density).toInt())
                val pillShape = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xEE080C14.toInt())
                    cornerRadius = 14 * density
                    setStroke((1 * density).toInt(), 0xFF00E5FF.toInt())
                }
                background = pillShape
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = (4 * density).toInt()
                }
            }

            // In-Place Voice Button (Listens without kicking out of current app)
            val voiceBtn = TextView(this).apply {
                text = "🎤 Priya"
                setTextColor(0xFF39FF14.toInt())
                textSize = 11f
                setPadding(12, 8, 12, 8)
                setOnClickListener {
                    startFloatingVoiceListening()
                }
            }

            // Read Screen Button
            val readBtn = TextView(this).apply {
                text = "👁️ Read"
                setTextColor(0xFF00E5FF.toInt())
                textSize = 11f
                setPadding(12, 8, 12, 8)
                setOnClickListener {
                    triggerReadScreen()
                }
            }

            // Open Full App Button
            val appBtn = TextView(this).apply {
                text = "📱 App"
                setTextColor(0xFF00FF66.toInt())
                textSize = 11f
                setPadding(10, 8, 10, 8)
                setOnClickListener {
                    openMainActivity()
                }
            }

            // Close Bubble Button
            val closeBtn = TextView(this).apply {
                text = "✕"
                setTextColor(0xFFAAAAAA.toInt())
                textSize = 12f
                setPadding(10, 8, 10, 8)
                setOnClickListener {
                    stopSelf()
                }
            }

            actionRow.addView(voiceBtn)
            actionRow.addView(readBtn)
            actionRow.addView(appBtn)
            actionRow.addView(closeBtn)

            container.addView(bubbleOrb)
            container.addView(actionRow)
            container.addView(statusPill)

            // Touch listener for dragging and single tap toggle
            bubbleOrb.setOnTouchListener(object : View.OnTouchListener {
                private var initialX = 0
                private var initialY = 0
                private var initialTouchX = 0f
                private var initialTouchY = 0f
                private var hasMoved = false

                override fun onTouch(v: View?, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = params.x
                            initialY = params.y
                            initialTouchX = event.rawX
                            initialTouchY = event.rawY
                            hasMoved = false
                            return true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = (event.rawX - initialTouchX).toInt()
                            val dy = (event.rawY - initialTouchY).toInt()
                            if (Math.abs(dx) > 10 || Math.abs(dy) > 10) {
                                hasMoved = true
                                params.x = initialX + dx
                                params.y = initialY + dy
                                windowManager?.updateViewLayout(container, params)
                            }
                            return true
                        }
                        MotionEvent.ACTION_UP -> {
                            if (!hasMoved) {
                                isMenuExpanded = !isMenuExpanded
                                actionRow.visibility = if (isMenuExpanded) View.VISIBLE else View.GONE
                                if (isMenuExpanded) {
                                    // Also start in-place listening immediately when menu is opened!
                                    startFloatingVoiceListening()
                                }
                            }
                            return true
                        }
                    }
                    return false
                }
            })

            windowManager?.addView(container, params)
            floatingView = container
            isFloatingActive = true

        } catch (e: Exception) {
            e.printStackTrace()
            isFloatingActive = false
        }
    }

    private fun startFloatingVoiceListening() {
        val app = applicationContext as? PriyaApplication ?: return
        statusPill?.visibility = View.VISIBLE
        statusPill?.text = "🎙️ Listening... Boliye Boss"

        app.voiceManager.stopSpeaking()
        app.voiceManager.startListening { spoken ->
            mainHandler.post {
                statusPill?.visibility = View.VISIBLE
                statusPill?.text = "Recognized: \"$spoken\""

                // 1. Process intent through ActionManager (Handles reply, in-app music, navigation, etc.)
                val result = app.actionManager.parseAndExecuteIntent(spoken)
                if (result != null) {
                    statusPill?.text = result.second.take(80)
                    app.voiceManager.speak(result.second) {
                        mainHandler.postDelayed({
                            statusPill?.visibility = View.GONE
                        }, 3500)
                    }
                } else {
                    // 2. Direct AI Companion query
                    serviceScope.launch {
                        statusPill?.text = "PRIYA thinking..."
                        val aiResult = app.aiProviderManager.generateResponse(spoken, emptyList(), emptyList())
                        val aiResponse = aiResult.text
                        statusPill?.text = aiResponse.take(80)
                        app.voiceManager.speak(aiResponse) {
                            mainHandler.postDelayed({
                                statusPill?.visibility = View.GONE
                            }, 3500)
                        }
                    }
                }
            }
        }
    }

    private fun triggerReadScreen() {
        try {
            val text = PriyaAccessibilityService.readCurrentScreen()
            val app = applicationContext as? PriyaApplication
            val speech = if (text.isNotBlank()) "Screen content: " + text.take(240) else "No readable text found on screen"
            statusPill?.visibility = View.VISIBLE
            statusPill?.text = "👁️ Reading screen..."
            app?.voiceManager?.speak(speech) {
                mainHandler.postDelayed({
                    statusPill?.visibility = View.GONE
                }, 3000)
            }
        } catch (e: Exception) {
            Toast.makeText(applicationContext, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openMainActivity() {
        try {
            val openApp = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(openApp)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        if (floatingView != null) {
            try {
                windowManager?.removeView(floatingView)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            floatingView = null
        }
        isFloatingActive = false
        super.onDestroy()
    }
}
