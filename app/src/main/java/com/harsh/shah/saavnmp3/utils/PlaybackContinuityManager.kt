package com.harsh.shah.saavnmp3.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.media3.common.Player
import com.google.gson.Gson

/**
 * Snapshot of the active track, queue, playback position, and mini-player styling
 * persisted across app closes and explicit stops so users can resume seamlessly.
 */
data class PlaybackSnapshot(
    val musicId: String = "",
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val songUrl: String = "",
    val queue: List<String> = emptyList(),
    val trackPosition: Int = 0,
    val playbackPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val imageBgColor: Int = 0,
    val textOnImageColor: Int = 0,
    val textOnImageColor1: Int = 0,
    val savedAtMs: Long = 0L
)

object PlaybackContinuityManager {
    private const val PREFS_NAME = "playback_continuity"
    private const val KEY_SNAPSHOT = "last_playback_snapshot"
    private val gson = Gson()

    private fun getPrefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Normalizes a snapshot before persisting or restoring so blank queue items,
     * out-of-range queue indices, and negative timestamps cannot corrupt state.
     */
    internal fun normalize(snapshot: PlaybackSnapshot): PlaybackSnapshot? {
        val id = snapshot.musicId.trim()
        if (id.isEmpty()) return null

        val cleanedQueue = snapshot.queue.filter { it.isNotBlank() }.ifEmpty { listOf(id) }
        val normalizedPos = when {
            snapshot.trackPosition in cleanedQueue.indices && cleanedQueue[snapshot.trackPosition] == id ->
                snapshot.trackPosition
            else -> {
                val idx = cleanedQueue.indexOf(id)
                if (idx >= 0) idx else snapshot.trackPosition.coerceIn(0, cleanedQueue.size - 1)
            }
        }
        val normalizedRepeat = when (snapshot.repeatMode) {
            Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_ALL -> snapshot.repeatMode
            else -> Player.REPEAT_MODE_OFF
        }
        val duration = snapshot.durationMs.coerceAtLeast(0L)
        val rawPos = snapshot.playbackPositionMs.coerceAtLeast(0L)
        val position = if (duration > 0L) rawPos.coerceAtMost(duration) else rawPos

        return snapshot.copy(
            musicId = id,
            queue = cleanedQueue,
            trackPosition = normalizedPos,
            playbackPositionMs = position,
            durationMs = duration,
            repeatMode = normalizedRepeat
        )
    }

    internal fun serialize(snapshot: PlaybackSnapshot): String? {
        val normalized = normalize(snapshot) ?: return null
        return gson.toJson(normalized)
    }

    internal fun deserialize(json: String?): PlaybackSnapshot? {
        if (json.isNullOrBlank()) return null
        val parsed = runCatching { gson.fromJson(json, PlaybackSnapshot::class.java) }.getOrNull()
            ?: return null
        return normalize(parsed)
    }

    /**
     * Persists [snapshot]. Pass [sync] = true from shutdown/task-removed callbacks so the
     * write flushes before the process exits.
     */
    fun save(context: Context, snapshot: PlaybackSnapshot, sync: Boolean = false) {
        val json = serialize(snapshot) ?: return
        getPrefs(context).edit(commit = sync) {
            putString(KEY_SNAPSHOT, json)
        }
    }

    /** Returns the last persisted [PlaybackSnapshot], or null if none is stored. */
    fun load(context: Context): PlaybackSnapshot? {
        val json = getPrefs(context).getString(KEY_SNAPSHOT, null)
        return deserialize(json)
    }

    fun clear(context: Context) {
        getPrefs(context).edit(commit = true) {
            remove(KEY_SNAPSHOT)
        }
    }
}
