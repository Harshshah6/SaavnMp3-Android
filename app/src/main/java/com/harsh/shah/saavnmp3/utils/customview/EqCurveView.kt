package com.harsh.shah.saavnmp3.utils.customview

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.harsh.shah.saavnmp3.utils.ThemeManager

/**
 * Interactive-style 10-band smooth frequency response curve view inspired by ViviEqualizer.
 */
class EqCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var bandGainsDb: FloatArray = FloatArray(10)
    private var dspActive: Boolean = false
    private var accentColor: Int = ThemeManager.getPrimaryColor(context)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 1.2f
        color = 0x26889994
        style = Paint.Style.STROKE
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val strokePath = Path()
    private val fillPath = Path()

    fun setBandGainsDb(gains: FloatArray, isActive: Boolean) {
        bandGainsDb = gains.copyOf()
        dspActive = isActive
        accentColor = ThemeManager.getPrimaryColor(context)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val padH = 18f * resources.displayMetrics.density
        val padV = 14f * resources.displayMetrics.density
        val drawW = (w - padH * 2f).coerceAtLeast(1f)
        val drawH = (h - padV * 2f).coerceAtLeast(1f)
        val midY = padV + drawH / 2f

        // Reference dB grid lines (+6, 0, -6)
        canvas.drawLine(padH, midY, w - padH, midY, gridPaint)
        canvas.drawLine(padH, padV + drawH * 0.25f, w - padH, padV + drawH * 0.25f, gridPaint)
        canvas.drawLine(padH, padV + drawH * 0.75f, w - padH, padV + drawH * 0.75f, gridPaint)

        val count = bandGainsDb.size.coerceAtLeast(2)
        val ptsX = FloatArray(count)
        val ptsY = FloatArray(count)
        for (i in 0 until count) {
            val fractionX = i.toFloat() / (count - 1).toFloat()
            val db = if (dspActive) bandGainsDb[i].coerceIn(-12f, 12f) else 0f
            val normalizedY = 0.5f - (db / 24f)
            ptsX[i] = padH + fractionX * drawW
            ptsY[i] = padV + normalizedY * drawH
        }

        strokePath.reset()
        fillPath.reset()
        strokePath.moveTo(ptsX[0], ptsY[0])
        fillPath.moveTo(ptsX[0], h - padV)
        fillPath.lineTo(ptsX[0], ptsY[0])

        for (i in 0 until count - 1) {
            val cx = (ptsX[i] + ptsX[i + 1]) * 0.5f
            strokePath.cubicTo(cx, ptsY[i], cx, ptsY[i + 1], ptsX[i + 1], ptsY[i + 1])
            fillPath.cubicTo(cx, ptsY[i], cx, ptsY[i + 1], ptsX[i + 1], ptsY[i + 1])
        }

        fillPath.lineTo(ptsX[count - 1], h - padV)
        fillPath.close()

        val activeTint = if (dspActive) accentColor else 0xFF889994.toInt()
        linePaint.color = activeTint
        dotPaint.color = activeTint
        fillPaint.shader = LinearGradient(
            0f,
            padV,
            0f,
            h - padV,
            ColorUtils.setAlphaComponent(activeTint, 92),
            ColorUtils.setAlphaComponent(activeTint, 6),
            Shader.TileMode.CLAMP
        )

        canvas.drawPath(fillPath, fillPaint)
        canvas.drawPath(strokePath, linePaint)

        val dotRadius = 3.2f * resources.displayMetrics.density
        for (i in 0 until count) {
            canvas.drawCircle(ptsX[i], ptsY[i], dotRadius, dotPaint)
        }
    }
}
