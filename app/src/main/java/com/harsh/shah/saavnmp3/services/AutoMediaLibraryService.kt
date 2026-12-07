package com.harsh.shah.saavnmp3.services

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaConstants
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListenableFutureTask
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.R
import com.harsh.shah.saavnmp3.activities.SettingsActivity
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.PlaylistSearch
import com.harsh.shah.saavnmp3.records.PlaylistsSearch
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.TrendingSongsResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Media3 MediaLibraryService powering the complete Android Auto experience:
 *
 *  - Browse tree: Trending (list) / Playlists (artwork grid) / Liked Songs (list)
 *  - Full-context queue-on-tap: tapping a song queues its surrounding list
 *  - Voice/keyboard search with cached results
 *  - Custom Now Playing actions: Favorite / Shuffle / Repeat
 *  - Playback resumption after process death
 *  - CDN URL expiry retry and car-friendly offline errors
 *
 * Reuses the app-wide ExoPlayer owned by MusicPlayerManager so the car and
 * the phone stay in perfect playback sync.
 */
@OptIn(UnstableApi::class)
class AutoMediaLibraryService : MediaLibraryService() {

    companion object {
        private const val TAG = "AutoMediaLibrarySvc"

        private const val ROOT_ID = "root"
        private const val TAB_TRENDING = "tab:trending"
        private const val TAB_PLAYLISTS = "tab:playlists"
        private const val TAB_LIKED = "tab:liked"
        private const val PREFIX_PLAYLIST = "playlist:"
        private const val PREFIX_SONG = AutoMediaIds.PREFIX_SONG

        private const val SCHEME_SAAVN = "saavn"
        private const val CTX_TRENDING = AutoMediaIds.CTX_TRENDING
        private const val CTX_PLAYLIST_PREFIX = AutoMediaIds.CTX_PLAYLIST_PREFIX
        private const val CTX_LIKED = AutoMediaIds.CTX_LIKED
        private const val CTX_SEARCH = AutoMediaIds.CTX_SEARCH

        /** In-memory stream URL cache keyed by songId. */
        private val urlCache = ConcurrentHashMap<String, String>()

        // Custom session command ids
        const val ACTION_TOGGLE_FAVORITE = "com.harsh.shah.saavnmp3.ACTION_TOGGLE_FAVORITE"
        const val ACTION_TOGGLE_SHUFFLE = "com.harsh.shah.saavnmp3.ACTION_TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.harsh.shah.saavnmp3.ACTION_CYCLE_REPEAT"

        // Persisted last-playback queue keys
        private const val KEY_LAST_QUEUE = "melotune_auto_last_queue"
        private const val KEY_LAST_INDEX = "melotune_auto_last_index"
        private const val KEY_LAST_POS = "melotune_auto_last_pos"
    }

    private var mediaSession: MediaLibrarySession? = null
    private val networkExecutor: ExecutorService = Executors.newFixedThreadPool(8)

    /** Cached browse/search context used for full-queue construction. */
    private var trendingCache: List<SongResponse.Song> = emptyList()
    private var trendingCacheLang: String = ""
    private val playlistCache = ConcurrentHashMap<String, List<SongResponse.Song>>()
    private val searchCache = ConcurrentHashMap<String, List<SongResponse.Song>>()

    /**
     * Tap generation: each onSetMediaItems bumps it on the callback thread,
     * and a queue built for an older generation is discarded instead of
     * clobbering the newer tap's playback.
     */
    private val queueGeneration = AtomicInteger(0)

    /** First-connect autoplay latch: at most one autoplay attempt per process. */
    private val autoplayDone = AtomicBoolean(false)

    private var retryInProgress = false

    override fun onCreate() {
        super.onCreate()
        MusicPlayerManager.init(this)
        val sharedPlayer = MusicPlayerManager.player!!

        sharedPlayer.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                persistPlaybackState()
                // Phone notification/widgets sync is handled by MusicPlayerManager's
                // own transition listener; here just refresh the car custom actions.
                mediaSession?.let { updateCustomLayout(it) }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) persistPlaybackState()
            }

            override fun onPlayerError(error: PlaybackException) {
                handlePlayerError(error)
            }
        })

        mediaSession = MediaLibrarySession.Builder(this, sharedPlayer, Callback())
            .setSessionActivity(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, com.harsh.shah.saavnmp3.activities.MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        networkExecutor.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------------
    // Callback
    // ------------------------------------------------------------------

    private inner class Callback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .build()
            updateCustomLayout(session)
            maybeAutoplayOnConnect()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            return when (customCommand.customAction) {
                ACTION_TOGGLE_FAVORITE -> {
                    // toggleFavorite does blocking network I/O: keep it off the main thread.
                    val task = ListenableFutureTask.create<SessionResult> {
                        toggleFavorite(session)
                        SessionResult(SessionResult.RESULT_SUCCESS)
                    }
                    networkExecutor.execute(task)
                    task
                }
                ACTION_TOGGLE_SHUFFLE -> {
                    MusicPlayerManager.player?.shuffleModeEnabled =
                        !(MusicPlayerManager.player?.shuffleModeEnabled ?: false)
                    updateCustomLayout(session)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_CYCLE_REPEAT -> {
                    val p = MusicPlayerManager.player
                    if (p != null) {
                        p.repeatMode = when (p.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    }
                    updateCustomLayout(session)
                    Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                else -> Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
        }

        // ------------------ Browse tree ------------------

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setIsBrowsable(true).setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .setTitle("Melotune")
                        .build()
                ).build()
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val futureTask = ListenableFutureTask.create<LibraryResult<ImmutableList<MediaItem>>> {
                try {
                    val kids = childrenBlocking(parentId)
                    Log.d(TAG, "browse: parent=$parentId count=${kids.size} ids0=${kids.take(3).map { it.mediaId }}")
                    LibraryResult.ofItemList(ImmutableList.copyOf(kids), params)
                } catch (e: Exception) {
                    Log.e(TAG, "children failed: $parentId", e)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                }
            }
            networkExecutor.execute(futureTask)
            return futureTask
        }

        // ------------------ Search ------------------

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val futureTask = ListenableFutureTask.create<LibraryResult<Void>> {
                try {
                    val songs = searchSongsBlocking(query)
                    searchCache[query] = songs
                    session.notifySearchResultChanged(browser, query, songs.size, params)
                    LibraryResult.ofVoid(params)
                } catch (e: Exception) {
                    Log.e(TAG, "search failed", e)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                }
            }
            networkExecutor.execute(futureTask)
            return futureTask
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val songs = searchCache[query] ?: emptyList()
            val items = songs.map { songItem("$PREFIX_SONG$CTX_SEARCH:${query}:${it.id ?: ""}", it) }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
        }

        // ------------------ Queue-on-tap / resolution ------------------

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            Log.d(TAG, "onAddMediaItems: count=${mediaItems.size} ids0=${mediaItems.take(3).map { it.mediaId }}")
            val futureTask = ListenableFutureTask.create<MutableList<MediaItem>> {
                resolveItemsBlocking(mediaItems)
            }
            networkExecutor.execute(futureTask)
            return futureTask
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            Log.d(TAG, "onSetMediaItems: ids=${mediaItems.map { it.mediaId }} startIndex=$startIndex startPosMs=$startPositionMs")
            val gen = queueGeneration.incrementAndGet()
            val futureTask = ListenableFutureTask.create<MediaSession.MediaItemsWithStartPosition> {
                buildFullQueueBlocking(mediaItems, startIndex, startPositionMs, gen)
            }
            networkExecutor.execute(futureTask)
            return futureTask
        }

        // ------------------ Playback resumption ------------------

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val futureTask = ListenableFutureTask.create<MediaSession.MediaItemsWithStartPosition> {
                readSavedQueueBlocking() ?: throw IllegalStateException("No resumable queue")
            }
            networkExecutor.execute(futureTask)
            return futureTask
        }
    }

    /**
     * Last queue persisted across drives, or null when there is nothing
     * resumable. Shared by resumption and autoplay-on-connect.
     */
    private fun readSavedQueueBlocking(): MediaSession.MediaItemsWithStartPosition? {
        val prefs = SharedPreferenceManager.getInstance(this@AutoMediaLibraryService)
        val idsJson = prefs.getJson(KEY_LAST_QUEUE)
        if (idsJson.isNullOrEmpty()) return null
        // Stored values are full mediaIds ("song:<ctx>:<songId>") or, from older
        // builds, raw stream URLs. Reduce to plain song ids and drop URLs.
        val ids = AutoMediaIds.normalizeResumptionIds(
            Gson().fromJson(idsJson, Array<String>::class.java).toList()
        )
        if (ids.isEmpty()) return null
        val index = prefs.getJson(KEY_LAST_INDEX)?.toIntOrNull() ?: 0
        val position = prefs.getJson(KEY_LAST_POS)?.toLongOrNull() ?: 0L

        val resolved = resolveSongIdsBlocking(ids)
        if (resolved.isEmpty()) return null
        return MediaSession.MediaItemsWithStartPosition(
            resolved,
            index.coerceIn(0, resolved.size - 1),
            position
        )
    }

    /**
     * Opt-in autoplay on car connect: with an empty, silent player, resume
     * the last queue if there is one, else start a trending mix — so audio
     * begins without any tap. Fire-and-forget: all work runs off the
     * callback thread, the tap generation keeps a racing tap authoritative,
     * and player calls hop to the main thread.
     */
    private fun maybeAutoplayOnConnect() {
        networkExecutor.execute {
            try {
                val player = MusicPlayerManager.player ?: return@execute
                val settingOn = try {
                    SettingsActivity.SettingsSharedPrefManager(this).autoplayOnCarConnect
                } catch (e: Exception) {
                    false
                }
                if (!AutoplayPolicy.shouldAutoplay(
                        settingOn, autoplayDone.get(), player.mediaItemCount, player.isPlaying
                    )
                ) {
                    Log.d(
                        TAG,
                        "autoplay: skip setting=$settingOn done=${autoplayDone.get()} " +
                            "count=${player.mediaItemCount} playing=${player.isPlaying}"
                    )
                    return@execute
                }
                // Latch first: concurrent connects must not build twice, and a
                // failed attempt must not retry on every later connect.
                if (!autoplayDone.compareAndSet(false, true)) return@execute
                val gen = queueGeneration.incrementAndGet()
                Log.d(TAG, "autoplay: starting gen=$gen")
                val queue = buildAutoplayQueueBlocking(gen) ?: return@execute
                if (gen != queueGeneration.get()) {
                    Log.i(TAG, "autoplay: stale gen=$gen, discarding")
                    return@execute
                }
                Handler(Looper.getMainLooper()).post {
                    try {
                        if (gen != queueGeneration.get()) return@post
                        player.setMediaItems(queue.mediaItems, queue.startIndex, queue.startPositionMs)
                        player.prepare()
                        player.play()
                        persistQueue(queue.mediaItems.map { it.mediaId }, queue.startIndex)
                        Log.d(TAG, "autoplay: playing idx=${queue.startIndex} count=${queue.mediaItems.size}")
                    } catch (e: Exception) {
                        Log.e(TAG, "autoplay: set/play failed", e)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "autoplay failed", e)
            }
        }
    }

    /**
     * Autoplay content: the saved queue when resumable, else a trending
     * mix (which honors the phone's language filter). Null when nothing
     * is playable, or when a newer tap superseded this attempt.
     */
    private fun buildAutoplayQueueBlocking(gen: Int): MediaSession.MediaItemsWithStartPosition? {
        readSavedQueueBlocking()?.let { return it }
        if (gen != queueGeneration.get()) return null
        val songs = fetchTrendingBlocking()
        if (songs.isEmpty()) return null
        if (gen != queueGeneration.get()) return null
        val items = songs.map { song ->
            songItem("$PREFIX_SONG$CTX_TRENDING:default:${song.id}", song, embeddedStreamUrl(song))
        }
        val resolved = resolveItemsBlocking(items.toMutableList())
        if (resolved.isEmpty()) return null
        return MediaSession.MediaItemsWithStartPosition(resolved, 0, C.TIME_UNSET)
    }

    // ------------------------------------------------------------------
    // Content building
    // ------------------------------------------------------------------

    private fun childrenBlocking(parentId: String): List<MediaItem> = when {
        parentId == ROOT_ID -> listOf(
            tabItem(TAB_TRENDING, "Trending", R.drawable.ic_recommendation, styleList()),
            tabItem(TAB_PLAYLISTS, "Playlists", R.drawable.baseline_library_music_24, styleGrid()),
            tabItem(TAB_LIKED, "Liked Songs", R.drawable.favorite_24px, styleList())
        )
        parentId == TAB_TRENDING -> {
            val songs = fetchTrendingBlocking()
            songs.map { songItem("$PREFIX_SONG$CTX_TRENDING:default:${it.id}", it) }
        }
        parentId == TAB_PLAYLISTS -> fetchFeaturedPlaylistsBlocking()
            .map { p ->
                val extras = styleGrid()
                MediaItem.Builder()
                    .setMediaId("$PREFIX_PLAYLIST${p.first}")
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setIsBrowsable(true).setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                            .setTitle(p.second)
                            .setArtworkUri(p.third?.let { Uri.parse(it) })
                            .setExtras(extras)
                            .build()
                    ).build()
            }
        parentId == TAB_LIKED -> {
            val songs = fetchLikedSongsBlocking()
            songs.map { songItem("$PREFIX_SONG$CTX_LIKED:default:${it.id}", it) }
        }
        parentId.startsWith(PREFIX_PLAYLIST) -> {
            val playlistId = parentId.removePrefix(PREFIX_PLAYLIST)
            val songs = fetchPlaylistSongsBlocking(playlistId)
            songs.map { songItem("$PREFIX_SONG$CTX_PLAYLIST_PREFIX$playlistId:${it.id}", it) }
        }
        else -> emptyList()
    }

    private fun tabItem(id: String, title: String, iconRes: Int, extras: Bundle): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setIsBrowsable(true).setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setTitle(title)
                    .setArtworkUri(Uri.parse("android.resource://${"com.harsh.shah.saavnmp3"}/$iconRes"))
                    .setExtras(extras)
                    .build()
            ).build()

    private fun songItem(
        mediaId: String,
        song: SongResponse.Song,
        preResolvedUrl: String? = null
    ): MediaItem {
        val artwork = song.image?.lastOrNull()?.url
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(preResolvedUrl ?: "${SCHEME_SAAVN}://${song.id}")
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setIsBrowsable(false).setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setTitle(song.name() ?: "Unknown")
                    .setArtist(song.artists?.primary?.firstOrNull()?.name() ?: "")
                    .setAlbumTitle(song.album?.name())
                    .setArtworkUri(artwork?.let { Uri.parse(it) })
                    .setExtras(styleList())
                    .build()
            ).build()
    }

    /**
     * Liked songs are stored as lightweight prefs entries, so hydrate each one
     * to a full Song (which carries the stream URLs) concurrently. Capped so a
     * very long liked list can't stall browsing.
     */
    private fun fetchLikedSongsBlocking(): List<SongResponse.Song> {
        val liked = try {
            SharedPreferenceManager.getInstance(this).getLikedSongs()
        } catch (e: Exception) {
            Log.e(TAG, "read liked songs", e)
            return emptyList()
        }.filter { !it.id.isNullOrEmpty() }.take(100)
        if (liked.isEmpty()) return emptyList()
        val latch = CountDownLatch(liked.size)
        val results = arrayOfNulls<SongResponse.Song>(liked.size)
        liked.forEachIndexed { idx, item ->
            networkExecutor.execute {
                try {
                    results[idx] = fetchSongBlocking(item.id!!)
                } finally {
                    latch.countDown()
                }
            }
        }
        latch.await(30, TimeUnit.SECONDS)
        return results.filterNotNull()
    }

    // Grid / list style hint bundles
    private fun styleGrid(): Bundle = Bundle().apply {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
    }

    private fun styleList(): Bundle = Bundle().apply {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
    }

    // ------------------------------------------------------------------
    // Network fetchers (blocking; run on networkExecutor threads)
    // ------------------------------------------------------------------

    private fun fetchTrendingBlocking(): List<SongResponse.Song> {
        val lang = homeLanguage()
        if (trendingCache.isNotEmpty() && trendingCacheLang.equals(lang, ignoreCase = true)) return trendingCache
        // Prefer the dedicated trending endpoint (it also fails over between
        // the configured API servers). The seed-query search below stays as a
        // fallback for old servers that don't expose /api/trending.
        val apiLanguage = if (lang.equals("All", ignoreCase = true)) "hindi" else lang.lowercase()
        val fromApi = fetchTrendingApiBlocking(apiLanguage)
        if (fromApi.isNotEmpty()) {
            Log.d(TAG, "trending: lang=$apiLanguage endpoint count=${fromApi.size}")
            trendingCache = fromApi
            trendingCacheLang = lang
            return fromApi
        }
        // Seed search fallback. Empty results are never cached so a later
        // browse can retry.
        for (query in AutoSeeds.trendingSeeds(lang)) {
            val songs = searchSongsBlocking(query)
            if (songs.isNotEmpty()) {
                Log.d(TAG, "trending: lang=$lang query=$query count=${songs.size}")
                trendingCache = songs
                trendingCacheLang = lang
                return songs
            }
        }
        return emptyList()
    }

    /** GET /api/trending?type=song&language=... (blocking). */
    private fun fetchTrendingApiBlocking(language: String): List<SongResponse.Song> {
        var songs: List<SongResponse.Song> = emptyList()
        val latch = CountDownLatch(1)
        ApiManager(this).retrieveTrending("song", language, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, headers: HashMap<String?, Any?>?) {
                songs = try {
                    val parsed = Gson().fromJson(response, TrendingSongsResponse::class.java)
                    if (parsed?.success == true) parsed.data?.filterNotNull() ?: emptyList()
                    else AutoBrowseParser.parseSongs(response)
                } catch (e: Exception) {
                    Log.e(TAG, "parse trending", e)
                    AutoBrowseParser.parseSongs(response)
                }
                latch.countDown()
            }
            override fun onErrorResponse(tag: String?, message: String?) { latch.countDown() }
        })
        latch.await(15, TimeUnit.SECONDS)
        return songs
    }

    private fun fetchFeaturedPlaylistsBlocking(): List<Triple<String, String, String?>> {
        // Empty-query searches fail on the backend; use seed queries instead.
        val lang = homeLanguage()
        for (query in AutoSeeds.playlistSeeds(lang)) {
            val result = searchPlaylistsBlocking(query)
            if (result.isNotEmpty()) {
                Log.d(TAG, "playlists: lang=$lang query=$query count=${result.size}")
                return result
            }
        }
        return emptyList()
    }

    /** Phone's persisted home language filter ("All" when unset). */
    private fun homeLanguage(): String =
        try {
            SharedPreferenceManager.getInstance(this).homeLanguageFilter
        } catch (e: Exception) {
            "All"
        }

    private fun searchPlaylistsBlocking(query: String): List<Triple<String, String, String?>> {
        var result: List<Triple<String, String, String?>> = emptyList()
        val latch = CountDownLatch(1)
        ApiManager(this).searchPlaylists(query, 0, 30, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, headers: HashMap<String?, Any?>?) {
                try {
                    val parsed = Gson().fromJson(response, PlaylistsSearch::class.java)
                    result = parsed?.data?.results?.mapNotNull { r ->
                        val id = r?.id ?: return@mapNotNull null
                        Triple(id, r.name(), r.image?.lastOrNull()?.url)
                    } ?: emptyList()
                } catch (e: Exception) {
                    Log.e(TAG, "parse playlists", e)
                }
                latch.countDown()
            }
            override fun onErrorResponse(tag: String?, message: String?) { latch.countDown() }
        })
        latch.await(15, TimeUnit.SECONDS)
        return result
    }

    private fun fetchPlaylistSongsBlocking(playlistId: String): List<SongResponse.Song> {
        playlistCache[playlistId]?.let { if (it.isNotEmpty()) return it }
        var songs: List<SongResponse.Song> = emptyList()
        val latch = CountDownLatch(1)
        ApiManager(this).retrievePlaylistById(playlistId, 0, 100, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, headers: HashMap<String?, Any?>?) {
                songs = try {
                    // Playlist detail returns data.songs as a direct array.
                    val parsed = Gson().fromJson(response, PlaylistSearch::class.java)
                    parsed?.data?.songs?.filterNotNull()?.takeIf { it.isNotEmpty() }
                        ?: AutoBrowseParser.parseSongs(response)
                } catch (e: Exception) {
                    AutoBrowseParser.parseSongs(response)
                }
                latch.countDown()
            }
            override fun onErrorResponse(tag: String?, message: String?) { latch.countDown() }
        })
        latch.await(15, TimeUnit.SECONDS)
        if (songs.isNotEmpty()) playlistCache[playlistId] = songs
        return songs
    }

    private fun searchSongsBlocking(query: String): List<SongResponse.Song> {
        searchCache[query]?.let { return it }
        var songs: List<SongResponse.Song> = emptyList()
        val latch = CountDownLatch(1)
        ApiManager(this).searchSongs(query, 0, 30, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, headers: HashMap<String?, Any?>?) {
                songs = AutoBrowseParser.parseSongs(response)
                latch.countDown()
            }
            override fun onErrorResponse(tag: String?, message: String?) { latch.countDown() }
        })
        latch.await(15, TimeUnit.SECONDS)
        searchCache[query] = songs
        return songs
    }

    private fun fetchSongBlocking(songId: String): SongResponse.Song? {
        var song: SongResponse.Song? = null
        val latch = CountDownLatch(1)
        ApiManager(this).retrieveSongById(songId, null, object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, headers: HashMap<String?, Any?>?) {
                try {
                    val parsed = Gson().fromJson(response, SongResponse::class.java)
                    song = parsed.data?.firstOrNull()
                } catch (e: Exception) {
                    Log.e(TAG, "parse song", e)
                }
                latch.countDown()
            }
            override fun onErrorResponse(tag: String?, message: String?) { latch.countDown() }
        })
        latch.await(15, TimeUnit.SECONDS)
        return song
    }

    // ------------------------------------------------------------------
    // Queue / resolution
    // ------------------------------------------------------------------

    /** Resolves a list of song ids to playable MediaItems (concurrently). */
    private fun resolveSongIdsBlocking(ids: List<String>): List<MediaItem> {
        val latch = CountDownLatch(ids.size.coerceAtLeast(1))
        val results = arrayOfNulls<SongResponse.Song>(ids.size)
        ids.forEachIndexed { idx, songId ->
            networkExecutor.execute {
                try {
                    results[idx] = fetchSongBlocking(songId)
                } finally {
                    latch.countDown()
                }
            }
        }
        latch.await(30, TimeUnit.SECONDS)
        val items = results.filterNotNull().map { song ->
            songItem("$PREFIX_SONG$CTX_TRENDING:default:${song.id}", song, embeddedStreamUrl(song))
        }
        // Resumption must hand the player playable https/file URIs (plus the
        // downloaded-file override), never raw saavn:// ids: ExoPlayer has
        // no such protocol handler and errors the whole queue.
        return resolveItemsBlocking(items.toMutableList())
    }

    /** Builds the full surrounding queue for a tapped item (queue-on-tap). */
    private fun buildFullQueueBlocking(
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
        gen: Int
    ): MediaSession.MediaItemsWithStartPosition {
        val tapped = mediaItems.firstOrNull()
            ?: return MediaSession.MediaItemsWithStartPosition(emptyList(), 0, startPositionMs)

        val songId = AutoMediaIds.songIdOf(tapped.mediaId)
        val contextKey = AutoMediaIds.contextOf(tapped.mediaId)
        Log.d(TAG, "queue: tapped=${tapped.mediaId} songId=$songId ctx=$contextKey")

        val queueSongs: List<SongResponse.Song> = when {
            contextKey.startsWith("$CTX_PLAYLIST_PREFIX") ->
                fetchPlaylistSongsBlocking(contextKey.removePrefix(CTX_PLAYLIST_PREFIX))
            contextKey.startsWith(CTX_TRENDING) -> fetchTrendingBlocking()
            contextKey.startsWith(CTX_SEARCH) ->
                searchCache[contextKey.removePrefix("$CTX_SEARCH:")] ?: emptyList()
            contextKey.startsWith(CTX_LIKED) -> fetchLikedSongsBlocking()
            else -> emptyList()
        }

        // A newer tap arrived while we were fetching: abort so this stale
        // queue can never clobber it (Media3 ignores the failed future).
        if (gen != queueGeneration.get()) throw CancellationException("superseded tap")

        val tappedIndex = queueSongs.indexOfFirst { it.id == songId }
        val finalIndex = if (tappedIndex >= 0) tappedIndex else startIndex
        Log.d(TAG, "queue: size=${queueSongs.size} tappedIndex=$tappedIndex startIndex=$startIndex finalIndex=$finalIndex ids0=${queueSongs.take(3).map { it.id }}")

        val resolvedItems = if (queueSongs.isEmpty()) {
            resolveItemsBlocking(arrayListOf(tapped))
        } else {
            // Resolve all queue items concurrently and cache the URLs
            val latch = CountDownLatch(queueSongs.size)
            val mediaItemsArr = arrayOfNulls<MediaItem>(queueSongs.size)
            queueSongs.forEachIndexed { idx, song ->
                networkExecutor.execute {
                    try {
                        mediaItemsArr[idx] = songItem(
                            "$PREFIX_SONG$contextKey:${song.id}",
                            song,
                            embeddedStreamUrl(song)
                        )
                    } finally {
                        latch.countDown()
                    }
                }
            }
            latch.await(30, TimeUnit.SECONDS)
            val queueItems = mediaItemsArr.filterNotNull().map { it.buildUpon().build() }
            resolveItemsBlocking(queueItems.toMutableList())
        }

        if (gen != queueGeneration.get()) {
            Log.i(TAG, "queue: discarding stale queue gen=$gen current=${queueGeneration.get()}")
            throw CancellationException("superseded tap")
        }
        // Nothing playable (dead network, no embedded URLs): fail so the car
        // shows an error and the current playback is left untouched.
        if (resolvedItems.isEmpty()) throw IllegalStateException("Queue unresolvable")
        val retIndex = AutoMediaIds.remapStartIndex(
            songId, resolvedItems.map { it.mediaId }, finalIndex
        )
        Log.d(TAG, "queue: resolved=${resolvedItems.size} retIndex=$retIndex retId0=${resolvedItems.take(3).map { it.mediaId }}")
        persistQueue(resolvedItems.map { it.mediaId }, retIndex)
        return MediaSession.MediaItemsWithStartPosition(
            resolvedItems,
            retIndex,
            startPositionMs
        )
    }

    /**
     * Stream URL already carried by list payloads: playlist detail, search
     * and song detail all embed full downloadUrl lists, so a cold tap
     * resolves without one network fetch per song. Null when the song
     * carries none → the caller falls back to fetching the song detail.
     */
    private fun embeddedStreamUrl(song: SongResponse.Song): String? =
        MusicPlayerManager.getDownloadUrl(song.downloadUrl).takeIf { it.isNotBlank() }

    /**
     * Resolves each item's URI: downloaded tracks -> local file URI,
     * saavn:// ids -> freshly fetched stream URL, otherwise pass through.
     * Items resolve concurrently (order-preserving); unplayable ones are
     * dropped so the car never receives a half-broken queue.
     */
    private fun resolveItemsBlocking(mediaItems: MutableList<MediaItem>): MutableList<MediaItem> {
        if (mediaItems.isEmpty()) return mediaItems
        // One downloads scan per call, not one per item: the walk + tag
        // parse is far too heavy to repeat for every queue entry.
        val downloadedTracks: List<TrackDownloader.DownloadedTrack?> = try {
            TrackDownloader.getDownloadedTracks(this)
        } catch (e: Exception) {
            emptyList()
        }
        val latch = CountDownLatch(mediaItems.size)
        val out = arrayOfNulls<MediaItem>(mediaItems.size)
        mediaItems.forEachIndexed { idx, item ->
            networkExecutor.execute {
                try {
                    out[idx] = resolveOneBlocking(item, downloadedTracks)
                } finally {
                    latch.countDown()
                }
            }
        }
        latch.await(60, TimeUnit.SECONDS)
        val resolved = out.filterNotNull().toMutableList()
        Log.d(TAG, "resolve: in=${mediaItems.size} out=${resolved.size}")
        return resolved
    }

    /** Resolves a single item; null when it has no playable URI. */
    private fun resolveOneBlocking(
        item: MediaItem,
        downloadedTracks: List<TrackDownloader.DownloadedTrack?>
    ): MediaItem? {
        val uri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
        val mediaId = item.mediaId
        val songId = AutoMediaIds.songIdOf(mediaId).takeIf { it.isNotEmpty() } ?: mediaId

        // Downloaded track?
        val downloaded = downloadedTracks.firstOrNull {
            it?.trackUID == songId || it?.title == songId
        }?.file
        if (downloaded != null) {
            Log.d(TAG, "resolve: downloadedMatch mediaId=$mediaId file=${downloaded.absolutePath} exists=${downloaded.exists()}")
            return item.buildUpon().setUri(Uri.fromFile(downloaded)).setMediaId(mediaId).build()
        }

        if (uri != null && uri.scheme == SCHEME_SAAVN) {
            val id = AutoMediaIds.songIdFromSaavnSchemePart(uri.schemeSpecificPart)
            val url = urlCache[id] ?: fetchStreamUrlBlocking(id)
            if (!url.isNullOrEmpty()) {
                urlCache[id] = url
                return item.buildUpon().setUri(url).setMediaId(mediaId).build()
            }
            Log.d(TAG, "resolve: saavnMiss mediaId=$mediaId ssp=$id songId=$songId")
        } else if (uri != null && (uri.scheme == "http" || uri.scheme == "https" || uri.scheme == "file")) {
            return item
        }

        // Try resolving via media id (search/queue items may carry plain id)
        val url = urlCache[songId] ?: fetchStreamUrlBlocking(songId)
        if (!url.isNullOrEmpty()) {
            urlCache[songId] = url
            return item.buildUpon().setUri(url).setMediaId(mediaId).build()
        }
        Log.w(TAG, "resolve: DROPPED mediaId=$mediaId songId=$songId uri=$uri")
        return null
    }

    private fun fetchStreamUrlBlocking(songId: String): String? {
        urlCache[songId]?.let { return it }
        val song = fetchSongBlocking(songId)
        if (song == null) {
            Log.w(TAG, "streamUrl: $songId songFetchNULL")
            return null
        }
        val url = MusicPlayerManager.getDownloadUrl(song.downloadUrl)
        if (url.isBlank()) Log.w(TAG, "streamUrl: $songId EMPTY qualities=${song.downloadUrl?.map { it?.quality }}")
        return url.takeIf { it.isNotBlank() }
    }

    // ------------------------------------------------------------------
    // Custom layout (Favorite / Shuffle / Repeat)
    // ------------------------------------------------------------------

    private fun updateCustomLayout(session: MediaSession) {
        val player = MusicPlayerManager.player ?: return
        val isFav = SharedPreferenceManager.getInstance(this)
            .isSongLiked(player.currentMediaItem?.mediaId?.substringAfterLast(":"))
        val favIcon = if (isFav) R.drawable.favorite_24px else R.drawable.favorite_outline_24px

        val favBtn = CommandButton.Builder()
            .setDisplayName(if (isFav) "Remove from Liked Songs" else "Add to Liked Songs")
            .setIconResId(favIcon)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY))
            .build()
        val shuffleBtn = CommandButton.Builder()
            .setDisplayName(if (player.shuffleModeEnabled) "Shuffle on" else "Shuffle off")
            .setIconResId(R.drawable.shuffle_24px)
            .setEnabled(true)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()
        val repeatBtn = CommandButton.Builder()
            .setDisplayName("Repeat")
            .setIconResId(
                if (player.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one_24px
                else R.drawable.repeat_24px
            )
            .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        try {
            session.setCustomLayout(ImmutableList.of(favBtn, shuffleBtn, repeatBtn))
        } catch (e: Exception) {
            Log.e(TAG, "setCustomLayout failed", e)
        }
    }

    private fun toggleFavorite(session: MediaSession) {
        val player = MusicPlayerManager.player ?: return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val songId = mediaId.substringAfterLast(":")
        val song = fetchSongBlocking(songId) ?: return
        val prefs = SharedPreferenceManager.getInstance(this)
        val item = SavedLibraries.Library.Songs(
            song.id,
            song.name(),
            song.artists?.primary?.firstOrNull()?.name() ?: "",
            song.image?.lastOrNull()?.url ?: ""
        )
        prefs.toggleLikedSong(item)
        updateCustomLayout(session)
    }

    // ------------------------------------------------------------------
    // Playback resumption persistence
    // ------------------------------------------------------------------

    private fun persistPlaybackState() {
        val player = MusicPlayerManager.player ?: return
        if (player.mediaItemCount == 0) return
        try {
            val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaId }
            val prefs = SharedPreferenceManager.getInstance(this)
            prefs.putJson(KEY_LAST_QUEUE, Gson().toJson(ids))
            prefs.putJson(KEY_LAST_INDEX, player.currentMediaItemIndex.toString())
            prefs.putJson(KEY_LAST_POS, player.currentPosition.toString())
        } catch (e: Exception) {
            Log.e(TAG, "persist failed", e)
        }
    }

    private fun persistQueue(mediaIds: List<String>, index: Int) {
        try {
            val prefs = SharedPreferenceManager.getInstance(this)
            prefs.putJson(KEY_LAST_QUEUE, Gson().toJson(mediaIds))
            prefs.putJson(KEY_LAST_INDEX, index.toString())
        } catch (e: Exception) {
            Log.e(TAG, "persistQueue failed", e)
        }
    }

    // ------------------------------------------------------------------
    // Car-friendly error handling: CDN URL expiry retry
    // ------------------------------------------------------------------

    private fun handlePlayerError(error: PlaybackException) {
        val player = MusicPlayerManager.player ?: return
        Log.e(TAG, "playerError: code=${error.errorCode} msg=${error.message} cause=${error.cause?.message} idx=${player.currentMediaItemIndex} id=${player.currentMediaItem?.mediaId}")
        val retryable = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
        if (!retryable || retryInProgress) return

        val current = player.currentMediaItem ?: return
        val songId = current.mediaId.substringAfterLast(":")
        retryInProgress = true
        networkExecutor.execute {
            try {
                urlCache.remove(songId)
                val freshUrl = fetchStreamUrlBlocking(songId)
                if (freshUrl != null && player.mediaItemCount > 0) {
                    val newItem = current.buildUpon().setUri(freshUrl).build()
                    player.replaceMediaItem(player.currentMediaItemIndex, newItem)
                    player.prepare()
                    player.play()
                }
            } finally {
                retryInProgress = false
            }
        }
    }
}
