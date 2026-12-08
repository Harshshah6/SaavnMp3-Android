package com.harsh.shah.saavnmp3.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harsh.shah.saavnmp3.activities.DownloadManagerActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.ui.components.IosSectionHeader
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
import com.harsh.shah.saavnmp3.ui.components.LiquidAlertDialog
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.NetworkArtwork
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.StoragePermissionHelper
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DownloadsScreen(
    bottomPadding: Dp,
    collectionFolder: String? = null,
    collectionTitle: String? = null,
    onRequestStoragePermission: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    refreshSignal: Int = 0
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current
    val scope = rememberCoroutineScope()

    var localRefresh by remember { mutableIntStateOf(0) }
    var collections by remember { mutableStateOf<List<TrackDownloader.DownloadedCollection>>(emptyList()) }
    var tracks by remember { mutableStateOf<List<TrackDownloader.DownloadedTrack>>(emptyList()) }
    var playAllTracks by remember { mutableStateOf<List<TrackDownloader.DownloadedTrack>>(emptyList()) }
    var hasAccess by remember { mutableStateOf(StoragePermissionHelper.hasAccess(context)) }
    var pendingDeleteCollection by remember { mutableStateOf<TrackDownloader.DownloadedCollection?>(null) }
    var pendingDeleteTrack by remember { mutableStateOf<TrackDownloader.DownloadedTrack?>(null) }

    LaunchedEffect(collectionFolder, refreshSignal, localRefresh) {
        hasAccess = StoragePermissionHelper.hasAccess(context)
        val library = withContext(Dispatchers.IO) {
            TrackDownloader.getDownloadedLibrary(context)
        }
        val filteredCol = collectionFolder?.let { folder ->
            library.collections.firstOrNull { it.folder.name == folder }
        }
        collections = if (collectionFolder == null) library.collections else emptyList()
        tracks = filteredCol?.songs ?: if (collectionFolder == null) library.looseTracks else emptyList()
        playAllTracks = if (collectionFolder == null) {
            library.collections.flatMap { it.songs } + library.looseTracks
        } else {
            tracks
        }
    }

    fun startQueue(sourceTracks: List<TrackDownloader.DownloadedTrack>, startIndex: Int = 0, shuffled: Boolean = false) {
        val playable = sourceTracks.filter { !it.trackUID.isNullOrBlank() || !it.title.isNullOrBlank() }
        if (playable.isEmpty()) {
            Toast.makeText(context, "No downloaded tracks available", Toast.LENGTH_SHORT).show()
            return
        }
        val ordered = if (shuffled) playable.shuffled() else playable
        val ids = ordered.mapNotNull { it.trackUID ?: it.title }
        val safeIdx = startIndex.coerceIn(0, ids.lastIndex)
        MusicPlayerManager.cancelAutoplay()
        MusicPlayerManager.trackQueue = ArrayList(ids)
        MusicPlayerManager.track_position = safeIdx
        MusicPlayerManager.MUSIC_ID = ids[safeIdx]
        haptics.confirm()
        context.startActivity(
            Intent(context, MusicOverviewActivity::class.java)
                .putExtra("id", ids[safeIdx])
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        item(key = "dl_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        LiquidIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                            contentDescription = "Back",
                            onClick = onBack,
                            backdrop = backdrop
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (collectionFolder != null) collectionTitle ?: "Downloads" else "Offline Music",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.label
                        )
                        Text(
                            text = "${playAllTracks.size} downloaded tracks",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryLabel
                        )
                    }
                }

                if (!hasAccess && onRequestStoragePermission != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedRectangle(18.dp))
                            .background(colors.accentSoft)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Allow audio access to scan offline songs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.label,
                            modifier = Modifier.weight(1f)
                        )
                        LiquidPillButton(
                            onClick = onRequestStoragePermission,
                            backdrop = backdrop,
                            tint = colors.accent,
                            height = 34.dp,
                            horizontalPadding = 12.dp
                        ) {
                            Text("Allow", style = MaterialTheme.typography.labelMedium, color = colors.onAccent)
                        }
                    }
                }

                if (playAllTracks.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LiquidPillButton(
                            onClick = { startQueue(playAllTracks, 0, shuffled = false) },
                            backdrop = backdrop,
                            tint = colors.accent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play All", style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                        }
                        LiquidPillButton(
                            onClick = { startQueue(playAllTracks, 0, shuffled = true) },
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = colors.label, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = colors.label)
                        }
                    }
                }
            }
        }

        if (collections.isNotEmpty()) {
            item(key = "dl_col_hdr") {
                IosSectionHeader(title = "Downloaded Collections")
                Spacer(Modifier.height(10.dp))
            }
            items(collections, key = { "dl_c_${it.folder.absolutePath}" }) { col ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .clip(RoundedRectangle(18.dp))
                        .background(colors.secondaryBackground)
                        .border(0.5.dp, colors.separator.copy(alpha = 0.45f), RoundedRectangle(18.dp))
                        .clickable {
                            haptics.tap()
                            context.startActivity(
                                Intent(context, DownloadManagerActivity::class.java)
                                    .putExtra("collection_folder", col.folder.name)
                                    .putExtra("collection_title", col.title)
                            )
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val firstBmp = col.songs.firstOrNull { it.coverImage != null }?.coverImage
                    if (firstBmp != null) {
                        NetworkArtwork(
                            url = null,
                            bitmapOverride = firstBmp,
                            shape = RoundedRectangle(12.dp),
                            modifier = Modifier.size(54.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedRectangle(12.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = colors.accent, modifier = Modifier.size(26.dp))
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = col.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                            color = colors.label
                        )
                        Text(
                            text = "${col.typeLabel} • ${col.songCount} songs",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.secondaryLabel
                        )
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        pendingDeleteCollection = col
                    }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = colors.destructive)
                    }
                }
            }
            item(key = "dl_col_sp") { Spacer(Modifier.height(16.dp)) }
        }

        if (tracks.isNotEmpty()) {
            item(key = "dl_tracks_hdr") {
                IosSectionHeader(
                    title = when {
                        collectionFolder != null -> "Songs"
                        collections.isNotEmpty() -> "Loose Downloads"
                        else -> "Downloaded Songs"
                    }
                )
                Spacer(Modifier.height(8.dp))
            }
            items(tracks.size, key = { idx -> "dl_t_${tracks[idx].file?.absolutePath ?: tracks[idx].title}_$idx" }) { idx ->
                val track = tracks[idx]
                Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                    IosTrackRow(
                        title = track.title ?: "Unknown Track",
                        subtitle = track.artist ?: "Unknown Artist",
                        imageUrl = null,
                        bitmapOverride = track.coverImage,
                        trackIdForQueue = track.trackUID ?: track.title,
                        trailingBadge = "Offline",
                        onClick = { startQueue(tracks, idx, shuffled = false) },
                        onMoreClick = { pendingDeleteTrack = track }
                    )
                }
            }
        } else if (collections.isEmpty()) {
            item(key = "dl_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedRectangle(20.dp))
                            .background(colors.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("No Offline Downloads", style = MaterialTheme.typography.titleLarge, color = colors.label)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Download any song, album, or playlist to listen without an internet connection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryLabel
                    )
                }
            }
        }
    }

    pendingDeleteCollection?.let { col ->
        LiquidAlertDialog(
            title = "Delete ${col.typeLabel}",
            message = "Delete \"${col.title}\" and all ${col.songCount} downloaded songs?",
            confirmText = "Delete",
            isDestructive = true,
            onDismiss = { pendingDeleteCollection = null },
            onConfirm = {
                pendingDeleteCollection = null
                scope.launch {
                    val deleted = withContext(Dispatchers.IO) {
                        TrackDownloader.deleteDownloadedCollection(context, col)
                    }
                    if (deleted) {
                        Toast.makeText(context, "Collection deleted", Toast.LENGTH_SHORT).show()
                    }
                    localRefresh++
                }
            }
        )
    }

    pendingDeleteTrack?.let { track ->
        LiquidAlertDialog(
            title = "Delete Song",
            message = "Remove \"${track.title}\" from offline downloads?",
            confirmText = "Delete",
            isDestructive = true,
            onDismiss = { pendingDeleteTrack = null },
            onConfirm = {
                val title = track.title
                pendingDeleteTrack = null
                if (!title.isNullOrBlank() && TrackDownloader.deleteDownloadedSong(context, title)) {
                    Toast.makeText(context, "Deleted \"$title\"", Toast.LENGTH_SHORT).show()
                    localRefresh++
                }
            }
        )
    }
}
