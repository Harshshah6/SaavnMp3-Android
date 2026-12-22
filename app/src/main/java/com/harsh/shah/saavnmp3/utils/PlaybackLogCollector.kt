package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.os.Build
import com.harsh.shah.saavnmp3.network.ServerConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * In-memory ring-buffer collector for playback, DSP, network failover, and update events.
 * Stores strictly non-sensitive technical events so users can copy a clean diagnostics report.
 */
object PlaybackLogCollector {

    private const val MAX_ENTRIES = 160
    private val entries = ArrayDeque<String>(MAX_ENTRIES)
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }

    @Synchronized
    fun log(tag: String, message: String) {
        val ts = timeFormat.get()?.format(Date()) ?: "--:--:--"
        val cleanMsg = message.replace(Regex("[\r\n]+"), " ").take(260)
        if (entries.size >= MAX_ENTRIES) {
            entries.removeFirst()
        }
        entries.addLast("$ts [$tag] $cleanMsg")
    }

    @Synchronized
    fun getEntries(): List<String> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }

    fun buildDiagnosticsReport(context: Context): String {
        val versionName = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "unknown"
        val snapshot = getEntries()
        return buildString {
            appendLine("=== Melotune Diagnostics ===")
            appendLine("App Version: $versionName")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
            appendLine("Primary API: ${ServerConfig.getPrimaryBaseUrl(context)}")
            appendLine("Backup API: ${ServerConfig.getBackupBaseUrl(context) ?: "none"} (failover=${ServerConfig.isAutoFailoverEnabled(context)})")
            appendLine("DSP EQ: enabled=${MusicPlayerManager.dspEnabled}, preset=${MusicPlayerManager.eqPresetIndex}, crossfade=${MusicPlayerManager.getCrossfadeSeconds()}s, skipSilence=${MusicPlayerManager.isSkipSilenceEnabled()}, loudnessNorm=${MusicPlayerManager.isLoudnessNormalizationEnabled()}")
            appendLine("--- Recent Events (${snapshot.size}) ---")
            if (snapshot.isEmpty()) {
                appendLine("(No events captured yet in this session)")
            } else {
                snapshot.forEach { appendLine(it) }
            }
        }
    }
}
