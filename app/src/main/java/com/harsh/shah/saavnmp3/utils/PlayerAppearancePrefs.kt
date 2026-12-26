package com.harsh.shah.saavnmp3.utils

import android.content.Context
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Persists user preferences for the Now Playing visual stage, cover shape, and editorial UI modes.
 */
object PlayerAppearancePrefs {

    private const val PREF_NAME = "melotune_player_appearance"
    private const val KEY_BACKDROP_STYLE = "backdrop_style"
    private const val KEY_COVER_STYLE = "cover_style"

    enum class BackdropStyle(val key: String, val label: String) {
        AMBIENT_MESH("ambient_mesh", "Ambient Mesh"),
        BLURRED_ART("blurred_art", "Blurred Art"),
        GRADIENT("gradient", "Palette Gradient"),
        PURE_BLACK("pure_black", "Pure Black")
    }

    enum class CoverStyle(val key: String, val label: String, val cornerDp: Float) {
        SQUIRCLE("squircle", "Squircle", 24f),
        ROUNDED_SOFT("rounded_soft", "Soft Pill", 36f),
        SHARP("sharp", "Classic Editorial", 10f),
        SPINNING_VINYL("spinning_vinyl", "Spinning Vinyl", 999f)
    }

    fun getBackdropStyle(context: Context): BackdropStyle {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BACKDROP_STYLE, null)
        return parseBackdropStyle(raw)
    }

    fun setBackdropStyle(context: Context, style: BackdropStyle) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BACKDROP_STYLE, style.key)
            .apply()
    }

    fun getCoverStyle(context: Context): CoverStyle {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COVER_STYLE, null)
        return parseCoverStyle(raw)
    }

    fun setCoverStyle(context: Context, style: CoverStyle) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_COVER_STYLE, style.key)
            .apply()
    }

    internal fun parseBackdropStyle(raw: String?): BackdropStyle {
        return BackdropStyle.entries.firstOrNull { it.key == raw } ?: BackdropStyle.AMBIENT_MESH
    }

    internal fun parseCoverStyle(raw: String?): CoverStyle {
        return CoverStyle.entries.firstOrNull { it.key == raw } ?: CoverStyle.ROUNDED_SOFT
    }

    fun getSummary(context: Context): String {
        return "${getBackdropStyle(context).label} · ${getCoverStyle(context).label}"
    }

    fun showAppearanceDialog(
        context: Context,
        onBackdropChanged: () -> Unit = {},
        onCoverChanged: () -> Unit = {}
    ) {
        val currentBg = getBackdropStyle(context)
        val currentCover = getCoverStyle(context)
        val choices = arrayOf(
            "Backdrop: Ambient Mesh${if (currentBg == BackdropStyle.AMBIENT_MESH) " ✓" else ""}",
            "Backdrop: Blurred Cover Art${if (currentBg == BackdropStyle.BLURRED_ART) " ✓" else ""}",
            "Backdrop: Palette Gradient${if (currentBg == BackdropStyle.GRADIENT) " ✓" else ""}",
            "Backdrop: Pure Black / Minimal${if (currentBg == BackdropStyle.PURE_BLACK) " ✓" else ""}",
            "Cover: Squircle${if (currentCover == CoverStyle.SQUIRCLE) " ✓" else ""}",
            "Cover: Soft Pill${if (currentCover == CoverStyle.ROUNDED_SOFT) " ✓" else ""}",
            "Cover: Classic Editorial${if (currentCover == CoverStyle.SHARP) " ✓" else ""}",
            "Cover: Spinning Vinyl Disc${if (currentCover == CoverStyle.SPINNING_VINYL) " ✓" else ""}"
        )
        MaterialAlertDialogBuilder(context)
            .setTitle("Player Theme & Cover Style")
            .setItems(choices) { _, which ->
                when (which) {
                    0 -> setBackdropStyle(context, BackdropStyle.AMBIENT_MESH)
                    1 -> setBackdropStyle(context, BackdropStyle.BLURRED_ART)
                    2 -> setBackdropStyle(context, BackdropStyle.GRADIENT)
                    3 -> setBackdropStyle(context, BackdropStyle.PURE_BLACK)
                    4 -> setCoverStyle(context, CoverStyle.SQUIRCLE)
                    5 -> setCoverStyle(context, CoverStyle.ROUNDED_SOFT)
                    6 -> setCoverStyle(context, CoverStyle.SHARP)
                    7 -> setCoverStyle(context, CoverStyle.SPINNING_VINYL)
                }
                if (which <= 3) onBackdropChanged() else onCoverChanged()
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
