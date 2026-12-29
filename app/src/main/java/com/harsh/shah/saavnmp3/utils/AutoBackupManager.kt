package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-app JSON backup/restore utility plus rolling local auto-backup scheduler.
 */
object AutoBackupManager {

    private const val PREF_NAME = "melotune_backup_prefs"
    private const val KEY_AUTO_ENABLED = "auto_backup_enabled"
    private const val KEY_LAST_BACKUP_MS = "last_auto_backup_ms"
    private const val ONE_DAY_MS = 24L * 60 * 60 * 1000L
    private const val LATEST_AUTO_BACKUP_NAME = "melotune_auto_backup_latest.json"

    data class BackupSnapshot(
        val formatVersion: Int = 2,
        val exportedAtMs: Long = System.currentTimeMillis(),
        val savedLibraries: SavedLibraries? = null,
        val librariesDetails: Map<String, String> = emptyMap(),
        val playEvents: List<PlayEventEntity> = emptyList(),
        val settings: Map<String, String> = emptyMap(),
        val audioFx: Map<String, String> = emptyMap()
    )

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    fun isAutoBackupEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_ENABLED, true)
    }

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_ENABLED, enabled)
            .apply()
    }

    fun getLastBackupTimestampMs(context: Context): Long {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_BACKUP_MS, 0L)
    }

    fun createBackupJson(context: Context): String {
        val spm = SharedPreferenceManager.getInstance(context)
        val libs = spm.savedLibrariesData
        val details = LinkedHashMap<String, String>()
        libs?.lists?.forEach { lib ->
            val id = lib?.id ?: return@forEach
            val json = spm.getJson(id)
            if (!json.isNullOrBlank()) {
                details[id] = json
            }
        }

        val settingsMap = snapshotPrefsAsStrings(context, "settings")
        val audioFxMap = snapshotPrefsAsStrings(context, "audio_fx_prefs")

        val snapshot = BackupSnapshot(
            savedLibraries = libs,
            librariesDetails = details,
            playEvents = ListeningStatsManager.getAllEvents(context),
            settings = settingsMap,
            audioFx = audioFxMap
        )
        return gson.toJson(snapshot)
    }

    fun exportToUri(context: Context, uri: Uri): Result<Unit> {
        return runCatching {
            val payload = createBackupJson(context)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Cannot open output stream")
            PlaybackLogCollector.log("Backup", "Exported full JSON snapshot to URI")
        }
    }

    fun importFromUri(context: Context, uri: Uri): Result<BackupSnapshot> {
        return runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Cannot read backup file")
            restoreFromJson(context, raw)
        }
    }

    internal fun restoreFromJson(context: Context, rawJson: String): BackupSnapshot {
        val snapshot = gson.fromJson(rawJson, BackupSnapshot::class.java)
            ?: throw IllegalArgumentException("Invalid backup format")

        val spm = SharedPreferenceManager.getInstance(context)
        snapshot.savedLibraries?.let { libs ->
            spm.savedLibrariesData = libs
        }
        snapshot.librariesDetails.forEach { (id, json) ->
            if (id.isNotBlank() && json.isNotBlank()) {
                spm.putJson(id, json)
            }
        }
        if (snapshot.playEvents.isNotEmpty()) {
            ListeningStatsManager.replaceAllEvents(context, snapshot.playEvents)
        }
        restoreStringifiedPrefs(context, "settings", snapshot.settings)
        restoreStringifiedPrefs(context, "audio_fx_prefs", snapshot.audioFx)
        PlaybackLogCollector.log(
            "Backup",
            "Restored snapshot (${snapshot.savedLibraries?.lists?.size ?: 0} playlists, ${snapshot.playEvents.size} play events)"
        )
        return snapshot
    }

    /** Overwrites a single rolling local JSON backup snapshot at most once every 24h when enabled. */
    fun runAutoBackupIfDue(context: Context, force: Boolean = false): File? {
        if (!force && !isAutoBackupEnabled(context)) return null
        val now = System.currentTimeMillis()
        val last = getLastBackupTimestampMs(context)
        if (!force && last > 0L && (now - last) < ONE_DAY_MS) return null

        return runCatching {
            val dir = File(context.filesDir, "auto_backups").apply { mkdirs() }
            val outFile = File(dir, LATEST_AUTO_BACKUP_NAME)
            outFile.writeText(createBackupJson(context), Charsets.UTF_8)

            // Clean up any legacy dated backup files so storage stays bounded to 1 file
            dir.listFiles { f -> f.isFile && f.name.endsWith(".json") && f.name != LATEST_AUTO_BACKUP_NAME }
                ?.forEach { it.delete() }

            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_BACKUP_MS, now)
                .apply()
            PlaybackLogCollector.log("Backup", "Auto-backup updated (${outFile.length() / 1024} KB)")
            outFile
        }.getOrNull()
    }

    fun getLatestLocalSnapshotFile(context: Context): File? {
        val file = File(File(context.filesDir, "auto_backups"), LATEST_AUTO_BACKUP_NAME)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    fun restoreLatestLocalSnapshot(context: Context): Result<BackupSnapshot> {
        return runCatching {
            val file = getLatestLocalSnapshotFile(context)
                ?: throw IllegalStateException("No local safety snapshot found yet.")
            val raw = file.readText(Charsets.UTF_8)
            restoreFromJson(context, raw)
        }
    }

    private fun snapshotPrefsAsStrings(context: Context, prefName: String): Map<String, String> {
        val sp = context.getSharedPreferences(prefName, Context.MODE_PRIVATE)
        val result = LinkedHashMap<String, String>()
        sp.all.forEach { (k, v) ->
            when (v) {
                is Boolean -> result[k] = "B:$v"
                is Int -> result[k] = "I:$v"
                is Float -> result[k] = "F:$v"
                is Long -> result[k] = "L:$v"
                is String -> result[k] = "S:$v"
            }
        }
        return result
    }

    private fun restoreStringifiedPrefs(context: Context, prefName: String, values: Map<String, String>) {
        if (values.isEmpty()) return
        val editor = context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit()
        values.forEach { (k, typedVal) ->
            val prefix = typedVal.substringBefore(':', "")
            val payload = typedVal.substringAfter(':', typedVal)
            when (prefix) {
                "B" -> editor.putBoolean(k, payload.toBoolean())
                "I" -> payload.toIntOrNull()?.let { editor.putInt(k, it) }
                "F" -> payload.toFloatOrNull()?.let { editor.putFloat(k, it) }
                "L" -> payload.toLongOrNull()?.let { editor.putLong(k, it) }
                "S" -> editor.putString(k, payload)
            }
        }
        editor.apply()
    }
}
