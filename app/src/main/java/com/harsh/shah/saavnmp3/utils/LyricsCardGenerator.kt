package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import java.io.File
import java.io.FileOutputStream

/**
 * Renders selected synchronized lyric lines, song metadata, and album artwork into a shareable
 * PNG lyric card in cache and triggers the Android Share Sheet via [FileProvider].
 */
object LyricsCardGenerator {

    private const val CARD_WIDTH = 1080
    private const val CARD_HEIGHT = 1350
    private const val PADDING = 84f

    fun generateAndShare(
        context: Context,
        title: String,
        subtitle: String,
        lyricLines: List<String>,
        coverBitmap: Bitmap?,
        accentColor: Int
    ) {
        val card = renderCard(
            title = title,
            subtitle = subtitle,
            lyricLines = lyricLines,
            coverBitmap = coverBitmap,
            accentColor = accentColor
        )
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        // Keep only the latest generated card file in cache
        dir.listFiles()?.forEach { it.delete() }
        val outFile = File(dir, "melotune_lyric_card_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            card.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        card.recycle()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "${lyricLines.joinToString("\n")}\n\n— $title ($subtitle) · Melotune")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Lyric Card"))
    }

    internal fun renderCard(
        title: String,
        subtitle: String,
        lyricLines: List<String>,
        coverBitmap: Bitmap?,
        accentColor: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val baseAccent = if (accentColor == 0 || accentColor == Color.BLACK) {
            Color.rgb(29, 185, 84)
        } else {
            accentColor
        }
        val topBg = ColorUtils.blendARGB(baseAccent, Color.rgb(16, 20, 24), 0.35f)
        val bottomBg = ColorUtils.blendARGB(baseAccent, Color.BLACK, 0.80f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, CARD_WIDTH * 0.4f, CARD_HEIGHT.toFloat(),
                intArrayOf(topBg, ColorUtils.blendARGB(topBg, bottomBg, 0.55f), bottomBg),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // Subtle inner card container
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(42, 255, 255, 255)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(64, 255, 255, 255)
        }
        val cardRect = RectF(44f, 44f, CARD_WIDTH - 44f, CARD_HEIGHT - 44f)
        canvas.drawRoundRect(cardRect, 48f, 48f, glassPaint)
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        // Header: cover thumbnail + title + artist
        val artSize = 152f
        val artLeft = PADDING
        val artTop = PADDING + 10f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        if (coverBitmap != null && !coverBitmap.isRecycled) {
            val saveCount = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(artRect, 26f, 26f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(
                coverBitmap,
                Rect(0, 0, coverBitmap.width, coverBitmap.height),
                artRect,
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            canvas.restoreToCount(saveCount)
        } else {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.blendARGB(baseAccent, Color.WHITE, 0.2f)
            }
            canvas.drawRoundRect(artRect, 26f, 26f, fallbackPaint)
        }

        val textStart = artLeft + artSize + 36f
        val headerTextWidth = (CARD_WIDTH - PADDING - textStart).toInt().coerceAtLeast(200)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 255, 255, 255)
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val titleLayout = StaticLayout.Builder.obtain(
            title.ifBlank { "Melotune" },
            0,
            title.ifBlank { "Melotune" }.length,
            titlePaint,
            headerTextWidth
        ).setMaxLines(2).build()
        canvas.save()
        canvas.translate(textStart, artTop + 16f)
        titleLayout.draw(canvas)
        canvas.restore()

        val subtitleLayout = StaticLayout.Builder.obtain(
            subtitle,
            0,
            subtitle.length,
            subtitlePaint,
            headerTextWidth
        ).setMaxLines(2).build()
        canvas.save()
        canvas.translate(textStart, artTop + 26f + titleLayout.height)
        subtitleLayout.draw(canvas)
        canvas.restore()

        // Lyric block centered vertically in remaining card area
        val bodyText = lyricLines.joinToString("\n\n").trim()
        val bodyWidth = (CARD_WIDTH - PADDING * 2).toInt()
        val bodyTextSize = when {
            bodyText.length > 220 -> 42f
            bodyText.length > 130 -> 50f
            else -> 58f
        }
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = bodyTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val quoteLayout = StaticLayout.Builder.obtain(
            bodyText, 0, bodyText.length, lyricPaint, bodyWidth
        ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.08f)
            .setMaxLines(9)
            .build()

        val topContentY = artTop + artSize + 64f
        val bottomFooterY = CARD_HEIGHT - PADDING - 48f
        val availableHeight = (bottomFooterY - topContentY).coerceAtLeast(120f)
        val lyricY = topContentY + ((availableHeight - quoteLayout.height) * 0.42f).coerceAtLeast(0f)

        val quoteMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 255, 255, 255)
            textSize = 110f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("“", PADDING - 8f, (lyricY - 12f).coerceAtLeast(topContentY + 30f), quoteMarkPaint)

        canvas.save()
        canvas.translate(PADDING, lyricY)
        quoteLayout.draw(canvas)
        canvas.restore()

        // Brand footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255)
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Melotune", PADDING, CARD_HEIGHT - PADDING, footerPaint)
        return bitmap
    }
}
