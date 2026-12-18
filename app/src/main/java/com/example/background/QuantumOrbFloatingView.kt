package com.example.background

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-performance hardware-accelerated Custom View for the Floating Green Quantum Orbital Reactor.
 * Continuously rotates and pulses smoothly over any app even when Priya is closed or in the background.
 */
class QuantumOrbFloatingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var rotationAngle = 0f
    private var pulseScale = 1.0f
    private var animator: ValueAnimator? = null

    private val ringPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.parseColor("#39FF14") // Neon Lime Green
    }

    private val ringPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        color = Color.parseColor("#00E5FF") // Neon Cyan
    }

    private val ringPaint3 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        color = Color.parseColor("#00FF88") // Vivid Emerald
    }

    private val nodePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        startAnimation()
    }

    private fun startAnimation() {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 6000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { va ->
                rotationAngle = va.animatedValue as Float
                // Subtle breathing pulse
                val rad = Math.toRadians((rotationAngle * 2).toDouble())
                pulseScale = 0.94f + (sin(rad) * 0.08f).toFloat()
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (animator == null || !animator!!.isRunning) {
            startAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    @SuppressLint("DrawAllocation")
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        val cx = w / 2f
        val cy = h / 2f
        val baseRadius = (Math.min(w, h) / 2f) * 0.76f

        // 1. Outer Ambient Glow Halo
        auraPaint.shader = RadialGradient(
            cx, cy, baseRadius * 1.25f,
            intArrayOf(
                Color.argb(120, 0, 255, 102),
                Color.argb(45, 0, 229, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.65f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, baseRadius * 1.25f, auraPaint)

        // 2. Central Glowing Emerald Energy Core
        val coreRadius = baseRadius * 0.46f * pulseScale
        corePaint.shader = RadialGradient(
            cx, cy, coreRadius,
            intArrayOf(
                Color.WHITE,
                Color.parseColor("#00FF66"),
                Color.parseColor("#059669"),
                Color.parseColor("#013B1B")
            ),
            floatArrayOf(0f, 0.45f, 0.8f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreRadius, corePaint)

        // 3. Tilted Elliptical Orbital Loops (Atomic Orbitals matching Image 1)

        // Orbital Ring 1: Tilted at -35 degrees
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(-35f + (rotationAngle * 0.4f))
        val rect1 = RectF(-baseRadius * 0.95f, -baseRadius * 0.48f, baseRadius * 0.95f, baseRadius * 0.48f)
        canvas.drawOval(rect1, ringPaint1)

        // Rotating Electron Node 1
        val rad1 = Math.toRadians((rotationAngle * 2.5).toDouble())
        val node1X = (baseRadius * 0.95f * cos(rad1)).toFloat()
        val node1Y = (baseRadius * 0.48f * sin(rad1)).toFloat()
        nodePaint.color = Color.WHITE
        canvas.drawCircle(node1X, node1Y, 5.5f, nodePaint)
        nodePaint.color = Color.parseColor("#39FF14")
        canvas.drawCircle(node1X, node1Y, 8f, nodePaint.apply { alpha = 130 })
        canvas.restore()

        // Orbital Ring 2: Tilted at +45 degrees (Cyan Loop)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(45f - (rotationAngle * 0.6f))
        val rect2 = RectF(-baseRadius * 0.92f, -baseRadius * 0.50f, baseRadius * 0.92f, baseRadius * 0.50f)
        canvas.drawOval(rect2, ringPaint2)

        // Rotating Electron Node 2
        val rad2 = Math.toRadians((-rotationAngle * 2.8).toDouble())
        val node2X = (baseRadius * 0.92f * cos(rad2)).toFloat()
        val node2Y = (baseRadius * 0.50f * sin(rad2)).toFloat()
        nodePaint.color = Color.WHITE
        canvas.drawCircle(node2X, node2Y, 5.5f, nodePaint.apply { alpha = 255 })
        nodePaint.color = Color.parseColor("#00E5FF")
        canvas.drawCircle(node2X, node2Y, 8f, nodePaint.apply { alpha = 140 })
        canvas.restore()

        // Orbital Ring 3: Tilted at 80 degrees (Near vertical Emerald loop)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(80f + (rotationAngle * 0.5f))
        val rect3 = RectF(-baseRadius * 0.88f, -baseRadius * 0.42f, baseRadius * 0.88f, baseRadius * 0.42f)
        canvas.drawOval(rect3, ringPaint3)

        // Rotating Electron Node 3
        val rad3 = Math.toRadians((rotationAngle * 2.2).toDouble())
        val node3X = (baseRadius * 0.88f * cos(rad3)).toFloat()
        val node3Y = (baseRadius * 0.42f * sin(rad3)).toFloat()
        nodePaint.color = Color.WHITE
        canvas.drawCircle(node3X, node3Y, 4.5f, nodePaint.apply { alpha = 255 })
        canvas.restore()

        // 4. Floating Sparkling Quantum Nodes (Scattered like stars in Image 1)
        drawSparks(canvas, cx, cy, baseRadius)
    }

    private fun drawSparks(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
        val sparkAngles = floatArrayOf(25f, 95f, 160f, 215f, 290f, 340f)
        val sparkDists = floatArrayOf(0.85f, 0.92f, 0.78f, 0.96f, 0.88f, 0.82f)
        val sparkColors = intArrayOf(
            Color.parseColor("#00E5FF"),
            Color.parseColor("#39FF14"),
            Color.WHITE,
            Color.parseColor("#00FF88"),
            Color.parseColor("#00E5FF"),
            Color.WHITE
        )

        for (i in sparkAngles.indices) {
            val angle = Math.toRadians((sparkAngles[i] + (rotationAngle * 0.3f * (if (i % 2 == 0) 1 else -1))).toDouble())
            val sx = cx + (radius * sparkDists[i] * cos(angle)).toFloat()
            val sy = cy + (radius * sparkDists[i] * sin(angle)).toFloat()

            sparkPaint.color = sparkColors[i]
            sparkPaint.alpha = (140 + (sin(angle * 3) * 100).toInt()).coerceIn(60, 255)
            canvas.drawCircle(sx, sy, 3.5f, sparkPaint)
        }
    }
}
