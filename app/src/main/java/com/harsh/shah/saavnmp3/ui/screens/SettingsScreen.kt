package com.harsh.shah.saavnmp3.ui.screens

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Explicit
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.android.material.color.DynamicColors
import com.harsh.shah.saavnmp3.BuildConfig
import com.harsh.shah.saavnmp3.activities.AboutActivity
import com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.ServerConfig
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.LiquidAlertDialog
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidModalSheet
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LiquidSegmentedControl
import com.harsh.shah.saavnmp3.ui.components.LiquidToggle
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.SleepTimerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import org.json.JSONObject

private data class AccentOption(val key: String, val label: String, val color: Color)

private val ACCENT_OPTIONS = listOf(
    AccentOption("emerald", "Emerald", Color(0xFF30D158)),
    AccentOption("crimson", "Apple Rose", Color(0xFFFA2D48)),
    AccentOption("ocean", "iOS Blue", Color(0xFF007AFF)),
    AccentOption("purple", "Violet", Color(0xFFAF52DE)),
    AccentOption("amber", "Amber", Color(0xFFFF9500))
)

@Composable
fun SettingsScreen(
    bottomPadding: Dp,
    onThemeChanged: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current
    val settingsPrefs = remember { SettingsSharedPrefManager(context) }
    val appPrefs = remember { SharedPreferenceManager.getInstance(context) }

    var downloadOverCellular by remember { mutableStateOf(settingsPrefs.downloadOverCellular) }
    var highQualityTrack by remember { mutableStateOf(settingsPrefs.highQualityTrack) }
    var storeInCache by remember { mutableStateOf(settingsPrefs.storeInCache) }
    var explicit by remember { mutableStateOf(settingsPrefs.explicit) }
    var playInBackground by remember { mutableStateOf(settingsPrefs.playInBackground) }
    var autoplayEnabled by remember { mutableStateOf(appPrefs.isAutoplayEnabled) }
    var gesturesEnabled by remember { mutableStateOf(settingsPrefs.gesturesEnabled) }
    var tapAlbumLyrics by remember { mutableStateOf(settingsPrefs.tapAlbumLyricsToggle) }
    var autoplayOnCar by remember { mutableStateOf(settingsPrefs.autoplayOnCarConnect) }
    var autoFailover by remember { mutableStateOf(ServerConfig.isAutoFailoverEnabled(context)) }
    var serverSummary by remember { mutableStateOf(ServerConfig.getPrimaryBaseUrl(context)) }

    val themeModes = listOf("system", "light", "dark")
    var selectedThemeIdx by remember {
        mutableIntStateOf(themeModes.indexOf(ThemeManager.getThemeMode(context)).coerceAtLeast(0))
    }
    var dynamicColor by remember { mutableStateOf(ThemeManager.isDynamicColorEnabled(context)) }
    var selectedPalette by remember { mutableStateOf(ThemeManager.getThemePalette(context)) }
    var amoledMode by remember { mutableStateOf(ThemeManager.isAmoledEnabled(context)) }

    var sleepTimerActive by remember { mutableStateOf(SleepTimerManager.isTimerActive) }
    var sleepTimerRemaining by remember {
        mutableStateOf(
            if (SleepTimerManager.isTimerActive) SleepTimerManager.getFormattedRemainingTime() else ""
        )
    }

    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = object : SleepTimerManager.SleepTimerListener {
            override fun onTimerTick(remainingSeconds: Long) {
                sleepTimerActive = SleepTimerManager.isTimerActive
                sleepTimerRemaining = SleepTimerManager.getFormattedRemainingTime()
            }

            override fun onTimerFinished() {
                sleepTimerActive = false
                sleepTimerRemaining = ""
            }

            override fun onTimerCancelled() {
                sleepTimerActive = false
                sleepTimerRemaining = ""
            }
        }
        SleepTimerManager.addListener(listener)
        onDispose { SleepTimerManager.removeListener(listener) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        item(key = "settings_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    LiquidIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                        contentDescription = "Back",
                        onClick = onBack,
                        backdrop = backdrop
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displayLarge,
                    color = colors.label
                )
            }
        }

        // Appearance Section
        item(key = "sec_appearance") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IosGroupedSection(header = "Appearance") {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Theme Mode",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = colors.label
                        )
                        Spacer(Modifier.height(10.dp))
                        LiquidSegmentedControl(
                            items = listOf("System", "Light", "Dark"),
                            selectedIndex = selectedThemeIdx,
                            onSelect = { idx ->
                                selectedThemeIdx = idx
                                val mode = themeModes[idx]
                                settingsPrefs.theme = mode
                                ThemeManager.setThemeMode(context, mode)
                                onThemeChanged()
                            },
                            backdrop = backdrop
                        )
                    }

                    if (DynamicColors.isDynamicColorAvailable()) {
                        IosGroupedRow(
                            title = "Material You Accent",
                            subtitle = "Match system wallpaper palette",
                            icon = Icons.Rounded.ColorLens,
                            iconBackground = Color(0xFF5E5CE6),
                            trailing = {
                                LiquidToggle(
                                    checked = dynamicColor,
                                    onCheckedChange = { enabled ->
                                        dynamicColor = enabled
                                        ThemeManager.setDynamicColorEnabled(context, enabled)
                                        onThemeChanged()
                                    },
                                    backdrop = backdrop
                                )
                            }
                        )
                    }

                    if (!dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "Accent Tint",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.label,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ACCENT_OPTIONS.forEach { opt ->
                                    val active = selectedPalette == opt.key
                                    Row(
                                        modifier = Modifier
                                            .clip(Capsule())
                                            .background(if (active) opt.color.copy(alpha = 0.18f) else colors.tertiaryBackground)
                                            .border(
                                                if (active) 1.2.dp else 0.5.dp,
                                                if (active) opt.color else colors.separator,
                                                Capsule()
                                            )
                                            .clickable {
                                                haptics.tick()
                                                selectedPalette = opt.key
                                                ThemeManager.setThemePalette(context, opt.key)
                                                onThemeChanged()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(opt.color)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = opt.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = colors.label
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IosGroupedRow(
                        title = "AMOLED Pure Black",
                        subtitle = "True #000000 canvas in Dark mode",
                        icon = Icons.Rounded.Contrast,
                        iconBackground = Color(0xFF1C1C1E),
                        showDivider = false,
                        trailing = {
                            LiquidToggle(
                                checked = amoledMode,
                                onCheckedChange = { enabled ->
                                    amoledMode = enabled
                                    ThemeManager.setAmoledEnabled(context, enabled)
                                    onThemeChanged()
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // Playback & Audio
        item(key = "sec_playback") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IosGroupedSection(header = "Audio & Playback") {
                    IosGroupedRow(
                        title = "Track quality",
                        subtitle = if (highQualityTrack) "Highest bitrate audio streaming" else "Balanced data-saving bitrate",
                        icon = Icons.Rounded.Tune,
                        iconBackground = Color(0xFF30D158),
                        trailing = {
                            Text(
                                text = if (highQualityTrack) "320kbps ⌄" else "160kbps ⌄",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.accent
                            )
                        },
                        onClick = {
                            val next = !highQualityTrack
                            highQualityTrack = next
                            settingsPrefs.highQualityTrack = next
                            MusicPlayerManager.setTrackQuality(if (next) "320kbps" else "160kbps")
                        }
                    )
                    IosGroupedRow(
                        title = "High Quality (320 kbps)",
                        subtitle = "Lossless-grade AAC streaming & downloads",
                        icon = Icons.Rounded.HighQuality,
                        iconBackground = Color(0xFFFF2D55),
                        trailing = {
                            LiquidToggle(
                                checked = highQualityTrack,
                                onCheckedChange = { checked ->
                                    highQualityTrack = checked
                                    settingsPrefs.highQualityTrack = checked
                                    MusicPlayerManager.setTrackQuality(if (checked) "320kbps" else "160kbps")
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Autoplay Similar Tracks",
                        subtitle = "Queue smart recommendations when queue ends",
                        icon = Icons.Rounded.AutoAwesome,
                        iconBackground = Color(0xFFAF52DE),
                        trailing = {
                            LiquidToggle(
                                checked = autoplayEnabled,
                                onCheckedChange = { checked ->
                                    autoplayEnabled = checked
                                    appPrefs.isAutoplayEnabled = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Background Playback",
                        subtitle = "Keep audio playing when minimized",
                        icon = Icons.Rounded.PlayCircle,
                        iconBackground = Color(0xFF30D158),
                        trailing = {
                            LiquidToggle(
                                checked = playInBackground,
                                onCheckedChange = { checked ->
                                    playInBackground = checked
                                    settingsPrefs.playInBackground = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Explicit Content",
                        subtitle = "Include explicit tracks in search & home",
                        icon = Icons.Rounded.Explicit,
                        iconBackground = Color(0xFFFF9500),
                        trailing = {
                            LiquidToggle(
                                checked = explicit,
                                onCheckedChange = { checked ->
                                    explicit = checked
                                    settingsPrefs.explicit = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Sleep Timer",
                        subtitle = if (sleepTimerActive) "Active: $sleepTimerRemaining remaining" else "Automatically pause playback",
                        icon = Icons.Rounded.Bedtime,
                        iconBackground = Color(0xFF5E5CE6),
                        showChevron = true,
                        showDivider = false,
                        onClick = { showSleepTimerSheet = true }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // Gestures & Car
        item(key = "sec_gestures") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IosGroupedSection(header = "Controls & Android Auto") {
                    IosGroupedRow(
                        title = "Now Playing Gestures",
                        subtitle = "Swipe down to dismiss, horizontal to skip",
                        icon = Icons.Rounded.Gesture,
                        iconBackground = Color(0xFF0A84FF),
                        trailing = {
                            LiquidToggle(
                                checked = gesturesEnabled,
                                onCheckedChange = { checked ->
                                    gesturesEnabled = checked
                                    settingsPrefs.gesturesEnabled = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Tap Artwork for Lyrics",
                        subtitle = "Quickly flip between cover and synced lyrics",
                        icon = Icons.Rounded.Lyrics,
                        iconBackground = Color(0xFFFF375F),
                        trailing = {
                            LiquidToggle(
                                checked = tapAlbumLyrics,
                                onCheckedChange = { checked ->
                                    tapAlbumLyrics = checked
                                    settingsPrefs.tapAlbumLyricsToggle = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Autoplay on Android Auto",
                        subtitle = "Resume music when connecting to car",
                        icon = Icons.Rounded.DirectionsCar,
                        iconBackground = Color(0xFF32ADE6),
                        showDivider = false,
                        trailing = {
                            LiquidToggle(
                                checked = autoplayOnCar,
                                onCheckedChange = { checked ->
                                    autoplayOnCar = checked
                                    settingsPrefs.autoplayOnCarConnect = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // Network & Storage
        item(key = "sec_network") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IosGroupedSection(header = "Network & Storage") {
                    IosGroupedRow(
                        title = "Download over Cellular",
                        subtitle = "Allow downloads when not on Wi-Fi",
                        icon = Icons.Rounded.SignalCellularAlt,
                        iconBackground = Color(0xFF34C759),
                        trailing = {
                            LiquidToggle(
                                checked = downloadOverCellular,
                                onCheckedChange = { checked ->
                                    downloadOverCellular = checked
                                    settingsPrefs.downloadOverCellular = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Cache Audio Streams",
                        subtitle = "Speed up replay of recent songs",
                        icon = Icons.Rounded.Cached,
                        iconBackground = Color(0xFF00C7BE),
                        trailing = {
                            LiquidToggle(
                                checked = storeInCache,
                                onCheckedChange = { checked ->
                                    storeInCache = checked
                                    settingsPrefs.storeInCache = checked
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "Automatic Server Failover",
                        subtitle = "Switch to backup API if primary fails",
                        icon = Icons.Rounded.CloudSync,
                        iconBackground = Color(0xFF007AFF),
                        trailing = {
                            LiquidToggle(
                                checked = autoFailover,
                                onCheckedChange = { checked ->
                                    autoFailover = checked
                                    ServerConfig.setAutoFailoverEnabled(context, checked)
                                },
                                backdrop = backdrop
                            )
                        }
                    )
                    IosGroupedRow(
                        title = "API Server & Fallback",
                        subtitle = serverSummary,
                        icon = Icons.Rounded.Dns,
                        iconBackground = Color(0xFF5856D6),
                        showChevron = true,
                        onClick = { showServerDialog = true }
                    )
                    IosGroupedRow(
                        title = "Clear Cache",
                        subtitle = "Preserves playlists, likes, and downloads",
                        icon = Icons.Rounded.CleaningServices,
                        iconBackground = Color(0xFFFF453A),
                        titleColor = colors.destructive,
                        showDivider = false,
                        onClick = { showClearCacheDialog = true }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // About
        item(key = "sec_about") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                IosGroupedSection(header = "Melotune") {
                    IosGroupedRow(
                        title = "About Melotune",
                        subtitle = "Version ${BuildConfig.VERSION_NAME} • Contributors & Links",
                        icon = Icons.Rounded.Info,
                        iconBackground = colors.accent,
                        showChevron = true,
                        showDivider = false,
                        onClick = {
                            context.startActivity(Intent(context, AboutActivity::class.java))
                        }
                    )
                }
            }
        }
    }

    if (showSleepTimerSheet) {
        LiquidSleepTimerSheet(onDismiss = { showSleepTimerSheet = false })
    }

    if (showServerDialog) {
        LiquidServerConfigDialog(
            onDismiss = {
                serverSummary = ServerConfig.getPrimaryBaseUrl(context)
                autoFailover = ServerConfig.isAutoFailoverEnabled(context)
                showServerDialog = false
            }
        )
    }

    if (showClearCacheDialog) {
        LiquidAlertDialog(
            title = "Clear Cache",
            message = "Are you sure you want to clear all cached search & metadata? Your saved playlists and liked songs will be preserved.",
            confirmText = "Clear",
            isDestructive = true,
            onDismiss = { showClearCacheDialog = false },
            onConfirm = {
                showClearCacheDialog = false
                appPrefs.clearCacheAsync(context) {
                    Toast.makeText(context, "Cache cleared successfully", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun LiquidSleepTimerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current

    var isActive by remember { mutableStateOf(SleepTimerManager.isTimerActive) }
    var remainingText by remember {
        mutableStateOf(if (SleepTimerManager.isTimerActive) SleepTimerManager.getFormattedRemainingTime() else "")
    }

    DisposableEffect(Unit) {
        val listener = object : SleepTimerManager.SleepTimerListener {
            override fun onTimerTick(remainingSeconds: Long) {
                isActive = SleepTimerManager.isTimerActive
                remainingText = SleepTimerManager.getFormattedRemainingTime()
            }
            override fun onTimerFinished() {
                isActive = false
                remainingText = ""
            }
            override fun onTimerCancelled() {
                isActive = false
                remainingText = ""
            }
        }
        SleepTimerManager.addListener(listener)
        onDispose { SleepTimerManager.removeListener(listener) }
    }

    LiquidModalSheet(onDismiss = onDismiss, backdrop = backdrop) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text("Sleep Timer", style = MaterialTheme.typography.headlineMedium, color = colors.label)
            Text(
                text = if (isActive) "Playback pauses in $remainingText" else "Stop music automatically after a set duration",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondaryLabel
            )
            Spacer(Modifier.height(14.dp))

            if (isActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(18.dp))
                        .background(colors.accentSoft)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("ACTIVE TIMER", style = MaterialTheme.typography.labelSmall, color = colors.accent)
                        Text(remainingText, style = MaterialTheme.typography.headlineMedium, color = colors.label)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidPillButton(
                            onClick = { SleepTimerManager.addMinutes(5) },
                            backdrop = backdrop,
                            height = 36.dp,
                            horizontalPadding = 12.dp
                        ) {
                            Text("+5m", style = MaterialTheme.typography.labelMedium, color = colors.label)
                        }
                        LiquidPillButton(
                            onClick = {
                                SleepTimerManager.cancelTimer()
                                haptics.reject()
                                Toast.makeText(context, "Sleep timer turned off", Toast.LENGTH_SHORT).show()
                            },
                            backdrop = backdrop,
                            height = 36.dp,
                            horizontalPadding = 12.dp
                        ) {
                            Text("Off", style = MaterialTheme.typography.labelMedium, color = colors.destructive)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            IosGroupedSection {
                listOf(15, 30, 45, 60).forEach { mins ->
                    IosGroupedRow(
                        title = "$mins minutes",
                        onClick = {
                            SleepTimerManager.startTimer(mins)
                            isActive = true
                            remainingText = SleepTimerManager.getFormattedRemainingTime()
                        }
                    )
                }
                IosGroupedRow(
                    title = "End of current track",
                    showDivider = false,
                    onClick = {
                        SleepTimerManager.startEndOfTrackTimer()
                        isActive = true
                        remainingText = SleepTimerManager.getFormattedRemainingTime()
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun LiquidServerConfigDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current

    var primaryUrl by remember { mutableStateOf(ServerConfig.getPrimaryBaseUrl(context)) }
    var backupUrl by remember { mutableStateOf(ServerConfig.getBackupBaseUrl(context).orEmpty()) }
    var autoFailover by remember { mutableStateOf(ServerConfig.isAutoFailoverEnabled(context)) }
    var statusMessage by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        val cardBg = if (colors.isDark) Color(0xFF1E1E24).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.97f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedRectangle(26.dp))
                .background(cardBg)
                .border(0.75.dp, colors.glassStroke, RoundedRectangle(26.dp))
                .padding(20.dp)
        ) {
            Text("API Server & Fallback", style = MaterialTheme.typography.titleLarge, color = colors.label)
            Spacer(Modifier.height(12.dp))

            Text("Primary URL", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(12.dp))
                    .background(colors.tertiaryBackground)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = primaryUrl,
                    onValueChange = { primaryUrl = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(10.dp))
            Text("Backup URL (Optional)", style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(12.dp))
                    .background(colors.tertiaryBackground)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                if (backupUrl.isEmpty()) {
                    Text("https://...", style = MaterialTheme.typography.bodyMedium, color = colors.tertiaryLabel)
                }
                BasicTextField(
                    value = backupUrl,
                    onValueChange = { backupUrl = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.label),
                    cursorBrush = SolidColor(colors.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Automatic Failover", style = MaterialTheme.typography.bodyMedium, color = colors.label)
                LiquidToggle(checked = autoFailover, onCheckedChange = { autoFailover = it })
            }

            statusMessage?.let { (msg, isErr) ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isErr) colors.destructive else colors.systemGreen
                )
            }

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidPillButton(
                    onClick = {
                        primaryUrl = ServerConfig.DEFAULT_BASE_URL
                        backupUrl = ""
                        autoFailover = true
                        statusMessage = "Defaults restored" to false
                    },
                    height = 38.dp,
                    horizontalPadding = 12.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset", style = MaterialTheme.typography.labelMedium, color = colors.label)
                }
                LiquidPillButton(
                    onClick = {
                        val err = ServerConfig.validateBaseUrl(primaryUrl)
                        if (err != null) {
                            haptics.reject()
                            statusMessage = err to true
                            return@LiquidPillButton
                        }
                        statusMessage = "Testing..." to false
                        ApiManager(context).testServer(primaryUrl, object : RequestNetwork.RequestListener {
                            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                                val ok = runCatching { JSONObject(response.orEmpty()).optBoolean("success", false) }.getOrDefault(false)
                                statusMessage = if (ok) "Connected successfully" to false else "Invalid API payload" to true
                            }
                            override fun onErrorResponse(tag: String?, message: String?) {
                                statusMessage = "Failed: ${message ?: "unknown"}" to true
                            }
                        })
                    },
                    height = 38.dp,
                    horizontalPadding = 12.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Test", style = MaterialTheme.typography.labelMedium, color = colors.accent)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidPillButton(
                    onClick = onDismiss,
                    height = 42.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge, color = colors.label)
                }
                LiquidPillButton(
                    onClick = {
                        val err = ServerConfig.validateBaseUrl(primaryUrl)
                        if (err != null) {
                            haptics.reject()
                            statusMessage = err to true
                            return@LiquidPillButton
                        }
                        val b = backupUrl.trim()
                        val bErr = if (b.isEmpty()) null else ServerConfig.validateBaseUrl(b)
                        if (bErr != null) {
                            haptics.reject()
                            statusMessage = bErr to true
                            return@LiquidPillButton
                        }
                        ServerConfig.setPrimaryBaseUrl(context, primaryUrl)
                        ServerConfig.setBackupBaseUrl(context, b)
                        ServerConfig.setAutoFailoverEnabled(context, autoFailover)
                        haptics.confirm()
                        Toast.makeText(context, "Server settings saved", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    tint = colors.accent,
                    height = 42.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save", style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                }
            }
        }
    }
}
