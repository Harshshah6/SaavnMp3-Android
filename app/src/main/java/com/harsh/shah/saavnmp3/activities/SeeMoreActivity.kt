package com.harsh.shah.saavnmp3.activities

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.adapters.ActivitySeeMoreListAdapter
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistAllAlbum
import com.harsh.shah.saavnmp3.records.ArtistAllSongs
import com.harsh.shah.saavnmp3.records.SongResponse.Song
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
import com.harsh.shah.saavnmp3.ui.components.LiquidTopBar
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.SecondaryIosScaffold
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TvFocusHelper

class SeeMoreActivity : AppCompatActivity() {

    private var artistId: String = ""
    private var artistName: String = ""
    private var mode = ActivitySeeMoreListAdapter.Mode.TOP_SONGS
    private var totalItems by mutableIntStateOf(0)
    private var currentPage by mutableIntStateOf(0)
    private var isLoading by mutableStateOf(false)

    private val songsList = mutableStateListOf<Song>()
    private val albumsList = mutableStateListOf<AlbumsSearch.Data.Results>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val extras = intent.extras
        if (extras == null) {
            finish()
            return
        }
        artistName = extras.getString("artist_name").orEmpty()
        artistId = extras.getString("id").orEmpty()
        val type = extras.getString("type", ActivitySeeMoreListAdapter.Mode.TOP_SONGS.name)
        mode = ActivitySeeMoreListAdapter.Mode.valueOf(type ?: ActivitySeeMoreListAdapter.Mode.TOP_SONGS.name)

        loadPage(0)

        setContent {
            MelotuneIosTheme {
                SeeMoreScreen()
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

    private fun loadPage(page: Int) {
        if (isLoading) return
        if (totalItems > 0 && page > 0 && page * 10 >= totalItems) return
        isLoading = true
        val apiManager = ApiManager(this)
        if (mode == ActivitySeeMoreListAdapter.Mode.TOP_SONGS) {
            apiManager.retrieveArtistSongs(artistId, page, null, null, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoading = false
                    val parsed = runCatching { Gson().fromJson(response, ArtistAllSongs::class.java) }.getOrNull()
                    if (parsed?.success != true) {
                        if (page == 0) finish()
                        return
                    }
                    val data = parsed.data ?: return
                    currentPage = page
                    totalItems = data.total
                    songsList.addAll(data.songs?.filterNotNull().orEmpty())
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    isLoading = false
                    Toast.makeText(this@SeeMoreActivity, message ?: "Error loading songs", Toast.LENGTH_SHORT).show()
                }
            })
        } else {
            apiManager.retrieveArtistAlbums(artistId, page, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoading = false
                    val parsed = runCatching { Gson().fromJson(response, ArtistAllAlbum::class.java) }.getOrNull()
                    if (parsed?.success != true) {
                        if (page == 0) finish()
                        return
                    }
                    val data = parsed.data ?: return
                    currentPage = page
                    totalItems = data.total
                    albumsList.addAll(data.albums?.filterNotNull().orEmpty())
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    isLoading = false
                    Toast.makeText(this@SeeMoreActivity, message ?: "Error loading albums", Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    @Composable
    private fun SeeMoreScreen() {
        val context = LocalContext.current
        val isTv = remember { TvFocusHelper.isTvDevice(context) }
        val playerState = rememberPlayerUiState()
        val bottomPad = if (playerState.hasActiveTrack && !isTv) 104.dp else 28.dp
        val listState = rememberLazyListState()

        val shouldLoadMore by remember {
            derivedStateOf {
                val total = listState.layoutInfo.totalItemsCount
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 4 && lastVisible >= total - 3
            }
        }
        LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore && !isLoading) {
                loadPage(currentPage + 1)
            }
        }

        SecondaryIosScaffold {
            val backdrop = LocalLiquidBackdrop.current
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 104.dp, bottom = bottomPad)
                ) {
                    if (mode == ActivitySeeMoreListAdapter.Mode.TOP_SONGS) {
                        itemsIndexed(songsList, key = { idx, s -> "sm_s_${s.id}_$idx" }) { idx, song ->
                            val img = song.image?.lastOrNull()?.url.orEmpty()
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                                IosTrackRow(
                                    title = song.name(),
                                    subtitle = song.artists?.primary?.joinToString(", ") { it?.name().orEmpty() }.orEmpty(),
                                    imageUrl = img,
                                    trackIdForQueue = song.id,
                                    trackNumber = idx + 1,
                                    isActive = playerState.musicId == song.id,
                                    onClick = {
                                        val ids = songsList.mapNotNull { it.id }
                                        MusicPlayerManager.trackQueue = ArrayList(ids)
                                        MusicPlayerManager.track_position = idx
                                        startActivity(Intent(context, MusicOverviewActivity::class.java).putExtra("id", song.id))
                                    }
                                )
                            }
                        }
                    } else {
                        itemsIndexed(albumsList, key = { idx, a -> "sm_a_${a.id}_$idx" }) { _, album ->
                            val img = album.image?.lastOrNull()?.url.orEmpty()
                            val sub = "${album.language ?: ""} ${album.year ?: ""}".trim()
                            Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                                IosTrackRow(
                                    title = album.name(),
                                    subtitle = sub,
                                    imageUrl = img,
                                    trailingBadge = "Album",
                                    onClick = {
                                        val item = AlbumItem(album.name(), sub, img, album.id)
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

                    if (isLoading) {
                        item(key = "loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = IosTheme.colors.accent)
                            }
                        }
                    }
                }

                Column(modifier = Modifier.align(Alignment.TopCenter)) {
                    LiquidTopBar(
                        title = artistName.ifBlank { if (mode == ActivitySeeMoreListAdapter.Mode.TOP_SONGS) "Top Songs" else "Top Albums" },
                        subtitle = if (mode == ActivitySeeMoreListAdapter.Mode.TOP_SONGS) "All Songs" else "Discography",
                        onBack = { finish() },
                        backdrop = backdrop
                    )
                }
            }
        }
    }
}
