package com.harsh.shah.saavnmp3.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.activities.ArtistProfileActivity
import com.harsh.shah.saavnmp3.activities.ListActivity
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.activities.SettingsActivity
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.model.SearchListItem
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.AlbumsSearch
import com.harsh.shah.saavnmp3.records.ArtistsSearch
import com.harsh.shah.saavnmp3.records.GlobalSearch
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.SongSearch
import com.harsh.shah.saavnmp3.ui.components.GlassProminence
import com.harsh.shah.saavnmp3.ui.components.IosSectionHeader
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
import com.harsh.shah.saavnmp3.ui.components.LiquidGlassSurface
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LiquidSegmentedControl
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay

private const val HISTORY_PREFS = "search_history"
private const val HISTORY_KEY = "queries"
private const val MAX_HISTORY = 8

private data class BrowseGenreTile(
    val title: String,
    val query: String,
    val startColor: Color,
    val endColor: Color
)

private val BROWSE_GENRES = listOf(
    BrowseGenreTile("Trending Hits", "Trending Hits", Color(0xFFFA2D48), Color(0xFFFF6B6B)),
    BrowseGenreTile("Lo-Fi & Chill", "Lo-Fi Chill", Color(0xFF5E5CE6), Color(0xFF32ADE6)),
    BrowseGenreTile("Bollywood Love", "Hindi Romantic", Color(0xFFFF2D55), Color(0xFFAF52DE)),
    BrowseGenreTile("Punjabi Beats", "Punjabi Hits", Color(0xFFFF9500), Color(0xFFFFCC00)),
    BrowseGenreTile("Workout Energy", "Workout", Color(0xFF30D158), Color(0xFF00C7BE)),
    BrowseGenreTile("Indie & Acoustic", "Indie Acoustic", Color(0xFF0A84FF), Color(0xFF5AC8FA)),
    BrowseGenreTile("90s Classics", "90s Bollywood", Color(0xFFBF5AF2), Color(0xFF5E5CE6)),
    BrowseGenreTile("Devotional", "Devotional", Color(0xFFFF6B35), Color(0xFFF7931E))
)

private fun loadSearchHistory(context: Context): List<String> {
    val prefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
    val set = prefs.getStringSet(HISTORY_KEY, emptySet()) ?: emptySet()
    return set.mapNotNull { entry ->
        val idx = entry.indexOf(':')
        if (idx < 0) null else Pair(entry.substring(0, idx).toIntOrNull() ?: 0, entry.substring(idx + 1))
    }.sortedByDescending { it.first }.map { it.second }
}

private fun addSearchHistory(context: Context, query: String) {
    if (query.isBlank()) return
    val current = loadSearchHistory(context).toMutableList()
    current.remove(query)
    current.add(0, query)
    val trimmed = current.take(MAX_HISTORY)
    val set = trimmed.mapIndexed { idx, q -> "${trimmed.size - idx}:$q" }.toSet()
    context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).edit().putStringSet(HISTORY_KEY, set).apply()
}

private fun clearSearchHistory(context: Context) {
    context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE).edit().putStringSet(HISTORY_KEY, emptySet()).apply()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    val backdrop = LocalLiquidBackdrop.current
    val focusManager = LocalFocusManager.current

    var queryText by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableIntStateOf(0) } // 0=All, 1=Songs, 2=Albums, 3=Playlists, 4=Artists
    var searchHistory by remember { mutableStateOf(loadSearchHistory(context)) }
    var isSearching by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    var globalSearchCache by remember { mutableStateOf<GlobalSearch?>(null) }
    val resultsList = remember { mutableStateListOf<SearchListItem>() }
    val listState = rememberLazyListState()

    val categories = listOf("All", "Songs", "Albums", "Playlists", "Artists")

    fun buildResultsFromGlobal(gs: GlobalSearch, categoryIndex: Int, query: String) {
        val allowExplicit = SettingsActivity.SettingsSharedPrefManager(context).explicit
        val out = mutableListOf<SearchListItem>()

        fun addSongs() {
            gs.data?.songs?.results?.forEach { item ->
                if (item == null) return@forEach
                if (!allowExplicit && item.description().contains("(Explicit)", ignoreCase = true)) return@forEach
                out.add(
                    SearchListItem(
                        item.id,
                        item.title(),
                        item.description(),
                        item.image?.lastOrNull()?.url.orEmpty(),
                        SearchListItem.Type.SONG
                    )
                )
            }
        }

        fun addAlbums() {
            gs.data?.albums?.results?.forEach { item ->
                if (item == null) return@forEach
                out.add(
                    SearchListItem(
                        item.id,
                        item.title(),
                        item.description(),
                        item.image?.lastOrNull()?.url.orEmpty(),
                        SearchListItem.Type.ALBUM
                    )
                )
            }
        }

        fun addPlaylists() {
            gs.data?.playlists?.results?.forEach { item ->
                if (item == null) return@forEach
                out.add(
                    SearchListItem(
                        item.id,
                        item.title(),
                        item.description(),
                        item.image?.lastOrNull()?.url.orEmpty(),
                        SearchListItem.Type.PLAYLIST
                    )
                )
            }
        }

        fun addArtists() {
            gs.data?.artists?.results?.forEach { item ->
                if (item == null) return@forEach
                out.add(
                    SearchListItem(
                        item.id,
                        item.title(),
                        item.description(),
                        item.image?.lastOrNull()?.url.orEmpty(),
                        SearchListItem.Type.ARTIST
                    )
                )
            }
        }

        when (categoryIndex) {
            0 -> {
                gs.data?.topQuery?.results?.forEach { item ->
                    if (item == null) return@forEach
                    val typeStr = item.type ?: return@forEach
                    if (typeStr in listOf("song", "album", "playlist", "artist")) {
                        out.add(
                            SearchListItem(
                                item.id,
                                item.title(),
                                item.description(),
                                item.image?.lastOrNull()?.url.orEmpty(),
                                SearchListItem.Type.valueOf(typeStr.uppercase())
                            )
                        )
                    }
                }
                addSongs(); addAlbums(); addPlaylists(); addArtists()
                resultsList.clear()
                resultsList.addAll(out.distinctBy { it.id })
            }
            1 -> {
                addSongs()
                resultsList.clear()
                resultsList.addAll(out)
                if (query.isNotBlank()) {
                    ApiManager(context).searchSongs(query, 0, 30, object : RequestNetwork.RequestListener {
                        override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                            if (query != activeQuery || selectedCategory != 1) return
                            val parsed = runCatching { Gson().fromJson(response, SongSearch::class.java) }.getOrNull()
                            if (parsed?.success == true) {
                                val songs = parsed.data?.results?.filterNotNull()
                                    ?.filter { allowExplicit || !it.explicitContent }
                                    ?.map {
                                        SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.SONG)
                                    }.orEmpty()
                                if (songs.isNotEmpty()) {
                                    resultsList.clear()
                                    resultsList.addAll(songs)
                                }
                            }
                        }
                        override fun onErrorResponse(tag: String?, message: String?) {}
                    })
                }
            }
            2 -> {
                addAlbums()
                resultsList.clear()
                resultsList.addAll(out)
                if (query.isNotBlank()) {
                    ApiManager(context).searchAlbums(query, 0, 30, object : RequestNetwork.RequestListener {
                        override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                            if (query != activeQuery || selectedCategory != 2) return
                            val parsed = runCatching { Gson().fromJson(response, AlbumsSearch::class.java) }.getOrNull()
                            if (parsed?.success == true) {
                                val albums = parsed.data?.results?.filterNotNull()?.map {
                                    SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.ALBUM)
                                }.orEmpty()
                                if (albums.isNotEmpty()) {
                                    resultsList.clear()
                                    resultsList.addAll(albums)
                                }
                            }
                        }
                        override fun onErrorResponse(tag: String?, message: String?) {}
                    })
                }
            }
            3 -> {
                addPlaylists()
                resultsList.clear()
                resultsList.addAll(out)
                if (query.isNotBlank()) {
                    ApiManager(context).searchPlaylists(query, 0, 30, object : RequestNetwork.RequestListener {
                        override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                            if (query != activeQuery || selectedCategory != 3) return
                            val parsed = runCatching { Gson().fromJson(response, PlaylistsSearch::class.java) }.getOrNull()
                            if (parsed?.success == true) {
                                val playlists = parsed.data?.results?.filterNotNull()?.map {
                                    SearchListItem(it.id, it.name(), "Playlist", it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.PLAYLIST)
                                }.orEmpty()
                                if (playlists.isNotEmpty()) {
                                    resultsList.clear()
                                    resultsList.addAll(playlists)
                                }
                            }
                        }
                        override fun onErrorResponse(tag: String?, message: String?) {}
                    })
                }
            }
            4 -> {
                addArtists()
                resultsList.clear()
                resultsList.addAll(out)
                if (query.isNotBlank()) {
                    ApiManager(context).searchArtists(query, 0, 30, object : RequestNetwork.RequestListener {
                        override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                            if (query != activeQuery || selectedCategory != 4) return
                            val parsed = runCatching { Gson().fromJson(response, ArtistsSearch::class.java) }.getOrNull()
                            if (parsed?.success == true) {
                                val artists = parsed.data?.results?.filterNotNull()?.map {
                                    SearchListItem(it.id, it.name(), it.role ?: "Artist", it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.ARTIST)
                                }.orEmpty()
                                if (artists.isNotEmpty()) {
                                    resultsList.clear()
                                    resultsList.addAll(artists)
                                }
                            }
                        }
                        override fun onErrorResponse(tag: String?, message: String?) {}
                    })
                }
            }
        }
    }

    fun executeSearch(q: String) {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) {
            activeQuery = ""
            isSearching = false
            resultsList.clear()
            return
        }
        if ((trimmed.startsWith("http") || trimmed.startsWith("www")) && trimmed.contains("jiosaavn.com")) {
            context.startActivity(Intent(Intent.ACTION_VIEW, trimmed.toUri()))
            return
        }
        activeQuery = trimmed
        currentPage = 0
        isSearching = true
        addSearchHistory(context, trimmed)
        searchHistory = loadSearchHistory(context)

        val sharedPrefs = SharedPreferenceManager.getInstance(context)
        ApiManager(context).globalSearch(trimmed, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                if (trimmed != activeQuery) return
                isSearching = false
                val parsed = runCatching { Gson().fromJson(response, GlobalSearch::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    globalSearchCache = parsed
                    sharedPrefs.setSearchResultCache(trimmed, parsed)
                    buildResultsFromGlobal(parsed, selectedCategory, trimmed)
                } else {
                    sharedPrefs.getSearchResult(trimmed)?.let { cached ->
                        globalSearchCache = cached
                        buildResultsFromGlobal(cached, selectedCategory, trimmed)
                    }
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                if (trimmed != activeQuery) return
                isSearching = false
                sharedPrefs.getSearchResult(trimmed)?.let { cached ->
                    globalSearchCache = cached
                    buildResultsFromGlobal(cached, selectedCategory, trimmed)
                }
            }
        })
    }

    fun loadMore() {
        val q = activeQuery
        if (q.isBlank() || isLoadingMore || selectedCategory == 0) return
        isLoadingMore = true
        val nextPage = currentPage + 1
        val allowExplicit = SettingsActivity.SettingsSharedPrefManager(context).explicit
        when (selectedCategory) {
            1 -> ApiManager(context).searchSongs(q, nextPage, 20, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingMore = false
                    if (q != activeQuery) return
                    val parsed = runCatching { Gson().fromJson(response, SongSearch::class.java) }.getOrNull()
                    val items = parsed?.data?.results?.filterNotNull()
                        ?.filter { allowExplicit || !it.explicitContent }
                        ?.map { SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.SONG) }
                        .orEmpty()
                    if (items.isNotEmpty()) {
                        currentPage = nextPage
                        resultsList.addAll(items)
                    }
                }
                override fun onErrorResponse(tag: String?, message: String?) { isLoadingMore = false }
            })
            2 -> ApiManager(context).searchAlbums(q, nextPage, 20, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingMore = false
                    if (q != activeQuery) return
                    val parsed = runCatching { Gson().fromJson(response, AlbumsSearch::class.java) }.getOrNull()
                    val items = parsed?.data?.results?.filterNotNull()?.map {
                        SearchListItem(it.id, it.name(), "${it.language ?: ""} ${it.year ?: ""}".trim(), it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.ALBUM)
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        currentPage = nextPage
                        resultsList.addAll(items)
                    }
                }
                override fun onErrorResponse(tag: String?, message: String?) { isLoadingMore = false }
            })
            3 -> ApiManager(context).searchPlaylists(q, nextPage, 20, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingMore = false
                    if (q != activeQuery) return
                    val parsed = runCatching { Gson().fromJson(response, PlaylistsSearch::class.java) }.getOrNull()
                    val items = parsed?.data?.results?.filterNotNull()?.map {
                        SearchListItem(it.id, it.name(), "Playlist", it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.PLAYLIST)
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        currentPage = nextPage
                        resultsList.addAll(items)
                    }
                }
                override fun onErrorResponse(tag: String?, message: String?) { isLoadingMore = false }
            })
            4 -> ApiManager(context).searchArtists(q, nextPage, 20, object : RequestNetwork.RequestListener {
                override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                    isLoadingMore = false
                    if (q != activeQuery) return
                    val parsed = runCatching { Gson().fromJson(response, ArtistsSearch::class.java) }.getOrNull()
                    val items = parsed?.data?.results?.filterNotNull()?.map {
                        SearchListItem(it.id, it.name(), it.role ?: "Artist", it.image?.lastOrNull()?.url.orEmpty(), SearchListItem.Type.ARTIST)
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        currentPage = nextPage
                        resultsList.addAll(items)
                    }
                }
                override fun onErrorResponse(tag: String?, message: String?) { isLoadingMore = false }
            })
            else -> isLoadingMore = false
        }
    }

    // Debounced live search
    LaunchedEffect(queryText) {
        if (queryText.isBlank()) {
            activeQuery = ""
            isSearching = false
            resultsList.clear()
        } else {
            delay(450)
            executeSearch(queryText)
        }
    }

    val shouldPaginate by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 4 && lastVisible >= total - 3
        }
    }
    LaunchedEffect(shouldPaginate) {
        if (shouldPaginate && activeQuery.isNotBlank() && selectedCategory != 0) {
            loadMore()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding)
    ) {
        // Header + Liquid Glass Search Bar
        item(key = "search_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp, vertical = 12.dp)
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
                        text = "Search",
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.label
                    )
                }

                Spacer(Modifier.height(14.dp))

                LiquidGlassSurface(
                    backdrop = backdrop,
                    shape = Capsule(),
                    prominence = GlassProminence.Regular,
                    blurRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.secondaryLabel,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (queryText.isEmpty()) {
                                Text(
                                    text = "Songs, Artists, Albums or URLs",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.tertiaryLabel
                                )
                            }
                            BasicTextField(
                                value = queryText,
                                onValueChange = { queryText = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.label),
                                cursorBrush = SolidColor(colors.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        haptics.tap()
                                        focusManager.clearFocus()
                                        executeSearch(queryText)
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (queryText.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = colors.secondaryLabel,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable {
                                        haptics.tap()
                                        queryText = ""
                                    }
                            )
                        }
                    }
                }

                if (queryText.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    LiquidSegmentedControl(
                        items = categories,
                        selectedIndex = selectedCategory,
                        onSelect = { idx ->
                            selectedCategory = idx
                            currentPage = 0
                            globalSearchCache?.let { gs ->
                                buildResultsFromGlobal(gs, idx, activeQuery)
                            }
                        },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (queryText.isBlank()) {
            // Recent Searches
            if (searchHistory.isNotEmpty()) {
                item(key = "history") {
                    Spacer(Modifier.height(6.dp))
                    IosSectionHeader(
                        title = "Recent Searches",
                        actionLabel = "Clear",
                        onActionClick = {
                            clearSearchHistory(context)
                            searchHistory = emptyList()
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        searchHistory.forEach { term ->
                            LiquidPillButton(
                                onClick = {
                                    queryText = term
                                    executeSearch(term)
                                },
                                backdrop = backdrop,
                                height = 36.dp,
                                horizontalPadding = 14.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = colors.secondaryLabel,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = term,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                    color = colors.label
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }

            // Apple Music Browse Moods & Genres Grid
            item(key = "browse_hdr") {
                IosSectionHeader(title = "Browse Categories", subtitle = "Tap any mood to explore")
                Spacer(Modifier.height(12.dp))
            }

            val genreRows = BROWSE_GENRES.chunked(2)
            itemsIndexed(genreRows, key = { idx, _ -> "genre_row_$idx" }) { _, pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { tile ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(88.dp)
                                .clip(RoundedRectangle(18.dp))
                                .background(
                                    Brush.linearGradient(listOf(tile.startColor, tile.endColor))
                                )
                                .border(0.6.dp, Color.White.copy(alpha = 0.28f), RoundedRectangle(18.dp))
                                .clickable {
                                    haptics.tap()
                                    queryText = tile.query
                                    executeSearch(tile.query)
                                }
                                .padding(14.dp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White
                            )
                        }
                    }
                }
            }
        } else if (isSearching && resultsList.isEmpty()) {
            items(8) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                    IosTrackRow(
                        title = "<shimmer>",
                        subtitle = "",
                        imageUrl = "<shimmer>",
                        onClick = {}
                    )
                }
            }
        } else if (resultsList.isEmpty()) {
            item(key = "empty_search") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No results found for \"$activeQuery\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.secondaryLabel
                    )
                }
            }
        } else {
            itemsIndexed(
                resultsList,
                key = { idx, item -> "${item.type}_${item.id}_$idx" }
            ) { _, item ->
                val badge = when (item.type) {
                    SearchListItem.Type.SONG -> "Song"
                    SearchListItem.Type.ALBUM -> "Album"
                    SearchListItem.Type.PLAYLIST -> "Playlist"
                    SearchListItem.Type.ARTIST -> "Artist"
                    null -> ""
                }
                val titleStr = item.title.orEmpty()
                val subtitleStr = item.subtitle.orEmpty()
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                    IosTrackRow(
                        title = titleStr,
                        subtitle = subtitleStr,
                        imageUrl = item.coverImage,
                        trackIdForQueue = if (item.type == SearchListItem.Type.SONG) item.id else null,
                        trailingBadge = badge.ifBlank { null },
                        onClick = {
                            when (item.type) {
                                SearchListItem.Type.SONG -> {
                                    MusicPlayerManager.beginUserSelection(trackId = item.id, queue = listOf(item.id), position = 0)
                                    context.startActivity(
                                        Intent(context, MusicOverviewActivity::class.java)
                                            .putExtra("id", item.id)
                                            .putExtra("type", "clear")
                                    )
                                }
                                SearchListItem.Type.ALBUM -> {
                                    val albumItem = AlbumItem(titleStr, subtitleStr, item.coverImage, item.id)
                                    context.startActivity(
                                        Intent(context, ListActivity::class.java)
                                            .putExtra("type", "album")
                                            .putExtra("id", item.id)
                                            .putExtra("data", Gson().toJson(albumItem))
                                    )
                                }
                                SearchListItem.Type.PLAYLIST -> {
                                    val albumItem = AlbumItem(titleStr, subtitleStr, item.coverImage, item.id)
                                    context.startActivity(
                                        Intent(context, ListActivity::class.java)
                                            .putExtra("type", "playlist")
                                            .putExtra("id", item.id)
                                            .putExtra("data", Gson().toJson(albumItem))
                                    )
                                }
                                SearchListItem.Type.ARTIST -> {
                                    context.startActivity(
                                        Intent(context, ArtistProfileActivity::class.java).putExtra(
                                            "data",
                                            Gson().toJson(BasicDataRecord(item.id, titleStr, "", item.coverImage))
                                        )
                                    )
                                }
                                null -> Unit
                            }
                        }
                    )
                }
            }
        }
    }
}
