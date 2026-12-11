package com.harsh.shah.saavnmp3.ui.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import android.os.SystemClock
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.BaseApplicationClass
import com.harsh.shah.saavnmp3.activities.AboutActivity
import com.harsh.shah.saavnmp3.activities.ArtistProfileActivity
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.activities.SettingsActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistsSearch
import com.harsh.shah.saavnmp3.records.ChartsResponse
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.SongSearch
import com.harsh.shah.saavnmp3.records.TrendingSongsResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.ui.components.IosArtistCircleCard
import com.harsh.shah.saavnmp3.ui.components.IosFeaturedCard
import com.harsh.shah.saavnmp3.ui.components.IosMediaCard
import com.harsh.shah.saavnmp3.ui.components.IosSectionHeader
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.RecommendationManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.kyant.shapes.Capsule
import kotlinx.coroutines.delay
import java.util.Calendar

private val HOME_LANGUAGES = listOf(
    "All", "Hindi", "English", "Punjabi", "Tamil", "Telugu",
    "Malayalam", "Kannada", "Bhojpuri", "Gujarati", "Marathi", "Bengali"
)

data class HomeFeedState(
    val trending: List<AlbumItem> = emptyList(),
    val recentlyPlayed: List<AlbumItem> = emptyList(),
    val recommendedTitle: String = "Made For You",
    val recommendedSubtitle: String = "",
    val recommended: List<AlbumItem> = emptyList(),
    val charts: List<AlbumItem> = emptyList(),
    val songs: List<AlbumItem> = emptyList(),
    val artists: List<ArtistsSearch.Data.Results> = emptyList(),
    val albums: List<AlbumItem> = emptyList(),
    val playlists: List<AlbumItem> = emptyList(),
    val savedLibraries: List<SavedLibraries.Library> = emptyList(),
    val isLoading: Boolean = true
)

private object HomeFeedCache {
    var feed: HomeFeedState? = null
    var language: String? = null
    var lastNetworkFetchMs: Long = 0L
}

private fun shimmerAlbumItems(): List<AlbumItem> =
    List(6) { AlbumItem("<shimmer>", "<shimmer>", "<shimmer>", "<shimmer>$it") }

private fun shimmerArtistItems(): List<ArtistsSearch.Data.Results> =
    List(6) { ArtistsSearch.Data.Results("<shimmer>$it", "<shimmer>", "<shimmer>", "<shimmer>", "<shimmer>", null) }

private fun timeGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        hour < 12 -> "GOOD MORNING"
        hour < 17 -> "GOOD AFTERNOON"
        else -> "GOOD EVENING"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    bottomPadding: Dp,
    onOpenSearchTab: () -> Unit,
    refreshSignal: Int = 0
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current
    val prefs = remember { SharedPreferenceManager.getInstance(context) }

    var selectedLang by remember { mutableStateOf(prefs.homeLanguageFilter) }
    var isRefreshing by remember { mutableStateOf(false) }
    var localRefreshCount by remember { mutableIntStateOf(0) }
    var lastHandledPullRefresh by remember { mutableIntStateOf(0) }
    var feed by remember {
        mutableStateOf(
            HomeFeedCache.feed?.takeIf { HomeFeedCache.language == selectedLang }
                ?: HomeFeedState(
                    trending = shimmerAlbumItems(),
                    charts = shimmerAlbumItems(),
                    songs = shimmerAlbumItems(),
                    artists = shimmerArtistItems(),
                    albums = shimmerAlbumItems(),
                    playlists = shimmerAlbumItems(),
                    isLoading = true
                )
        )
    }

    fun updateFeed(transform: (HomeFeedState) -> HomeFeedState) {
        val next = transform(feed)
        if (next != feed) {
            feed = next
            HomeFeedCache.feed = next
            HomeFeedCache.language = selectedLang
        }
    }

    fun loadLocalSections() {
        val recent = prefs.getRecentlyPlayed().map {
            AlbumItem(it.title.orEmpty(), it.description.orEmpty(), it.image.orEmpty(), it.id)
        }
        val saved = prefs.savedLibrariesData?.lists?.filterNotNull().orEmpty()
        updateFeed { it.copy(recentlyPlayed = recent, savedLibraries = saved) }

        RecommendationManager.getHomePersonalizedRecommendations(context) { title, subtitle, items ->
            val resolvedTitle = title.ifBlank { "Made For You" }
            updateFeed {
                it.copy(
                    recommendedTitle = resolvedTitle,
                    recommendedSubtitle = subtitle,
                    recommended = items
                )
            }
        }
    }

    fun loadOfflineFallbacks() {
        val appPrefs = BaseApplicationClass.sharedPreferenceManager ?: prefs
        val allowExplicit = SettingsActivity.SettingsSharedPrefManager(context).explicit
        val offlineSongs = appPrefs.homeSongsRecommended?.data?.results
            ?.filterNotNull()
            ?.filter { allowExplicit || !it.explicitContent }
            ?.map {
                AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
            }.orEmpty()
        val offlineArtists = appPrefs.homeArtistsRecommended?.data?.results?.filterNotNull().orEmpty()
        val offlineAlbums = appPrefs.homeAlbumsRecommended?.data?.results?.filterNotNull()?.map {
            AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
        }.orEmpty()
        val offlinePlaylists = appPrefs.homePlaylistRecommended?.data?.results?.filterNotNull()?.map {
            AlbumItem(it.name(), "", it.image?.lastOrNull()?.url.orEmpty(), it.id)
        }.orEmpty()
        val offlineTrending = appPrefs.homeTrendingSongs?.data
            ?.filterNotNull()
            ?.filter { allowExplicit || !it.explicitContent }
            ?.map {
                AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
            }.orEmpty()
        val offlineCharts = appPrefs.homeCharts?.data?.filterNotNull()?.map {
            val sub = buildString {
                append(it.songCount ?: 0)
                append(" songs")
                if (!it.language.isNullOrBlank()) append(" • ${it.language}")
            }
            AlbumItem(it.name(), sub, it.image?.lastOrNull()?.url.orEmpty(), it.id)
        }.orEmpty()

        updateFeed {
            it.copy(
                songs = if (it.songs.none { s -> s.albumTitle != "<shimmer>" }) offlineSongs else it.songs,
                artists = if (it.artists.none { a -> a.name() != "<shimmer>" }) offlineArtists else it.artists,
                albums = if (it.albums.none { a -> a.albumTitle != "<shimmer>" }) offlineAlbums else it.albums,
                playlists = if (it.playlists.none { p -> p.albumTitle != "<shimmer>" }) offlinePlaylists else it.playlists,
                trending = if (it.trending.none { t -> t.albumTitle != "<shimmer>" }) offlineTrending else it.trending,
                charts = if (it.charts.none { c -> c.albumTitle != "<shimmer>" }) offlineCharts else it.charts,
                isLoading = false
            )
        }
    }

    fun fetchAllFeeds(lang: String) {
        HomeFeedCache.language = lang
        HomeFeedCache.lastNetworkFetchMs = SystemClock.elapsedRealtime()
        loadLocalSections()
        val apiManager = ApiManager(context)
        val allowExplicit = SettingsActivity.SettingsSharedPrefManager(context).explicit
        val apiLang = if (lang.equals("All", ignoreCase = true)) "hindi" else lang.lowercase()

        val songQuery = if (lang.equals("All", ignoreCase = true)) {
            listOf("2025", "2026", "Hits", "Latest", "Romantic", "Chill", "Lo-Fi", "Dance", "Hindi").random()
        } else {
            listOf("$lang Hits", "$lang 2026", "$lang Latest", "$lang Romantic", lang).random()
        }
        val artistQuery = if (lang.equals("All", ignoreCase = true)) " " else lang
        val albumQuery = if (lang.equals("All", ignoreCase = true)) {
            listOf("2025", "2026", "Hits", "Latest", "New", "Romantic", "Pop").random()
        } else {
            listOf("$lang Hits", "$lang 2026", "$lang Latest", lang).random()
        }
        val playlistQuery = if (lang.equals("All", ignoreCase = true)) {
            listOf("2025", "2026", "Hits", "Latest", "Trending", "Party", "Chill").random()
        } else {
            listOf("$lang Hits", "Best of $lang", "$lang Top 50", lang).random()
        }

        apiManager.retrieveTrending("song", apiLang, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, TrendingSongsResponse::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeTrendingSongs = parsed
                    val list = parsed.data?.filterNotNull()?.filter { allowExplicit || !it.explicitContent }?.map {
                        AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
                    }.orEmpty()
                    updateFeed { it.copy(trending = list, isLoading = false) }
                } else {
                    loadOfflineFallbacks()
                }
                isRefreshing = false
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
                isRefreshing = false
            }
        })

        apiManager.retrieveCharts(object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, ChartsResponse::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeCharts = parsed
                    val list = parsed.data?.filterNotNull()?.map {
                        val sub = buildString {
                            append(it.songCount ?: 0)
                            append(" songs")
                            if (!it.language.isNullOrBlank()) append(" • ${it.language}")
                        }
                        AlbumItem(it.name(), sub, it.image?.lastOrNull()?.url.orEmpty(), it.id)
                    }.orEmpty()
                    updateFeed { it.copy(charts = list) }
                } else {
                    loadOfflineFallbacks()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
            }
        })

        apiManager.searchSongs(songQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, SongSearch::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeSongsRecommended = parsed
                    val list = parsed.data?.results?.filterNotNull()?.filter { allowExplicit || !it.explicitContent }?.map {
                        AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
                    }.orEmpty()
                    updateFeed { it.copy(songs = list, isLoading = false) }
                } else {
                    loadOfflineFallbacks()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
            }
        })

        apiManager.searchArtists(artistQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, ArtistsSearch::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeArtistsRecommended = parsed
                    updateFeed { it.copy(artists = parsed.data?.results?.filterNotNull().orEmpty()) }
                } else {
                    loadOfflineFallbacks()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
            }
        })

        apiManager.searchAlbums(albumQuery, 0, 15, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, AlbumsSearch::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homeAlbumsRecommended = parsed
                    val list = parsed.data?.results?.filterNotNull()?.map {
                        AlbumItem(it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), it.id)
                    }.orEmpty()
                    updateFeed { it.copy(albums = list) }
                } else {
                    loadOfflineFallbacks()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
            }
        })

        apiManager.searchPlaylists(playlistQuery, null, null, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                val parsed = runCatching { Gson().fromJson(response, PlaylistsSearch::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    BaseApplicationClass.sharedPreferenceManager?.homePlaylistRecommended = parsed
                    val list = parsed.data?.results?.filterNotNull()?.map {
                        AlbumItem(it.name(), "Curated Playlist", it.image?.lastOrNull()?.url.orEmpty(), it.id)
                    }.orEmpty()
                    updateFeed { it.copy(playlists = list) }
                } else {
                    loadOfflineFallbacks()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                loadOfflineFallbacks()
            }
        })
    }

    LaunchedEffect(selectedLang, localRefreshCount, refreshSignal) {
        // Let tab/activity transition animations settle cleanly before running I/O or list updates
        delay(340L)
        val isPullRefresh = localRefreshCount != lastHandledPullRefresh
        lastHandledPullRefresh = localRefreshCount
        val now = SystemClock.elapsedRealtime()
        val cacheFresh = HomeFeedCache.feed != null &&
            HomeFeedCache.language == selectedLang &&
            !feed.isLoading &&
            (now - HomeFeedCache.lastNetworkFetchMs) < 180_000L

        if (isPullRefresh || !cacheFresh) {
            fetchAllFeeds(selectedLang)
        } else {
            loadLocalSections()
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            haptics.tap()
            isRefreshing = true
            feed = feed.copy(
                trending = shimmerAlbumItems(),
                charts = shimmerAlbumItems(),
                songs = shimmerAlbumItems(),
                artists = shimmerArtistItems(),
                albums = shimmerAlbumItems(),
                playlists = shimmerAlbumItems(),
                isLoading = true
            )
            localRefreshCount++
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding)
        ) {
            // Large iOS Navigation Title Header
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = timeGreeting(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 1.0.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = colors.accent
                        )
                        Text(
                            text = "Listen Now",
                            style = MaterialTheme.typography.displayLarge,
                            color = colors.label
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LiquidIconButton(
                            icon = Icons.Rounded.Search,
                            contentDescription = "Search",
                            onClick = onOpenSearchTab,
                            backdrop = backdrop
                        )
                        LiquidIconButton(
                            icon = Icons.Rounded.Info,
                            contentDescription = "About Melotune",
                            onClick = {
                                context.startActivity(Intent(context, AboutActivity::class.java))
                            },
                            backdrop = backdrop
                        )
                    }
                }
            }

            // Language Filter Pills
            item(key = "languages") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HOME_LANGUAGES.forEach { lang ->
                        val isSelected = selectedLang.equals(lang, ignoreCase = true)
                        val pillBg = if (isSelected) colors.accent else colors.secondaryBackground
                        val pillText = if (isSelected) colors.onAccent else colors.label
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(pillBg)
                                .border(
                                    0.6.dp,
                                    if (isSelected) colors.accent else colors.separator,
                                    Capsule()
                                )
                                .clickable {
                                    if (!isSelected) {
                                        haptics.tick()
                                        prefs.homeLanguageFilter = lang
                                        selectedLang = lang
                                        feed = feed.copy(
                                            trending = shimmerAlbumItems(),
                                            songs = shimmerAlbumItems(),
                                            artists = shimmerArtistItems(),
                                            albums = shimmerAlbumItems(),
                                            playlists = shimmerAlbumItems(),
                                            isLoading = true
                                        )
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = lang,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                color = pillText
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            // Trending Spotlight Carousel (Apple Music Editorial style)
            if (feed.trending.isNotEmpty()) {
                item(key = "trending") {
                    IosSectionHeader(title = "Trending Now", subtitle = "Top hits spinning right now")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.trending, key = { "tr_${it.id}_${it.albumTitle}" }) { item ->
                            IosFeaturedCard(
                                eyebrow = "Trending",
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = { openSong(context, item.id) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Recently Played
            if (feed.recentlyPlayed.isNotEmpty()) {
                item(key = "recent") {
                    IosSectionHeader(title = "Recently Played")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.recentlyPlayed, key = { "rec_${it.id}_${it.albumTitle}" }) { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = { openSong(context, item.id) },
                                onLongClick = { quickQueueSong(context, item) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Personalized Recommendations
            if (feed.recommended.isNotEmpty()) {
                item(key = "recommended") {
                    IosSectionHeader(
                        title = feed.recommendedTitle,
                        subtitle = feed.recommendedSubtitle.ifBlank { null }
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.recommended, key = { "rm_${it.id}_${it.albumTitle}" }) { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = { openSong(context, item.id) },
                                onLongClick = { quickQueueSong(context, item) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Top Charts
            if (feed.charts.isNotEmpty()) {
                item(key = "charts") {
                    IosSectionHeader(title = "Top Charts", subtitle = "Curated rankings & countdowns")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.charts, key = { "ch_${it.id}_${it.albumTitle}" }) { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                width = 166.dp,
                                badgeText = "Chart",
                                onClick = { openList(context, "playlist", item) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Popular Songs
            if (feed.songs.isNotEmpty()) {
                item(key = "songs") {
                    IosSectionHeader(title = "Popular Songs", subtitle = "Long-press any track to queue")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.songs, key = { "sg_${it.id}_${it.albumTitle}" }) { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = { openSong(context, item.id) },
                                onLongClick = { quickQueueSong(context, item) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Popular Artists
            if (feed.artists.isNotEmpty()) {
                item(key = "artists") {
                    IosSectionHeader(title = "Featured Artists")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(feed.artists, key = { "ar_${it.id}_${it.name()}" }) { artist ->
                            val img = artist.image?.lastOrNull()?.url.orEmpty()
                            IosArtistCircleCard(
                                name = artist.name(),
                                imageUrl = img,
                                onClick = {
                                    context.startActivity(
                                        Intent(context, ArtistProfileActivity::class.java).putExtra(
                                            "data",
                                            Gson().toJson(BasicDataRecord(artist.id, artist.name(), "", img))
                                        )
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Popular Albums
            if (feed.albums.isNotEmpty()) {
                item(key = "albums") {
                    IosSectionHeader(title = "Albums For You")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.albums, key = { "al_${it.id}_${it.albumTitle}" }) { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = { openList(context, "album", item) }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Saved Libraries quick access
            if (feed.savedLibraries.isNotEmpty()) {
                item(key = "saved") {
                    IosSectionHeader(title = "Your Playlists")
                    Spacer(Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(feed.savedLibraries, key = { "sv_${it.id}_${it.name}" }) { lib ->
                            val item = AlbumItem(lib.name.orEmpty(), lib.description.orEmpty(), lib.image.orEmpty(), lib.id)
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                onClick = {
                                    context.startActivity(
                                        Intent(context, ListActivity::class.java)
                                            .putExtra("data", Gson().toJson(item))
                                            .putExtra("type", if (lib.isAlbum) "album" else "playlist")
                                            .putExtra("createdByUser", lib.isCreatedByUser)
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }

            // Curated Playlists 2-column grid
            if (feed.playlists.isNotEmpty()) {
                item(key = "playlists_hdr") {
                    IosSectionHeader(title = "Browse Playlists", subtitle = "Handpicked moods & mixes")
                    Spacer(Modifier.height(12.dp))
                }
                val rows = feed.playlists.chunked(2)
                items(rows.size, key = { "pl_row_$it" }) { rowIdx ->
                    val pair = rows[rowIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        pair.forEach { item ->
                            IosMediaCard(
                                title = item.albumTitle(),
                                subtitle = item.albumSubTitle(),
                                imageUrl = item.albumCover,
                                width = 160.dp,
                                onClick = { openList(context, "playlist", item) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

private fun openSong(context: Context, songId: String?) {
    if (songId.isNullOrBlank()) return
    MusicPlayerManager.beginUserSelection(trackId = songId, queue = listOf(songId), position = 0)
    context.startActivity(
        Intent(context, MusicOverviewActivity::class.java)
            .putExtra("id", songId)
            .putExtra("type", "clear")
    )
}

private fun openList(context: Context, type: String, item: AlbumItem) {
    context.startActivity(
        Intent(context, ListActivity::class.java)
            .putExtra("type", type)
            .putExtra("id", item.id)
            .putExtra("data", Gson().toJson(item))
    )
}

private fun quickQueueSong(context: Context, item: AlbumItem) {
    if (item.id.isNullOrBlank()) return
    MusicPlayerManager.addToQueue(item.id)
    Toast.makeText(context, "Added \"${item.albumTitle}\" to queue", Toast.LENGTH_SHORT).show()
}
