package com.harsh.shah.saavnmp3.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle

/**
 * Pure Compose iOS Liquid Glass Up Next Queue Modal Sheet.
 */
@Composable
fun LiquidQueueSheet(
    onDismiss: () -> Unit,
    backdrop: Backdrop? = LocalLiquidBackdrop.current
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current

    val queue = MusicPlayerManager.trackQueue ?: ArrayList()
    val pos = MusicPlayerManager.track_position
    val upcomingIds = remember(queue.size, pos) {
        if (pos >= 0 && pos < queue.size - 1) {
            queue.subList(pos + 1, queue.size).filterNotNull()
        } else {
            emptyList()
        }
    }

    var isLoading by remember { mutableStateOf(upcomingIds.isNotEmpty()) }
    val songList = remember { mutableStateListOf<SongResponse.Song>() }

    LaunchedEffect(upcomingIds) {
        songList.clear()
        if (upcomingIds.isEmpty()) {
            isLoading = false
        } else {
            isLoading = true
            ApiManager(context).retrieveSongsByIds(
                upcomingIds.joinToString(","),
                object : RequestNetwork.RequestListener {
                    override fun onResponse(
                        tag: String?,
                        response: String?,
                        responseHeaders: HashMap<String?, Any?>?
                    ) {
                        isLoading = false
                        runCatching {
                            val parsed = Gson().fromJson(response, SongResponse::class.java)
                            if (parsed?.success == true && !parsed.data.isNullOrEmpty()) {
                                songList.clear()
                                songList.addAll(parsed.data.filterNotNull())
                            }
                        }
                    }

                    override fun onErrorResponse(tag: String?, message: String?) {
                        isLoading = false
                    }
                }
            )
        }
    }

    LiquidModalSheet(onDismiss = onDismiss, backdrop = backdrop) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playing Next",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.label
                    )
                    Text(
                        text = if (songList.isEmpty()) "No upcoming tracks" else "${songList.size} tracks in queue",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryLabel
                    )
                }
                if (songList.isNotEmpty()) {
                    LiquidPillButton(
                        onClick = {
                            if (pos >= 0 && pos < queue.size - 1) {
                                while (queue.size > pos + 1) {
                                    queue.removeAt(queue.size - 1)
                                }
                                songList.clear()
                                haptics.reject()
                                Toast.makeText(context, "Upcoming queue cleared", Toast.LENGTH_SHORT).show()
                            }
                        },
                        backdrop = backdrop,
                        height = 34.dp,
                        horizontalPadding = 12.dp
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear",
                            tint = colors.destructive,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.destructive
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Current track card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedRectangle(16.dp))
                    .background(colors.accentSoft)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NetworkArtwork(
                    url = MusicPlayerManager.IMAGE_URL,
                    shape = RoundedRectangle(10.dp),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.accent
                    )
                    Text(
                        text = MusicPlayerManager.MUSIC_TITLE.orEmpty().ifBlank { "Not Playing" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = colors.label
                    )
                    Text(
                        text = MusicPlayerManager.MUSIC_DESCRIPTION.orEmpty().ifBlank { "Melotune" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.secondaryLabel
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.accent, modifier = Modifier.size(28.dp))
                }
            } else if (songList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Swipe right on any track to add it to your queue",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryLabel
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    itemsIndexed(songList, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                        val img = song.image?.lastOrNull()?.url.orEmpty()
                        val artist = song.artists?.primary?.firstOrNull()?.name().orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(14.dp))
                                .clickable {
                                    val absIdx = pos + 1 + idx
                                    if (absIdx < queue.size) {
                                        haptics.confirm()
                                        MusicPlayerManager.track_position = absIdx
                                        MusicPlayerManager.MUSIC_ID = queue[absIdx]
                                        MusicPlayerManager.playTrack()
                                        onDismiss()
                                    }
                                }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NetworkArtwork(
                                url = img,
                                shape = RoundedRectangle(10.dp),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.name(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp
                                    ),
                                    color = colors.label
                                )
                                Text(
                                    text = artist.ifBlank { song.language.orEmpty() },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.secondaryLabel
                                )
                            }
                            if (idx > 0) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move Up",
                                    tint = colors.secondaryLabel,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val absFrom = pos + 1 + idx
                                            val absTo = absFrom - 1
                                            if (absFrom in queue.indices && absTo in queue.indices) {
                                                haptics.tick()
                                                val id = queue.removeAt(absFrom)
                                                queue.add(absTo, id)
                                                val s = songList.removeAt(idx)
                                                songList.add(idx - 1, s)
                                            }
                                        }
                                        .padding(6.dp)
                                )
                            }
                            if (idx < songList.lastIndex) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move Down",
                                    tint = colors.secondaryLabel,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val absFrom = pos + 1 + idx
                                            val absTo = absFrom + 1
                                            if (absFrom in queue.indices && absTo in queue.indices) {
                                                haptics.tick()
                                                val id = queue.removeAt(absFrom)
                                                queue.add(absTo, id)
                                                val s = songList.removeAt(idx)
                                                songList.add(idx + 1, s)
                                            }
                                        }
                                        .padding(6.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove",
                                tint = colors.tertiaryLabel,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val absIdx = pos + 1 + idx
                                        if (absIdx < queue.size) {
                                            haptics.tap()
                                            queue.removeAt(absIdx)
                                            songList.removeAt(idx)
                                        }
                                    }
                                    .padding(6.dp)
                            )
                        }
                        if (idx < songList.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 62.dp),
                                thickness = 0.5.dp,
                                color = colors.separator
                            )
                        }
                    }
                }
            }
        }
    }
}
