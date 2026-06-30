package com.example.ainotetakerwithtranslation.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.animation.doOnEnd
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * WhatsApp-style live recording waveform. Draws a scrolling row of rounded bars
 * whose heights animate smoothly. Can be driven by real audio amplitudes via
 * [pushAmplitude], or falls back to pleasant idle animation when no data is fed.
 */
class LiveWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barCount = 44
    private val barGapRatio = 0.45f
    private val minBarRatio = 0.06f
    private val maxBarRatio = 0.95f

    private val current = FloatArray(barCount) { minBarRatio }
    private val target = FloatArray(barCount) { minBarRatio }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val rect = RectF()

    private val gradientStart = Color.parseColor("#7C3AED")
    private val gradientMid = Color.parseColor("#EC4899")
    private val gradientEnd = Color.parseColor("#EF4444")

    private var active = false
    private var idleAnimator: ValueAnimator? = null
    private var lastFrameNanos = 0L

    init {
        // Initialize with a gentle idle shape so the view is never empty
        for (i in 0 until barCount) {
            current[i] = minBarRatio + Random.nextFloat() * 0.15f
            target[i] = current[i]
        }
    }

    fun start() {
        if (active) return
        active = true
        lastFrameNanos = System.nanoTime()
        postInvalidateOnAnimation()
        startIdleAnimator()
    }

    fun stop() {
        active = false
        idleAnimator?.cancel()
        idleAnimator = null
        // Smoothly collapse bars to min height
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 240
            addUpdateListener { anim ->
                val v = anim.animatedValue as Float
                for (i in 0 until barCount) {
                    current[i] = max(minBarRatio, current[i] * v)
                    target[i] = current[i]
                }
                postInvalidateOnAnimation()
            }
            doOnEnd {
                for (i in 0 until barCount) {
                    current[i] = minBarRatio
                    target[i] = minBarRatio
                }
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    /** Push a normalized amplitude [0..1] from the audio recorder to drive the right-most bar. */
    fun pushAmplitude(amplitude: Float) {
        if (!active) return
        val clamped = amplitude.coerceIn(0f, 1f)
        val mapped = minBarRatio + clamped * (maxBarRatio - minBarRatio)
        // Scroll left: shift every target to left neighbor
        for (i in 0 until barCount - 1) target[i] = target[i + 1]
        target[barCount - 1] = mapped
    }

    private fun startIdleAnimator() {
        idleAnimator?.cancel()
        idleAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 120
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                if (!active) return@addUpdateListener
                // Gentle random walk so the waveform "breathes" even without amplitude data
                for (i in 0 until barCount - 1) {
                    if (Random.nextFloat() < 0.15f) {
                        target[i] = minBarRatio + Random.nextFloat() * (maxBarRatio - minBarRatio) * 0.6f
                    }
                }
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // Smoothly ease current toward target
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1_000_000f).coerceIn(0f, 40f)
        lastFrameNanos = now
        val smoothing = (dt / 120f).coerceIn(0.05f, 0.5f)
        for (i in 0 until barCount) {
            val diff = target[i] - current[i]
            current[i] += diff * smoothing
            if (abs(diff) < 0.001f) current[i] = target[i]
        }

        val totalGapUnits = (barCount - 1) * barGapRatio
        val barWidth = w / (barCount + totalGapUnits)
        val gap = barWidth * barGapRatio
        val maxHalf = h * 0.48f
        val centerY = h / 2f
        val radius = barWidth / 2f

        // Gradient shader spans full bar area
        paint.shader = LinearGradient(
            0f, 0f, w, 0f,
            intArrayOf(gradientStart, gradientMid, gradientEnd),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )

        var x = 0f
        for (i in 0 until barCount) {
            val half = current[i] * maxHalf
            rect.set(x, centerY - half, x + barWidth, centerY + half)
            canvas.drawRoundRect(rect, radius, radius, paint)
            x += barWidth + gap
        }

        if (active) postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        idleAnimator?.cancel()
        idleAnimator = null
        active = false
    }
}
