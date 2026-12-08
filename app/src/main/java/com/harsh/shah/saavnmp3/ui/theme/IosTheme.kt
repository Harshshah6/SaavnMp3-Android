package com.harsh.shah.saavnmp3.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.haptics.rememberIosHaptics
import com.harsh.shah.saavnmp3.utils.ThemeManager

val MelotuneFontFamily = FontFamily(
    Font(R.font.avenir_next_light, FontWeight.Light),
    Font(R.font.avenir_next_regular, FontWeight.Normal),
    Font(R.font.avenir_next_regular, FontWeight.Medium),
    Font(R.font.avenir_next_bold, FontWeight.SemiBold),
    Font(R.font.avenir_next_bold, FontWeight.Bold)
)

@Immutable
data class IosColors(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val background: Color,
    val secondaryBackground: Color,
    val tertiaryBackground: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val separator: Color,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassStroke: Color,
    val destructive: Color,
    val systemGreen: Color,
    val systemOrange: Color
)

val LocalIosColors = staticCompositionLocalOf {
    buildIosColors(
        isDark = true,
        isAmoled = false,
        palette = "crimson",
        dynamicAccent = null
    )
}

fun buildIosColors(
    isDark: Boolean,
    isAmoled: Boolean,
    palette: String,
    dynamicAccent: Color? = null
): IosColors {
    val accent = dynamicAccent ?: when (palette) {
        "ocean" -> if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
        "purple" -> if (isDark) Color(0xFFBF5AF2) else Color(0xFFAF52DE)
        "crimson" -> if (isDark) Color(0xFFFF375F) else Color(0xFFFA2D48)
        "amber" -> if (isDark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
        // Default emerald -> Apple-inspired lush mint/emerald
        else -> if (isDark) Color(0xFF30D158) else Color(0xFF00A859)
    }

    val lum = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
    val onAccent = if (lum > 0.52f) Color(0xFF080A0C) else Color.White
    val accentSoft = accent.copy(alpha = if (isDark) 0.20f else 0.14f)

    return if (isDark) {
        val bg = if (isAmoled) Color(0xFF000000) else Color(0xFF0A0A0E)
        val secBg = if (isAmoled) Color(0xFF121215) else Color(0xFF161618)
        val terBg = if (isAmoled) Color(0xFF1E1E22) else Color(0xFF26262A)
        IosColors(
            isDark = true,
            isAmoled = isAmoled,
            accent = accent,
            onAccent = onAccent,
            accentSoft = accentSoft,
            background = bg,
            secondaryBackground = secBg,
            tertiaryBackground = terBg,
            label = Color(0xFFFFFFFF),
            secondaryLabel = Color(0xFFEBEBF5).copy(alpha = 0.68f),
            tertiaryLabel = Color(0xFFEBEBF5).copy(alpha = 0.38f),
            separator = Color(0xFF545458).copy(alpha = 0.42f),
            glassSurface = if (isAmoled) Color(0xFF16161B).copy(alpha = 0.84f) else Color(0xFF1C1C22).copy(alpha = 0.84f),
            glassSurfaceElevated = Color(0xFF222229).copy(alpha = 0.90f),
            glassStroke = Color.White.copy(alpha = 0.18f),
            destructive = Color(0xFFFF453A),
            systemGreen = Color(0xFF30D158),
            systemOrange = Color(0xFFFF9F0A)
        )
    } else {
        IosColors(
            isDark = false,
            isAmoled = false,
            accent = accent,
            onAccent = onAccent,
            accentSoft = accentSoft,
            background = Color(0xFFF2F2F7),
            secondaryBackground = Color(0xFFFFFFFF),
            tertiaryBackground = Color(0xFFE5E5EA),
            label = Color(0xFF000000),
            secondaryLabel = Color(0xFF3C3C43).copy(alpha = 0.65f),
            tertiaryLabel = Color(0xFF3C3C43).copy(alpha = 0.38f),
            separator = Color(0xFF3C3C43).copy(alpha = 0.14f),
            glassSurface = Color.White.copy(alpha = 0.86f),
            glassSurfaceElevated = Color.White.copy(alpha = 0.92f),
            glassStroke = Color.White.copy(alpha = 0.90f),
            destructive = Color(0xFFFF3B30),
            systemGreen = Color(0xFF34C759),
            systemOrange = Color(0xFFFF9500)
        )
    }
}

private val IosTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MelotuneFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp
    )
)

fun resolveIsDark(context: Context, systemDark: Boolean): Boolean {
    return when (ThemeManager.getThemeMode(context)) {
        "dark" -> true
        "light" -> false
        else -> {
            val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (uiMode != Configuration.UI_MODE_NIGHT_UNDEFINED) {
                uiMode == Configuration.UI_MODE_NIGHT_YES
            } else {
                systemDark
            }
        }
    }
}

@Composable
fun MelotuneIosTheme(
    darkOverride: Boolean? = null,
    forceTransparentBars: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val isDark = darkOverride ?: resolveIsDark(context, systemDark)
    val isAmoled = ThemeManager.isAmoledEnabled(context)
    val palette = ThemeManager.getThemePalette(context)
    val useDynamic = ThemeManager.isDynamicColorEnabled(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val dynamicScheme = if (useDynamic) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null

    val iosColors = buildIosColors(
        isDark = isDark,
        isAmoled = isAmoled,
        palette = palette,
        dynamicAccent = dynamicScheme?.primary
    )

    val m3Scheme = if (isDark) {
        darkColorScheme(
            primary = iosColors.accent,
            onPrimary = iosColors.onAccent,
            background = iosColors.background,
            onBackground = iosColors.label,
            surface = iosColors.secondaryBackground,
            onSurface = iosColors.label,
            surfaceVariant = iosColors.tertiaryBackground,
            onSurfaceVariant = iosColors.secondaryLabel,
            outline = iosColors.separator,
            error = iosColors.destructive
        )
    } else {
        lightColorScheme(
            primary = iosColors.accent,
            onPrimary = iosColors.onAccent,
            background = iosColors.background,
            onBackground = iosColors.label,
            surface = iosColors.secondaryBackground,
            onSurface = iosColors.label,
            surfaceVariant = iosColors.tertiaryBackground,
            onSurfaceVariant = iosColors.secondaryLabel,
            outline = iosColors.separator,
            error = iosColors.destructive
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                if (forceTransparentBars) {
                    WindowCompat.setDecorFitsSystemWindows(window, false)
                    @Suppress("DEPRECATION")
                    window.statusBarColor = Color.Transparent.toArgb()
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = Color.Transparent.toArgb()
                }
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    val haptics = rememberIosHaptics()

    CompositionLocalProvider(
        LocalIosColors provides iosColors,
        LocalIosHaptics provides haptics
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = IosTypography,
            content = content
        )
    }
}

object IosTheme {
    val colors: IosColors
        @Composable get() = LocalIosColors.current
}
