package com.harsh.shah.saavnmp3.utils.customview

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.Choreographer
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatSeekBar
import com.harsh.shah.saavnmp3.utils.AudioWaveformAnalyzer
import kotlin.math.abs

/**
 * Interactive real-time audio frequency waveform SeekBar.
 * Renders vertical capsule bars driven by live PCM FFT + track RMS data from
 * [AudioWaveformAnalyzer], paired with a crisp vertical pill playhead matching
 * modern media waveform scrubbers.
 */
class WaveformSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.seekBarStyle
) : AppCompatSeekBar(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val barRect = RectF()
    private val thumbRect = RectF()

    private var activeColor: Int = Color.WHITE
    private var thumbColor: Int = Color.WHITE
    private var isPlayingState = false
    private var isDragging = false

    private val barCount = AudioWaveformAnalyzer.BAR_COUNT
    private val targetBars = FloatArray(barCount) { 0.12f }
    private val displayBars = FloatArray(barCount) { 0.12f }

    private val minHalfHeightPx = 1.6f * density
    private val thumbBaseHalfHeightPx = 12.5f * density
    private val thumbBaseHalfWidthPx = 2.1f * density
    private val thumbClearancePx = 3.5f * density

    private var frameCallbackPosted = false
    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            frameCallbackPosted = false
            if (!isAttachedToWindow) return

            val progressFrac = if (max > 0) (progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
            if (isPlayingState) {
                AudioWaveformAnalyzer.recordEnvelopeAt(progressFrac)
                AudioWaveformAnalyzer.copyWaveformBars(targetBars, progressFrac)
            }

            var needsMoreFrames = isPlayingState
            val lerpRate = if (isPlayingState) 0.28f else 0.16f
            for (i in 0 until barCount) {
                val desired = if (isPlayingState) targetBars[i] else (targetBars[i] * 0.45f).coerceAtLeast(0.10f)
                val diff = desired - displayBars[i]
                if (abs(diff) > 0.004f) {
                    displayBars[i] += diff * lerpRate
                    needsMoreFrames = true
                } else {
                    displayBars[i] = desired
                }
            }

            invalidate()
            if (needsMoreFrames) {
                scheduleNextFrame()
            }
        }
    }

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
        scheduleNextFrame()
    }

    private fun scheduleNextFrame() {
        if (!frameCallbackPosted && isAttachedToWindow) {
            frameCallbackPosted = true
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val progressFrac = if (max > 0) (progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
        AudioWaveformAnalyzer.copyWaveformBars(targetBars, progressFrac)
        scheduleNextFrame()
    }

    override fun onDetachedFromWindow() {
        if (frameCallbackPosted) {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
            frameCallbackPosted = false
        }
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
        val availableWidth = width - paddingLeft - paddingRight
        val availableHeight = height - paddingTop - paddingBottom
        if (availableWidth <= 0 || availableHeight <= 0) return

        val startX = paddingLeft.toFloat()
        val centerY = paddingTop + availableHeight / 2f

        val progressRatio = if (max > 0) (progress.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f
        val bufferedRatio = if (max > 0) (secondaryProgress.toFloat() / max.toFloat()).coerceIn(0f, 1f) else 0f

        val thumbX = startX + availableWidth * progressRatio
        val bufferedX = startX + availableWidth * bufferedRatio

        val maxBarHalfHeight = (availableHeight / 2f - 3f * density).coerceAtLeast(minHalfHeightPx)
        val slotWidth = availableWidth.toFloat() / barCount.toFloat()
        val barWidth = (slotWidth * 0.46f).coerceIn(1.6f * density, 3.0f * density)
        val barCorner = barWidth / 2f

        val playedColor = activeColor
        val bufferedColor = withAlpha(activeColor, 0.42f)
        val unplayedColor = withAlpha(activeColor, 0.24f)

        val thumbHalfW = if (isDragging) thumbBaseHalfWidthPx * 1.25f else thumbBaseHalfWidthPx
        val thumbHalfH = if (isDragging) (thumbBaseHalfHeightPx * 1.15f).coerceAtMost(availableHeight / 2f) else thumbBaseHalfHeightPx.coerceAtMost(availableHeight / 2f)

        for (i in 0 until barCount) {
            val barCenterX = startX + (i + 0.5f) * slotWidth
            if (abs(barCenterX - thumbX) < thumbHalfW + thumbClearancePx) {
                continue
            }

            val amp = displayBars[i].coerceIn(0.08f, 1f)
            val halfH = minHalfHeightPx + (maxBarHalfHeight - minHalfHeightPx) * amp

            barPaint.color = when {
                barCenterX <= thumbX -> playedColor
                barCenterX <= bufferedX -> bufferedColor
                else -> unplayedColor
            }

            barRect.set(
                barCenterX - barWidth / 2f,
                centerY - halfH,
                barCenterX + barWidth / 2f,
                centerY + halfH
            )
            canvas.drawRoundRect(barRect, barCorner, barCorner, barPaint)
        }

        thumbPaint.color = thumbColor
        thumbRect.set(
            thumbX - thumbHalfW,
            centerY - thumbHalfH,
            thumbX + thumbHalfW,
            centerY + thumbHalfH
        )
        canvas.drawRoundRect(thumbRect, thumbHalfW, thumbHalfW, thumbPaint)
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
