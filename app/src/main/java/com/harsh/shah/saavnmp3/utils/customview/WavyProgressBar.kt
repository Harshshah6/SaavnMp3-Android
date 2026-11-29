package com.harsh.shah.saavnmp3.utils.customview

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Material 3 Expressive thin wavy progress indicator for the mini-player.
 */
class WavyProgressBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2.2f * density
        color = Color.WHITE
    }

    private val wavePath = Path()
    private val maxAmplitudePx = 1.4f * density
    private val wavelengthPx = 20f * density

    var max: Int = 1000
        set(value) {
            field = value.coerceAtLeast(1)
            invalidate()
        }

    var progress: Int = 0
        set(value) {
            field = value.coerceIn(0, max)
            invalidate()
        }

    private var phaseShift = 0f
    private var amplitudeFraction = 0f
    private var isPlayingState = false

    private var phaseAnimator: ValueAnimator? = null
    private var amplitudeAnimator: ValueAnimator? = null

    fun setWaveColor(color: Int) {
        if (activePaint.color != color) {
            activePaint.color = color
            invalidate()
        }
    }

    fun setPlaying(playing: Boolean) {
        if (isPlayingState == playing) return
        isPlayingState = playing
        amplitudeAnimator?.cancel()
        amplitudeAnimator = ValueAnimator.ofFloat(amplitudeFraction, if (playing) 1f else 0f).apply {
            duration = 250L
            addUpdateListener {
                amplitudeFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        if (playing) {
            if (phaseAnimator?.isRunning != true) {
                phaseAnimator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
                    duration = 1200L
                    repeatCount = ValueAnimator.INFINITE
                    interpolator = LinearInterpolator()
                    addUpdateListener {
                        phaseShift = it.animatedValue as Float
                        if (amplitudeFraction > 0.01f) invalidate()
                    }
                    start()
                }
            }
        } else {
            phaseAnimator?.cancel()
            phaseAnimator = null
        }
    }

    override fun onDetachedFromWindow() {
        phaseAnimator?.cancel()
        phaseAnimator = null
        amplitudeAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val ratio = (progress.toFloat() / max.coerceAtLeast(1)).coerceIn(0f, 1f)
        val endX = width * ratio
        if (endX <= 0f) return

        val centerY = height / 2f
        val currentAmplitude = maxAmplitudePx * amplitudeFraction
        if (currentAmplitude < 0.1f) {
            canvas.drawLine(0f, centerY, endX, centerY, activePaint)
            return
        }

        wavePath.reset()
        val step = 3f * density
        var x = 0f
        var first = true
        while (x <= endX) {
            val angle = (x / wavelengthPx) * (2f * PI.toFloat()) - phaseShift
            val y = centerY + sin(angle) * currentAmplitude
            if (first) {
                wavePath.moveTo(x, y)
                first = false
            } else {
                wavePath.lineTo(x, y)
            }
            x += step
        }
        val endAngle = (endX / wavelengthPx) * (2f * PI.toFloat()) - phaseShift
        wavePath.lineTo(endX, centerY + sin(endAngle) * currentAmplitude)
        canvas.drawPath(wavePath, activePaint)
    }
}
