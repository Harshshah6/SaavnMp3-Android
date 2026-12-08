package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.adapters.ActivitySeeMoreListAdapter
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistAllSongs
import com.harsh.shah.saavnmp3.records.ArtistSearch
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.IosMediaCard
import com.harsh.shah.saavnmp3.ui.components.IosSectionHeader
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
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
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import com.kyant.shapes.RoundedRectangle

class ArtistProfileActivity : AppCompatActivity() {

    private val TAG = "ArtistProfileActivity"
    private var artistId = "9999"
    private var artistNameState by mutableStateOf("")
    private var artistImageState by mutableStateOf("")
    private var isLoadingState by mutableStateOf(true)

    private val topSongs = mutableStateListOf<Song>()
    private val topAlbums = mutableStateListOf<AlbumsSearch.Data.Results>()
    private val singles = mutableStateListOf<AlbumsSearch.Data.Results>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        showData()

        setContent {
            MelotuneIosTheme {
                ArtistProfileScreen()
            }
        }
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
        val raw = intent.extras?.getString("data", "null") ?: return
        val spm = SharedPreferenceManager.getInstance(this)
        val apiManager = ApiManager(this)

        val listener = object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                isLoadingState = false
                val parsed = runCatching { Gson().fromJson(response, ArtistSearch::class.java) }.getOrNull()
                if (parsed?.success == true && parsed.data != null) {
                    parsed.data.id?.let { spm.setArtistData(it, parsed) }
                    display(parsed)
                } else if (topSongs.isEmpty()) {
                    finish()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                isLoadingState = false
                if (artistId != "9999") {
                    spm.getArtistData(artistId)?.let { display(it) }
                }
            }
        }

        if ((raw.startsWith("http") || raw.startsWith("www")) && raw.contains("jiosaavn.com")) {
            apiManager.retrieveArtistsByLink(raw, null, null, null, null, null, listener)
            return
        }

        val basic = runCatching { Gson().fromJson(raw, BasicDataRecord::class.java) }.getOrNull() ?: return
        artistId = basic.id.orEmpty()
        artistNameState = basic.title()
        artistImageState = basic.image.orEmpty()

        spm.getArtistData(artistId)?.let { display(it) }
        apiManager.retrieveArtistById(artistId, listener)
    }

    private fun display(artistSearch: ArtistSearch) {
        val data = artistSearch.data ?: return
        isLoadingState = false
        artistNameState = data.name()
        data.image?.lastOrNull()?.url?.takeIf { it.isNotBlank() }?.let { artistImageState = it }
        topSongs.clear()
        topSongs.addAll(data.topSongs?.filterNotNull().orEmpty())
        topAlbums.clear()
        topAlbums.addAll(data.topAlbums?.filterNotNull().orEmpty())
        singles.clear()
        singles.addAll(data.singles?.filterNotNull().orEmpty())
    }

    private fun sortSongs(sortIdx: Int) {
        val sortBy = when (sortIdx) {
            1 -> ApiManager.SortBy.latest
            2 -> ApiManager.SortBy.alphabetical
            else -> ApiManager.SortBy.popularity
        }
        val sortOrder = if (sortIdx == 2) ApiManager.SortOrder.asc else ApiManager.SortOrder.desc

        val sorted = when (sortIdx) {
            1 -> topSongs.sortedByDescending { it.year?.toIntOrNull() ?: 0 }
            2 -> topSongs.sortedBy { it.name().lowercase() }
            else -> topSongs.sortedByDescending { it.playCount ?: 0 }
        }
        topSongs.clear()
        topSongs.addAll(sorted)

        if (artistId.isNotBlank()) {
            ApiManager(this).retrieveArtistSongs(
                artistId, 0, sortBy, sortOrder,
                object : RequestNetwork.RequestListener {
                    override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                        val parsed = runCatching { Gson().fromJson(response, ArtistAllSongs::class.java) }.getOrNull()
                        val songs = parsed?.data?.songs?.filterNotNull()
                        if (parsed?.success == true && !songs.isNullOrEmpty()) {
                            topSongs.clear()
                            topSongs.addAll(songs.take(10))
                        }
                    }

                    override fun onErrorResponse(tag: String?, message: String?) {
                        Log.w(TAG, "Sort failed: $message")
                    }
                }
            )
        }
    }

    @Composable
    private fun ArtistProfileScreen() {
        val context = LocalContext.current
        val colors = IosTheme.colors
        val haptics = LocalIosHaptics.current
        val isTv = remember { TvFocusHelper.isTvDevice(context) }
        val playerState = rememberPlayerUiState()
        val bottomPad = if (playerState.hasActiveTrack && !isTv) 104.dp else 28.dp

        var showSortSheet by remember { mutableStateOf(false) }
        var selectedSortIdx by remember { mutableIntStateOf(0) }

        SecondaryIosScaffold {
            val backdrop = LocalLiquidBackdrop.current
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPad)
            ) {
                // Apple Music Full-Bleed Artist Banner
                item(key = "artist_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                    ) {
                        NetworkArtwork(
                            url = artistImageState,
                            shape = RoundedRectangle(0.dp),
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color.Transparent,
                                            colors.background.copy(alpha = 0.85f),
                                            colors.background
                                        )
                                    )
                                )
                        )

                        LiquidIconButton(
                            icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                            contentDescription = "Back",
                            onClick = { finish() },
                            backdrop = backdrop,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        )

                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ARTIST",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                                    color = colors.accent
                                )
                                Text(
                                    text = artistNameState.ifBlank { "Artist" },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.displayLarge,
                                    color = colors.label
                                )
                            }
                            if (topSongs.isNotEmpty()) {
                                Spacer(Modifier.width(12.dp))
                                LiquidIconButton(
                                    icon = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play Top Songs",
                                    size = 52.dp,
                                    iconSize = 28.dp,
                                    backdrop = backdrop,
                                    tint = colors.accent,
                                    iconTint = colors.onAccent,
                                    onClick = {
                                        val ids = topSongs.mapNotNull { it.id }
                                        if (ids.isNotEmpty()) {
                                            haptics.confirm()
                                            MusicPlayerManager.trackQueue = ArrayList(ids)
                                            MusicPlayerManager.track_position = 0
                                            startActivity(Intent(context, MusicOverviewActivity::class.java).putExtra("id", ids[0]))
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // Top Songs
                if (isLoadingState && topSongs.isEmpty()) {
                    items(5) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            IosTrackRow(title = "<shimmer>", subtitle = "", imageUrl = "<shimmer>", onClick = {})
                        }
                    }
                } else if (topSongs.isNotEmpty()) {
                    item(key = "top_songs_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Top Songs", style = MaterialTheme.typography.headlineMedium, color = colors.label)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LiquidIconButton(
                                    icon = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Sort Songs",
                                    size = 34.dp,
                                    iconSize = 18.dp,
                                    backdrop = backdrop,
                                    onClick = { showSortSheet = true }
                                )
                                LiquidPillButton(
                                    onClick = {
                                        startActivity(
                                            Intent(context, SeeMoreActivity::class.java)
                                                .putExtra("id", artistId)
                                                .putExtra("type", ActivitySeeMoreListAdapter.Mode.TOP_SONGS.name)
                                                .putExtra("artist_name", artistNameState)
                                        )
                                    },
                                    backdrop = backdrop,
                                    height = 34.dp,
                                    horizontalPadding = 12.dp
                                ) {
                                    Text("See All", style = MaterialTheme.typography.labelMedium, color = colors.label)
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    itemsIndexed(topSongs, key = { idx, s -> "ts_${s.id}_$idx" }) { idx, song ->
                        val img = song.image?.lastOrNull()?.url ?: artistImageState
                        val sub = "${song.album?.name().orEmpty()} • ${song.year ?: ""}".trim(' ', '•')
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)) {
                            IosTrackRow(
                                title = song.name(),
                                subtitle = sub,
                                imageUrl = img,
                                trackIdForQueue = song.id,
                                trackNumber = idx + 1,
                                isActive = playerState.musicId == song.id,
                                onClick = {
                                    val ids = topSongs.mapNotNull { it.id }
                                    MusicPlayerManager.trackQueue = ArrayList(ids)
                                    MusicPlayerManager.track_position = idx
                                    startActivity(Intent(context, MusicOverviewActivity::class.java).putExtra("id", song.id))
                                }
                            )
                        }
                    }
                    item(key = "ts_sp") { Spacer(Modifier.height(22.dp)) }
                }

                // Top Albums
                if (topAlbums.isNotEmpty()) {
                    item(key = "albums_hdr") {
                        IosSectionHeader(
                            title = "Albums",
                            actionLabel = "See All",
                            onActionClick = {
                                startActivity(
                                    Intent(context, SeeMoreActivity::class.java)
                                        .putExtra("id", artistId)
                                        .putExtra("type", ActivitySeeMoreListAdapter.Mode.TOP_ALBUMS.name)
                                        .putExtra("artist_name", artistNameState)
                                )
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(topAlbums, key = { "ta_${it.id}_${it.name()}" }) { album ->
                                val img = album.image?.lastOrNull()?.url.orEmpty()
                                val item = AlbumItem(album.name(), "${album.language ?: ""} ${album.year ?: ""}".trim(), img, album.id)
                                IosMediaCard(
                                    title = item.albumTitle(),
                                    subtitle = item.albumSubTitle(),
                                    imageUrl = img,
                                    onClick = {
                                        startActivity(
                                            Intent(context, ListActivity::class.java)
                                                .putExtra("type", "album")
                                                .putExtra("id", album.id)
                                                .putExtra("data", Gson().toJson(item))
                                        )
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }

                // Singles
                if (singles.isNotEmpty()) {
                    item(key = "singles_hdr") {
                        IosSectionHeader(title = "Singles & EPs")
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(singles, key = { "sn_${it.id}_${it.name()}" }) { album ->
                                val img = album.image?.lastOrNull()?.url.orEmpty()
                                val item = AlbumItem(album.name(), "${album.language ?: ""} ${album.year ?: ""}".trim(), img, album.id)
                                IosMediaCard(
                                    title = item.albumTitle(),
                                    subtitle = item.albumSubTitle(),
                                    imageUrl = img,
                                    onClick = {
                                        startActivity(
                                            Intent(context, ListActivity::class.java)
                                                .putExtra("type", "album")
                                                .putExtra("id", album.id)
                                                .putExtra("data", Gson().toJson(item))
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (showSortSheet) {
                val opts = listOf("Popularity", "Latest", "Alphabetical (A to Z)")
                LiquidModalSheet(onDismiss = { showSortSheet = false }, backdrop = backdrop) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Text("Sort Top Songs", style = MaterialTheme.typography.headlineMedium, color = colors.label)
                        Spacer(Modifier.height(12.dp))
                        IosGroupedSection {
                            opts.forEachIndexed { idx, label ->
                                IosGroupedRow(
                                    title = label,
                                    showDivider = idx < opts.lastIndex,
                                    trailing = {
                                        if (idx == selectedSortIdx) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.accent)
                                        }
                                    },
                                    onClick = {
                                        selectedSortIdx = idx
                                        sortSongs(idx)
                                        showSortSheet = false
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
