package com.harsh.shah.saavnmp3.utils.customview

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.animation.LinearInterpolator
import androidx.appcompat.widget.AppCompatSeekBar
import kotlin.math.PI
import kotlin.math.sin

/**
 * Material 3 Expressive Wavy SeekBar for media playback.
 * Renders an animated sine-wave active track when playing that smoothly
 * flattens into a straight line when paused, paired with an M3 pill thumb.
 */
class WavySeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.seekBarStyle
) : AppCompatSeekBar(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f * density
    }

    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f * density
    }

    private val bufferedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f * density
    }

    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val wavePath = Path()

    private val maxAmplitudePx = 3.0f * density
    private val wavelengthPx = 28f * density
    private val thumbWidthPx = 4.5f * density
    private val thumbHeightPx = 18f * density
    private val thumbGapPx = 5f * density

    private var phaseShift = 0f
    private var amplitudeFraction = 0f
    private var isPlayingState = false
    private var isDragging = false

    private var activeColor: Int = Color.WHITE
    private var thumbColor: Int = Color.WHITE

    private var phaseAnimator: ValueAnimator? = null
    private var amplitudeAnimator: ValueAnimator? = null

    init {
        progressTintList?.defaultColor?.let { activeColor = it }
        thumbTintList?.defaultColor?.let { thumbColor = it }
    }

    override fun setProgressTintList(tint: ColorStateList?) {
        super.setProgressTintList(tint)
        tint?.defaultColor?.let {
            activeColor = it
            invalidate()
        }
    }

    override fun setThumbTintList(tint: ColorStateList?) {
        super.setThumbTintList(tint)
        tint?.defaultColor?.let {
            thumbColor = it
            invalidate()
        }
    }

    fun setPlaying(playing: Boolean) {
        if (isPlayingState == playing) return
        isPlayingState = playing
        animateAmplitude(if (playing) 1f else 0f)
        if (playing) {
            startPhaseAnimation()
        } else {
            stopPhaseAnimation()
        }
    }

    private fun animateAmplitude(target: Float) {
        amplitudeAnimator?.cancel()
        amplitudeAnimator = ValueAnimator.ofFloat(amplitudeFraction, target).apply {
            duration = 280L
            addUpdateListener {
                amplitudeFraction = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun startPhaseAnimation() {
        if (phaseAnimator?.isRunning == true) return
        phaseAnimator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phaseShift = it.animatedValue as Float
                if (amplitudeFraction > 0.01f) {
                    invalidate()
                }
            }
            start()
        }
    }

    private fun stopPhaseAnimation() {
        phaseAnimator?.cancel()
        phaseAnimator = null
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isPlayingState) {
            startPhaseAnimation()
        }
    }

    override fun onDetachedFromWindow() {
        stopPhaseAnimation()
        amplitudeAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDragging = true
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    @Synchronized
    override fun onDraw(canvas: Canvas) {
        val trackLeft = paddingLeft.toFloat() + thumbWidthPx
        val trackRight = (width - paddingRight).toFloat() - thumbWidthPx
        val trackWidth = (trackRight - trackLeft).coerceAtLeast(1f)
        val centerY = height / 2f

        val maxVal = max.coerceAtLeast(1)
        val progressRatio = (progress.toFloat() / maxVal).coerceIn(0f, 1f)
        val secondaryRatio = (secondaryProgress.toFloat() / maxVal).coerceIn(0f, 1f)

        val thumbX = trackLeft + trackWidth * progressRatio
        val secondaryX = trackLeft + trackWidth * secondaryRatio

        // Colors
        activePaint.color = activeColor
        thumbPaint.color = thumbColor
        inactivePaint.color = Color.argb(
            60,
            Color.red(activeColor),
            Color.green(activeColor),
            Color.blue(activeColor)
        )
        bufferedPaint.color = Color.argb(
            115,
            Color.red(activeColor),
            Color.green(activeColor),
            Color.blue(activeColor)
        )

        val inactiveStart = (thumbX + thumbGapPx).coerceAtMost(trackRight)
        if (inactiveStart < trackRight) {
            canvas.drawLine(inactiveStart, centerY, trackRight, centerY, inactivePaint)
            if (secondaryX > inactiveStart) {
                canvas.drawLine(
                    inactiveStart,
                    centerY,
                    secondaryX.coerceAtMost(trackRight),
                    centerY,
                    bufferedPaint
                )
            }
        }

        val activeEnd = (thumbX - thumbGapPx).coerceAtLeast(trackLeft)
        if (activeEnd > trackLeft) {
            val currentAmplitude = maxAmplitudePx * amplitudeFraction
            if (currentAmplitude < 0.15f) {
                canvas.drawLine(trackLeft, centerY, activeEnd, centerY, activePaint)
            } else {
                wavePath.reset()
                val step = 3f * density
                var x = trackLeft
                var first = true
                while (x <= activeEnd) {
                    val angle = ((x - trackLeft) / wavelengthPx) * (2f * PI.toFloat()) - phaseShift
                    val y = centerY + sin(angle) * currentAmplitude
                    if (first) {
                        wavePath.moveTo(x, y)
                        first = false
                    } else {
                        wavePath.lineTo(x, y)
                    }
                    x += step
                }
                val endAngle = ((activeEnd - trackLeft) / wavelengthPx) * (2f * PI.toFloat()) - phaseShift
                wavePath.lineTo(activeEnd, centerY + sin(endAngle) * currentAmplitude)
                canvas.drawPath(wavePath, activePaint)
            }
        }

        // Material 3 Expressive vertical pill thumb
        val currentThumbWidth = if (isDragging) thumbWidthPx * 1.35f else thumbWidthPx
        val currentThumbHeight = if (isDragging) thumbHeightPx * 1.15f else thumbHeightPx
        val halfW = currentThumbWidth / 2f
        val halfH = currentThumbHeight / 2f
        val radius = halfW
        canvas.drawRoundRect(
            thumbX - halfW,
            centerY - halfH,
            thumbX + halfW,
            centerY + halfH,
            radius,
            radius,
            thumbPaint
        )
    }
}
