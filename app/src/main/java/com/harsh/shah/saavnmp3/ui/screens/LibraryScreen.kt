package com.harsh.shah.saavnmp3.ui.screens

import android.annotation.SuppressLint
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.activities.DownloadManagerActivity
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.IosSectionHeader
import com.harsh.shah.saavnmp3.ui.components.LiquidAlertDialog
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidModalSheet
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.NetworkArtwork
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

@SuppressLint("SimpleDateFormat")
@Composable
fun LibraryScreen(
    bottomPadding: Dp,
    onImportLibrary: () -> Unit,
    onExportLibrary: () -> Unit,
    onBack: (() -> Unit)? = null,
    refreshSignal: Int = 0
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current
    val scope = rememberCoroutineScope()
    val prefs = remember { SharedPreferenceManager.getInstance(context) }

    var localRefresh by remember { mutableIntStateOf(0) }
    var libraries by remember { mutableStateOf<List<SavedLibraries.Library>>(emptyList()) }
    var downloadedCollections by remember { mutableStateOf<List<TrackDownloader.DownloadedCollection>>(emptyList()) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var newLibraryName by remember { mutableStateOf("") }
    var pendingDeleteCollection by remember { mutableStateOf<TrackDownloader.DownloadedCollection?>(null) }

    LaunchedEffect(refreshSignal, localRefresh) {
        libraries = prefs.savedLibrariesData?.lists?.filterNotNull().orEmpty()
        downloadedCollections = withContext(Dispatchers.IO) {
            TrackDownloader.getDownloadedCollections(context)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        item(key = "lib_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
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
                        Text(
                            text = "Library",
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.label
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LiquidIconButton(
                            icon = Icons.Rounded.FileUpload,
                            contentDescription = "Import Library",
                            onClick = onImportLibrary,
                            backdrop = backdrop
                        )
                        LiquidIconButton(
                            icon = Icons.Rounded.FileDownload,
                            contentDescription = "Export Library",
                            onClick = onExportLibrary,
                            backdrop = backdrop
                        )
                        LiquidIconButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "New Playlist",
                            onClick = { showCreateSheet = true },
                            backdrop = backdrop,
                            tint = colors.accent,
                            iconTint = colors.onAccent
                        )
                    }
                }
            }
        }

        // Downloaded Collections Section
        if (downloadedCollections.isNotEmpty()) {
            item(key = "dl_collections_hdr") {
                IosSectionHeader(
                    title = "Downloaded",
                    subtitle = "${downloadedCollections.size} saved offline collections"
                )
                Spacer(Modifier.height(10.dp))
            }

            items(downloadedCollections, key = { "dlc_${it.folder.absolutePath}" }) { col ->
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
                    val firstBitmap = col.songs.firstOrNull { it.coverImage != null }?.coverImage
                    if (firstBitmap != null) {
                        NetworkArtwork(
                            url = null,
                            bitmapOverride = firstBitmap,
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
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(26.dp)
                            )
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
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete",
                            tint = colors.destructive
                        )
                    }
                }
            }
            item(key = "dl_spacer") { Spacer(Modifier.height(18.dp)) }
        }

        // Saved Libraries & Playlists
        if (libraries.isNotEmpty()) {
            item(key = "libs_hdr") {
                IosSectionHeader(
                    title = if (downloadedCollections.isNotEmpty()) "Your Playlists" else "Your Library",
                    subtitle = "${libraries.size} playlists & saved albums"
                )
                Spacer(Modifier.height(10.dp))
            }

            item(key = "libs_grouped") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    IosGroupedSection {
                        libraries.forEachIndexed { idx, lib ->
                            val isLiked = lib.id == "liked_songs" || lib.name.equals("Liked Songs", ignoreCase = true)
                            val countLabel = lib.songs?.size?.let { "$it songs" } ?: lib.description.orEmpty()
                            IosGroupedRow(
                                title = lib.name.orEmpty().ifBlank { "Untitled Playlist" },
                                subtitle = lib.description?.takeIf { it.isNotBlank() } ?: countLabel,
                                showChevron = true,
                                showDivider = idx < libraries.lastIndex,
                                trailing = {
                                    if (!lib.image.isNullOrBlank()) {
                                        NetworkArtwork(
                                            url = lib.image,
                                            shape = RoundedRectangle(9.dp),
                                            modifier = Modifier.size(40.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedRectangle(9.dp))
                                                .background(if (isLiked) Color(0xFFFF375F).copy(alpha = 0.16f) else colors.accentSoft),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.LibraryMusic,
                                                contentDescription = null,
                                                tint = if (isLiked) Color(0xFFFF375F) else colors.accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    val albumItem = AlbumItem(lib.name.orEmpty(), lib.description.orEmpty(), lib.image.orEmpty(), lib.id)
                                    context.startActivity(
                                        Intent(context, ListActivity::class.java)
                                            .putExtra("data", Gson().toJson(albumItem))
                                            .putExtra("type", if (lib.isAlbum) "album" else "playlist")
                                            .putExtra("createdByUser", lib.isCreatedByUser)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        } else if (downloadedCollections.isEmpty()) {
            item(key = "lib_empty") {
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
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Your Library is Empty",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.label
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap + to create a playlist or save albums and songs you love.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryLabel
                    )
                    Spacer(Modifier.height(18.dp))
                    LiquidPillButton(
                        onClick = { showCreateSheet = true },
                        backdrop = backdrop,
                        tint = colors.accent
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create Playlist", style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        LiquidModalSheet(
            onDismiss = { showCreateSheet = false },
            backdrop = backdrop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Text(
                    text = "New Playlist",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.label
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Give your playlist a name to start collecting tracks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryLabel
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedRectangle(14.dp))
                        .background(colors.tertiaryBackground)
                        .border(0.6.dp, colors.separator, RoundedRectangle(14.dp))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (newLibraryName.isEmpty()) {
                        Text("Playlist Name", style = MaterialTheme.typography.bodyLarge, color = colors.tertiaryLabel)
                    }
                    BasicTextField(
                        value = newLibraryName,
                        onValueChange = { newLibraryName = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
                        cursorBrush = SolidColor(colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LiquidPillButton(
                        onClick = { showCreateSheet = false },
                        backdrop = backdrop,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge, color = colors.label)
                    }
                    LiquidPillButton(
                        onClick = {
                            val trimmed = newLibraryName.trim()
                            if (trimmed.isEmpty()) {
                                haptics.reject()
                                Toast.makeText(context, "Name cannot be empty", Toast.LENGTH_SHORT).show()
                                return@LiquidPillButton
                            }
                            val now = System.currentTimeMillis()
                            val dateStr = SimpleDateFormat("MM-dd-yyyy HH:mm a").format(Date(now))
                            val lib = SavedLibraries.Library(
                                "#$now",
                                true,
                                false,
                                trimmed,
                                "",
                                "Created on :- $dateStr",
                                ArrayList()
                            )
                            prefs.addLibraryToSavedLibraries(lib)
                            haptics.confirm()
                            newLibraryName = ""
                            showCreateSheet = false
                            localRefresh++
                            Toast.makeText(context, "Playlist created", Toast.LENGTH_SHORT).show()
                        },
                        backdrop = backdrop,
                        tint = colors.accent,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Create", style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    pendingDeleteCollection?.let { col ->
        LiquidAlertDialog(
            title = "Delete ${col.typeLabel}",
            message = "Delete \"${col.title}\" and all ${col.songCount} downloaded songs from this device?",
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
                        Toast.makeText(context, "Collection deleted from device", Toast.LENGTH_SHORT).show()
                    }
                    localRefresh++
                }
            }
        )
    }
}
