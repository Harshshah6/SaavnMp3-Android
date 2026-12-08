package com.harsh.shah.saavnmp3.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.harsh.shah.saavnmp3.ui.player.openNowPlaying
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper

/**
 * Shared iOS Liquid Glass scaffold for secondary activities (Search, Library, Downloads,
 * List, ArtistProfile, SeeMore, Settings, About). Automatically renders the floating
 * LiquidMiniPlayer + LiquidQueueSheet above the navigation bar whenever a track is active.
 */
@Composable
fun SecondaryIosScaffold(
    showMiniPlayer: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val isTv = remember { TvFocusHelper.isTvDevice(context) }
    val playerState = rememberPlayerUiState()
    var showQueueSheet by remember { mutableStateOf(false) }

    LiquidGlassScaffold(
        overlay = { backdrop ->
            if (showMiniPlayer && !isTv) {
                AnimatedVisibility(
                    visible = playerState.hasActiveTrack,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    LiquidMiniPlayer(
                        title = playerState.title,
                        artist = playerState.description,
                        imageUrl = playerState.imageUrl,
                        isPlaying = playerState.isPlaying,
                        progressFraction = playerState.progressFraction,
                        onOpenNowPlaying = { openNowPlaying(context, playerState.musicId, true) },
                        onTogglePlayPause = { MusicPlayerManager.togglePlayPause() },
                        onNext = { MusicPlayerManager.nextTrack() },
                        onPrev = { MusicPlayerManager.prevTrack() },
                        onOpenQueue = { showQueueSheet = true },
                        backdrop = backdrop
                    )
                }
            }
            if (showQueueSheet) {
                LiquidQueueSheet(
                    onDismiss = { showQueueSheet = false },
                    backdrop = backdrop
                )
            }
        },
        content = { _ ->
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    )
}
