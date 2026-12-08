package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumSearch
import com.harsh.shah.saavnmp3.records.PlaylistSearch
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries.Library
import com.harsh.shah.saavnmp3.ui.components.GlassProminence
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
import com.harsh.shah.saavnmp3.ui.components.LiquidAlertDialog
import com.harsh.shah.saavnmp3.ui.components.LiquidGlassSurface
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidModalSheet
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.NetworkArtwork
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

class ListActivity : AppCompatActivity() {

    private data class ArtistData(val name: String, val id: String?, val image: String)

    private var albumItem: AlbumItem? = null
    private var isAlbum = false
    private var isUserCreated = false
    private var shareUrl by mutableStateOf("")
    private var titleState by mutableStateOf("")
    private var subtitleState by mutableStateOf("")
    private var coverUrlState by mutableStateOf("")
    private var isLoadingState by mutableStateOf(true)
    private var isInLibraryState by mutableStateOf(false)
    private var isDownloadedState by mutableStateOf(false)
    private var downloadProgressText by mutableStateOf<String?>(null)

    private val loadedSongs = mutableStateListOf<Song>()
    private val userSongs = mutableStateListOf<Library.Songs>()
    private val trackQueue = mutableListOf<String?>()
    private val artistData = mutableStateListOf<ArtistData>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        showData()

        setContent {
            MelotuneIosTheme {
                ListDetailScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (intent.extras?.getBoolean("createdByUser", false) == true) {
            onUserCreatedFetch()
        }
        updateDownloadStatus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun showData() {
        val extras = intent.extras ?: return
        albumItem = runCatching { Gson().fromJson(extras.getString("data"), AlbumItem::class.java) }.getOrNull()
        albumItem?.let {
            titleState = it.albumTitle()
            subtitleState = it.albumSubTitle()
            coverUrlState = it.albumCover.orEmpty()
        }
        updateAlbumInLibraryStatus()

        if (extras.getBoolean("createdByUser", false)) {
            onUserCreatedFetch()
            return
        }

        val apiManager = ApiManager(this)
        val spm = SharedPreferenceManager.getInstance(this)
        var intentId = extras.getString("id", "").trim()
        if (intentId.startsWith("jiosaavn.com") || intentId.startsWith("www.jiosaavn.com")) {
            intentId = "https://$intentId"
        }
        val isUrl = (intentId.startsWith("http") || intentId.startsWith("www")) && intentId.contains("jiosaavn.com")

        if (extras.getString("type", "") == "album") {
            isAlbum = true
            val effectiveId = albumItem?.id ?: intentId
            if (effectiveId.isNotBlank()) {
                val cached = spm.getAlbumResponseById(effectiveId)
                if (cached != null) {
                    onAlbumFetched(cached)
                    return
                }
            }
            val listener = object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingState = false
                    val parsed = runCatching { Gson().fromJson(response, AlbumSearch::class.java) }.getOrNull()
                    if (parsed?.success == true && parsed.data != null) {
                        spm.setAlbumResponseById(parsed.data.id ?: effectiveId, parsed)
                        onAlbumFetched(parsed)
                    } else {
                        Toast.makeText(this@ListActivity, "Failed to fetch Album", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    isLoadingState = false
                    Toast.makeText(this@ListActivity, "Failed to fetch Album", Toast.LENGTH_SHORT).show()
                }
            }
            if (isUrl) apiManager.retrieveAlbumByLink(intentId, listener)
            else apiManager.retrieveAlbumById(effectiveId, listener)
        } else {
            isAlbum = false
            val listener = object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingState = false
                    val parsed = runCatching { Gson().fromJson(response, PlaylistSearch::class.java) }.getOrNull()
                    if (parsed?.success == true && parsed.data != null) {
                        spm.setPlaylistResponseById(parsed.data.id.orEmpty(), parsed)
                        onPlaylistFetched(parsed)
                    }
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    isLoadingState = false
                }
            }
            if (isUrl) {
                apiManager.retrievePlaylistByLink(intentId, null, null, listener)
            } else {
                val id = albumItem?.id ?: intentId
                val cached = spm.getPlaylistResponseById(id)
                if (cached != null) onPlaylistFetched(cached)
                apiManager.retrievePlaylistById(id, null, null, listener)
            }
        }
    }

    private fun onUserCreatedFetch() {
        isUserCreated = true
        isLoadingState = false
        val spm = SharedPreferenceManager.getInstance(this)
        val libs = spm.savedLibrariesData?.lists
        val library = libs?.firstOrNull { it?.id == albumItem?.id } ?: run {
            finish()
            return
        }
        titleState = library.name.orEmpty()
        subtitleState = library.description.orEmpty()
        coverUrlState = library.image.orEmpty()

        val songs = library.songs?.filterNotNull().orEmpty()
        userSongs.clear()
        userSongs.addAll(songs)

        loadedSongs.clear()
        trackQueue.clear()
        songs.forEach { s ->
            if (!s.id.isNullOrBlank()) {
                trackQueue.add(s.id)
                loadedSongs.add(
                    Song(
                        id = s.id, name = s.title, type = null, year = null, releaseDate = null,
                        duration = null, label = null, explicitContent = false, playCount = null,
                        language = null, hasLyrics = false, lyricsId = null, lyrics = null,
                        url = null, copyright = null, album = null, artists = null, image = null, downloadUrl = null
                    )
                )
            }
        }
        updateDownloadStatus()
    }

    private fun onAlbumFetched(albumSearch: AlbumSearch) {
        val data = albumSearch.data ?: return
        isLoadingState = false
        val cover = data.image?.lastOrNull()?.url ?: albumItem?.albumCover.orEmpty()
        if (albumItem == null) {
            albumItem = AlbumItem(data.name(), data.description(), cover, data.id)
            updateAlbumInLibraryStatus()
        }
        titleState = data.name()
        subtitleState = data.description()
        coverUrlState = cover
        shareUrl = data.url.orEmpty()

        val songs = data.songs?.filterNotNull().orEmpty()
        loadedSongs.clear()
        loadedSongs.addAll(songs)
        trackQueue.clear()
        songs.forEach { trackQueue.add(it.id) }

        artistData.clear()
        data.artist?.all?.filterNotNull()?.forEach { artist ->
            artistData.add(ArtistData(artist.name(), artist.id, artist.image?.lastOrNull()?.url.orEmpty()))
        }
        updateDownloadStatus()
    }

    private fun onPlaylistFetched(playlistSearch: PlaylistSearch) {
        val data = playlistSearch.data ?: return
        isLoadingState = false
        val cover = data.image?.lastOrNull()?.url ?: albumItem?.albumCover.orEmpty()
        if (albumItem == null) {
            albumItem = AlbumItem(data.name(), data.description(), cover, data.id)
            updateAlbumInLibraryStatus()
        }
        titleState = data.name()
        subtitleState = data.description()
        coverUrlState = cover
        shareUrl = data.url.orEmpty()

        val songs = data.songs?.filterNotNull().orEmpty()
        loadedSongs.clear()
        loadedSongs.addAll(songs)
        trackQueue.clear()
        songs.forEach { trackQueue.add(it.id) }

        artistData.clear()
        data.artists?.filterNotNull()?.forEach { artist ->
            artistData.add(ArtistData(artist.name(), artist.id, artist.image?.lastOrNull()?.url.orEmpty()))
        }
        updateDownloadStatus()
    }

    private fun updateAlbumInLibraryStatus() {
        val current = albumItem ?: return
        val lists = SharedPreferenceManager.getInstance(this).savedLibrariesData?.lists
        isInLibraryState = lists?.any { it?.id == current.id } == true
    }

    private fun updateDownloadStatus() {
        isDownloadedState = loadedSongs.isNotEmpty() && loadedSongs.all {
            TrackDownloader.isAlreadyDownloaded(it.name(), titleState)
        }
    }

    private fun startCollectionDownload() {
        if (loadedSongs.isEmpty()) {
            Toast.makeText(this, "No songs available to download", Toast.LENGTH_SHORT).show()
            return
        }
        val title = titleState.ifBlank { if (isAlbum) "Album" else "Playlist" }
        downloadProgressText = "Starting download..."
        TrackDownloader.downloadAlbum(
            this,
            title,
            loadedSongs.toList(),
            listener = object : TrackDownloader.AlbumDownloadListener {
                override fun onAlbumStarted(totalTracks: Int) {
                    downloadProgressText = "Downloading 0/$totalTracks..."
                }

                override fun onTrackProgress(current: Int, total: Int, trackTitle: String) {
                    downloadProgressText = "Downloading $current/$total: $trackTitle"
                }

                override fun onAlbumCompleted(downloadedCount: Int, failedCount: Int) {
                    downloadProgressText = null
                    updateDownloadStatus()
                    Toast.makeText(this@ListActivity, "Downloaded $downloadedCount tracks", Toast.LENGTH_SHORT).show()
                }

                override fun onAlbumCancelled() {
                    downloadProgressText = null
                    updateDownloadStatus()
                    Toast.makeText(this@ListActivity, "Download cancelled", Toast.LENGTH_SHORT).show()
                }

                override fun onError(errorMessage: String?) {
                    downloadProgressText = null
                    updateDownloadStatus()
                    if (errorMessage != "Cancelled") {
                        Toast.makeText(this@ListActivity, "Download error: $errorMessage", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            collectionId = albumItem?.id,
            collectionType = if (isAlbum) "album" else "playlist",
            coverUrl = coverUrlState,
            description = subtitleState
        )
    }

    @Composable
    private fun ListDetailScreen() {
        val context = LocalContext.current
        val colors = IosTheme.colors
        val haptics = LocalIosHaptics.current
        val isTv = remember { TvFocusHelper.isTvDevice(context) }
        val playerState = rememberPlayerUiState()
        val bottomPad = if (playerState.hasActiveTrack && !isTv) 104.dp else 28.dp

        var showMoreSheet by remember { mutableStateOf(false) }
        var showRemoveDialog by remember { mutableStateOf(false) }
        var showDownloadDialog by remember { mutableStateOf(false) }

        SecondaryIosScaffold {
            val backdrop = LocalLiquidBackdrop.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPad)
            ) {
                // Hero Artwork Header
                item(key = "hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        if (coverUrlState.isNotBlank()) {
                            NetworkArtwork(
                                url = coverUrlState,
                                shape = RoundedRectangle(0.dp),
                                modifier = Modifier
                                    .matchParentSize()
                                    .blur(42.dp)
                                    .alpha(if (colors.isDark) 0.42f else 0.30f)
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, colors.background)
                                        )
                                    )
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiquidIconButton(
                                    icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                                    contentDescription = "Back",
                                    onClick = { finish() },
                                    backdrop = backdrop
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!isUserCreated && shareUrl.isNotBlank()) {
                                        LiquidIconButton(
                                            icon = Icons.Rounded.Share,
                                            contentDescription = "Share",
                                            backdrop = backdrop,
                                            onClick = {
                                                startActivity(
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                                                        type = "text/plain"
                                                    }
                                                )
                                            }
                                        )
                                    }
                                    if (!isUserCreated) {
                                        LiquidIconButton(
                                            icon = if (isInLibraryState) Icons.Rounded.Check else Icons.Rounded.Add,
                                            contentDescription = "Save to Library",
                                            backdrop = backdrop,
                                            tint = if (isInLibraryState) colors.accent else null,
                                            iconTint = if (isInLibraryState) colors.onAccent else null,
                                            onClick = {
                                                val current = albumItem ?: return@LiquidIconButton
                                                if (isInLibraryState) {
                                                    showRemoveDialog = true
                                                } else {
                                                    val spm = SharedPreferenceManager.getInstance(context)
                                                    val lib = Library(current.id, false, isAlbum, titleState, coverUrlState, subtitleState, ArrayList())
                                                    spm.addLibraryToSavedLibraries(lib)
                                                    haptics.toggle(true)
                                                    updateAlbumInLibraryStatus()
                                                    Toast.makeText(context, "Added to Library", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    } else {
                                        LiquidIconButton(
                                            icon = Icons.Rounded.Add,
                                            contentDescription = "Add Songs",
                                            backdrop = backdrop,
                                            onClick = { startActivity(Intent(context, SearchActivity::class.java)) }
                                        )
                                    }
                                    LiquidIconButton(
                                        icon = if (isDownloadedState) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                        contentDescription = "Download",
                                        backdrop = backdrop,
                                        tint = if (isDownloadedState) colors.accent else null,
                                        iconTint = if (isDownloadedState) colors.onAccent else null,
                                        onClick = {
                                            if (isDownloadedState) {
                                                startActivity(Intent(context, DownloadManagerActivity::class.java))
                                            } else {
                                                showDownloadDialog = true
                                            }
                                        }
                                    )
                                    LiquidIconButton(
                                        icon = Icons.Rounded.MoreHoriz,
                                        contentDescription = "More",
                                        backdrop = backdrop,
                                        onClick = { showMoreSheet = true }
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            NetworkArtwork(
                                url = coverUrlState,
                                shape = RoundedRectangle(22.dp),
                                modifier = Modifier
                                    .size(210.dp)
                                    .shadow(24.dp, RoundedRectangle(22.dp))
                            )

                            Spacer(Modifier.height(16.dp))

                            Text(
                                text = titleState.ifBlank { "Loading..." },
                                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp),
                                color = colors.label,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitleState.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = subtitleState,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.secondaryLabel,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LiquidPillButton(
                                    onClick = {
                                        if (trackQueue.isNotEmpty()) {
                                            haptics.confirm()
                                            MusicPlayerManager.trackQueue = ArrayList(trackQueue)
                                            MusicPlayerManager.track_position = 0
                                            startActivity(
                                                Intent(context, MusicOverviewActivity::class.java)
                                                    .putExtra("id", trackQueue[0])
                                            )
                                        }
                                    },
                                    backdrop = backdrop,
                                    tint = colors.accent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Play", style = MaterialTheme.typography.labelLarge, color = colors.onAccent)
                                }

                                LiquidPillButton(
                                    onClick = {
                                        if (trackQueue.isNotEmpty()) {
                                            haptics.confirm()
                                            val shuffled = trackQueue.shuffled()
                                            MusicPlayerManager.trackQueue = ArrayList(shuffled)
                                            MusicPlayerManager.track_position = 0
                                            startActivity(
                                                Intent(context, MusicOverviewActivity::class.java)
                                                    .putExtra("id", shuffled[0])
                                            )
                                        }
                                    },
                                    backdrop = backdrop,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = colors.label, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Shuffle", style = MaterialTheme.typography.labelLarge, color = colors.label)
                                }
                            }

                            downloadProgressText?.let { status ->
                                Spacer(Modifier.height(12.dp))
                                LiquidGlassSurface(backdrop = backdrop, shape = Capsule()) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(status, style = MaterialTheme.typography.labelMedium, color = colors.label, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Cancel",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.destructive,
                                            modifier = Modifier
                                                .clickable {
                                                    haptics.reject()
                                                    TrackDownloader.cancelDownload(context)
                                                }
                                                .padding(horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLoadingState && loadedSongs.isEmpty()) {
                    items(8) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            IosTrackRow(title = "<shimmer>", subtitle = "", imageUrl = "<shimmer>", onClick = {})
                        }
                    }
                } else if (isUserCreated) {
                    itemsIndexed(userSongs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                            IosTrackRow(
                                title = song.title.orEmpty(),
                                subtitle = song.description.orEmpty(),
                                imageUrl = song.image,
                                trackIdForQueue = song.id,
                                trackNumber = idx + 1,
                                isActive = playerState.musicId == song.id,
                                onClick = {
                                    MusicPlayerManager.trackQueue = ArrayList(trackQueue)
                                    MusicPlayerManager.track_position = idx
                                    startActivity(Intent(context, MusicOverviewActivity::class.java).putExtra("id", song.id))
                                }
                            )
                        }
                    }
                } else {
                    itemsIndexed(loadedSongs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                        val img = song.image?.lastOrNull()?.url?.takeIf { it.isNotBlank() } ?: coverUrlState
                        val artist = song.artists?.primary?.joinToString(", ") { it?.name().orEmpty() }.orEmpty()
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                            IosTrackRow(
                                title = song.name(),
                                subtitle = artist.ifBlank { subtitleState },
                                imageUrl = img,
                                trackIdForQueue = song.id,
                                trackNumber = idx + 1,
                                isActive = playerState.musicId == song.id,
                                onClick = {
                                    MusicPlayerManager.trackQueue = ArrayList(trackQueue)
                                    MusicPlayerManager.track_position = idx
                                    startActivity(Intent(context, MusicOverviewActivity::class.java).putExtra("id", song.id))
                                }
                            )
                        }
                    }
                }
            }

            if (showMoreSheet) {
                LiquidModalSheet(onDismiss = { showMoreSheet = false }, backdrop = backdrop) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        IosGroupedSection {
                            if (isUserCreated) {
                                IosGroupedRow(
                                    title = "Delete Playlist",
                                    icon = Icons.Rounded.DeleteOutline,
                                    iconBackground = colors.destructive,
                                    titleColor = colors.destructive,
                                    showDivider = false,
                                    onClick = {
                                        showMoreSheet = false
                                        showRemoveDialog = true
                                    }
                                )
                            } else {
                                IosGroupedRow(
                                    title = if (isInLibraryState) "Remove from Library" else "Add to Library",
                                    icon = if (isInLibraryState) Icons.Rounded.DeleteOutline else Icons.Rounded.Add,
                                    iconBackground = if (isInLibraryState) colors.destructive else colors.accent,
                                    onClick = {
                                        showMoreSheet = false
                                        val current = albumItem ?: return@IosGroupedRow
                                        if (isInLibraryState) {
                                            showRemoveDialog = true
                                        } else {
                                            val spm = SharedPreferenceManager.getInstance(context)
                                            spm.addLibraryToSavedLibraries(Library(current.id, false, isAlbum, titleState, coverUrlState, subtitleState, ArrayList()))
                                            updateAlbumInLibraryStatus()
                                        }
                                    }
                                )
                                IosGroupedRow(
                                    title = if (isDownloadedState) "Downloaded" else if (isAlbum) "Download Album" else "Download Playlist",
                                    icon = if (isDownloadedState) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                    iconBackground = Color(0xFF30D158),
                                    showDivider = artistData.isNotEmpty(),
                                    onClick = {
                                        showMoreSheet = false
                                        if (!isDownloadedState) showDownloadDialog = true
                                    }
                                )
                            }
                        }

                        if (artistData.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            IosGroupedSection(header = "Artists") {
                                artistData.forEachIndexed { idx, artist ->
                                    IosGroupedRow(
                                        title = artist.name,
                                        icon = Icons.Rounded.Person,
                                        iconBackground = colors.tertiaryBackground,
                                        showChevron = true,
                                        showDivider = idx < artistData.lastIndex,
                                        onClick = {
                                            showMoreSheet = false
                                            startActivity(
                                                Intent(context, ArtistProfileActivity::class.java).putExtra(
                                                    "data",
                                                    Gson().toJson(BasicDataRecord(artist.id, artist.name, "", artist.image))
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            if (showRemoveDialog) {
                LiquidAlertDialog(
                    title = "Remove from Library?",
                    message = "Remove \"$titleState\" from your saved library?",
                    confirmText = "Remove",
                    isDestructive = true,
                    onDismiss = { showRemoveDialog = false },
                    onConfirm = {
                        showRemoveDialog = false
                        val spm = SharedPreferenceManager.getInstance(context)
                        val idx = spm.savedLibrariesData?.lists?.indexOfFirst { it?.id == albumItem?.id } ?: -1
                        if (idx >= 0) {
                            spm.removeLibraryFromSavedLibraries(idx)
                            Toast.makeText(context, "Removed from Library", Toast.LENGTH_SHORT).show()
                            updateAlbumInLibraryStatus()
                            finish()
                        }
                    }
                )
            }

            if (showDownloadDialog) {
                val typeLabel = if (isAlbum) "Album" else "Playlist"
                LiquidAlertDialog(
                    title = "Download $typeLabel",
                    message = "Download all ${loadedSongs.size} tracks from \"$titleState\" for offline listening?",
                    confirmText = "Download",
                    onDismiss = { showDownloadDialog = false },
                    onConfirm = {
                        showDownloadDialog = false
                        startCollectionDownload()
                    }
                )
            }
        }
    }
}
