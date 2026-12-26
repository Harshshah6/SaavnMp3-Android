package com.harsh.shah.saavnmp3.utils.customview

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Gently animated multi-blob ambient gradient canvas inspired by modern Apple Music / Mochy players.
 * Extracts harmonious glow layers from track artwork colors and drifts subtly while audio plays.
 */
class AmbientMeshView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var baseSurface: Int = Color.rgb(18, 18, 22)
    private var primaryColor: Int = Color.rgb(29, 185, 84)
    private var secondaryColor: Int = Color.rgb(36, 98, 152)
    private var accentColor: Int = Color.rgb(122, 62, 134)

    private var playing: Boolean = false
    private var phase: Double = 0.0
    private var lastFrameMs: Long = 0L

    private val blobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!playing || visibility != VISIBLE || !isAttachedToWindow) return
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(1L, 100L)) / 1000.0
            lastFrameMs = now
            phase += dt * 0.42
            invalidate()
            postOnAnimationDelayed(this, 32L)
        }
    }

    fun setPaletteColors(surface: Int, primary: Int, secondary: Int, accent: Int) {
        baseSurface = surface
        primaryColor = primary
        secondaryColor = secondary
        accentColor = accent
        invalidate()
    }

    fun setPlaying(isPlaying: Boolean) {
        if (playing == isPlaying) return
        playing = isPlaying
        removeCallbacks(frameRunnable)
        if (playing && visibility == VISIBLE && isAttachedToWindow) {
            lastFrameMs = SystemClock.uptimeMillis()
            postOnAnimation(frameRunnable)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing && visibility == VISIBLE) {
            lastFrameMs = SystemClock.uptimeMillis()
            postOnAnimation(frameRunnable)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        removeCallbacks(frameRunnable)
        if (visibility == VISIBLE && playing && isAttachedToWindow) {
            lastFrameMs = SystemClock.uptimeMillis()
            postOnAnimation(frameRunnable)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawColor(baseSurface)

        val maxDim = max(w, h)
        drawBlob(
            canvas,
            cx = (w * 0.25f) + (cos(phase) * w * 0.18f).toFloat(),
            cy = (h * 0.22f) + (sin(phase * 0.8) * h * 0.10f).toFloat(),
            radius = maxDim * 0.68f,
            color = ColorUtils.setAlphaComponent(primaryColor, 145)
        )
        drawBlob(
            canvas,
            cx = (w * 0.78f) + (sin(phase * 0.7 + 1.4) * w * 0.16f).toFloat(),
            cy = (h * 0.42f) + (cos(phase * 0.6 + 0.9) * h * 0.12f).toFloat(),
            radius = maxDim * 0.62f,
            color = ColorUtils.setAlphaComponent(secondaryColor, 125)
        )
        drawBlob(
            canvas,
            cx = (w * 0.48f) + (cos(phase * 0.5 + 2.6) * w * 0.14f).toFloat(),
            cy = (h * 0.78f) + (sin(phase * 0.9 + 1.1) * h * 0.10f).toFloat(),
            radius = maxDim * 0.58f,
            color = ColorUtils.setAlphaComponent(accentColor, 105)
        )
    }

    private fun drawBlob(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int) {
        val midColor = ColorUtils.setAlphaComponent(color, (Color.alpha(color) * 0.42f).toInt())
        blobPaint.shader = RadialGradient(
            cx,
            cy,
            radius.coerceAtLeast(1f),
            intArrayOf(color, midColor, Color.TRANSPARENT),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, radius, blobPaint)
    }
}
