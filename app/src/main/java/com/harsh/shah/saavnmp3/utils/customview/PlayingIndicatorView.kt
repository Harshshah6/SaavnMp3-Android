package com.harsh.shah.saavnmp3.utils.customview

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import kotlin.math.sin

/**
 * Lightweight 3-bar equalizer indicator displayed over the active playing track cover or row.
 */
class PlayingIndicatorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var barColor: Int = Color.WHITE
    private var playing: Boolean = false
    private var animStartMs: Long = SystemClock.uptimeMillis()

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = barColor
        style = Paint.Style.FILL
    }
    private val barRect = RectF()

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!playing || visibility != VISIBLE || !isAttachedToWindow) return
            invalidate()
            postOnAnimationDelayed(this, 36L)
        }
    }

    fun setBarColor(color: Int) {
        barColor = color
        barPaint.color = color
        invalidate()
    }

    fun setPlaying(isPlaying: Boolean) {
        if (playing == isPlaying) return
        playing = isPlaying
        removeCallbacks(tickRunnable)
        if (playing && visibility == VISIBLE && isAttachedToWindow) {
            animStartMs = SystemClock.uptimeMillis()
            postOnAnimation(tickRunnable)
        } else {
            invalidate()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (playing && visibility == VISIBLE) {
            postOnAnimation(tickRunnable)
        }
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val barWidth = w / 5f
        val gap = barWidth * 0.7f
        val totalBarsW = 3f * barWidth + 2f * gap
        val startX = (w - totalBarsW) / 2f
        val t = (SystemClock.uptimeMillis() - animStartMs) / 1000.0
        val corner = barWidth / 2f

        for (i in 0 until 3) {
            val fraction = if (playing) {
                0.28f + 0.68f * ((sin(t * 7.2 + i * 1.45) + 1.0) * 0.5).toFloat()
            } else {
                when (i) {
                    0 -> 0.40f
                    1 -> 0.70f
                    else -> 0.50f
                }
            }
            val barH = h * fraction
            val left = startX + i * (barWidth + gap)
            barRect.set(left, h - barH, left + barWidth, h)
            canvas.drawRoundRect(barRect, corner, corner, barPaint)
        }
    }
}
