package com.harsh.shah.saavnmp3.ui.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.utils.IosBackGestureHelper
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.SleepTimerManager
import kotlinx.coroutines.delay

@Immutable
data class PlayerUiState(
    val musicId: String = "",
    val title: String = "",
    val description: String = "",
    val imageUrl: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffleEnabled: Boolean = false,
    val trackQuality: String = "320kbps",
    val playbackSpeed: Float = 1.0f,
    val paletteColor: Color = Color(0xFF191414),
    val queueSize: Int = 0,
    val isLiked: Boolean = false,
    val isSleepTimerActive: Boolean = false,
    val sleepTimerText: String = ""
) {
    val hasActiveTrack: Boolean get() = musicId.isNotBlank()
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val bufferedFraction: Float
        get() = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

fun readCurrentPlayerState(context: Context): PlayerUiState {
    val id = MusicPlayerManager.MUSIC_ID.orEmpty()
    val p = MusicPlayerManager.player
    val dur = p?.duration?.takeIf { it > 0L } ?: 0L
    val pos = p?.currentPosition?.coerceAtLeast(0L) ?: 0L
    val buf = p?.bufferedPosition?.coerceAtLeast(0L) ?: 0L
    val prefs = SharedPreferenceManager.getInstance(context)
    val liked = id.isNotBlank() && prefs.isSongLiked(id)

    return PlayerUiState(
        musicId = id,
        title = MusicPlayerManager.MUSIC_TITLE.orEmpty(),
        description = MusicPlayerManager.MUSIC_DESCRIPTION.orEmpty(),
        imageUrl = MusicPlayerManager.IMAGE_URL.orEmpty(),
        isPlaying = MusicPlayerManager.isPlayerPlaying(),
        positionMs = pos,
        durationMs = dur,
        bufferedMs = buf,
        repeatMode = p?.repeatMode ?: Player.REPEAT_MODE_OFF,
        shuffleEnabled = p?.shuffleModeEnabled ?: false,
        trackQuality = MusicPlayerManager.TRACK_QUALITY ?: "320kbps",
        playbackSpeed = MusicPlayerManager.getPlaybackSpeed(),
        paletteColor = Color(MusicPlayerManager.IMAGE_BG_COLOR),
        queueSize = MusicPlayerManager.trackQueue?.size ?: 0,
        isLiked = liked,
        isSleepTimerActive = SleepTimerManager.isTimerActive,
        sleepTimerText = if (SleepTimerManager.isTimerActive) SleepTimerManager.getFormattedRemainingTime() else ""
    )
}

@Composable
fun rememberPlayerUiState(pollIntervalMs: Long = 350L): PlayerUiState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(readCurrentPlayerState(context)) }
    LaunchedEffect(pollIntervalMs) {
        while (true) {
            state = readCurrentPlayerState(context)
            delay(pollIntervalMs)
        }
    }
    return state
}

fun openNowPlaying(context: Context, trackId: String? = MusicPlayerManager.MUSIC_ID, fromMiniPlayer: Boolean = true) {
    if (trackId.isNullOrBlank()) return
    if (context is Activity) {
        IosBackGestureHelper.captureSnapshot(context)
    }
    context.startActivity(
        Intent(context, MusicOverviewActivity::class.java).apply {
            putExtra("id", trackId)
            putExtra("from_mini_player", fromMiniPlayer)
        }
    )
}
