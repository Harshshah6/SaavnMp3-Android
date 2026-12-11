package com.harsh.shah.saavnmp3.activities

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.media.audiofx.AudioEffect
import android.media.audiofx.Equalizer
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.palette.graphics.Palette
import com.bumptech.glide.Glide
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.activities.SettingsActivity.SettingsSharedPrefManager
import com.harsh.shah.saavnmp3.model.AlbumItem
import com.harsh.shah.saavnmp3.model.BasicDataRecord
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.services.ActionPlaying
import com.harsh.shah.saavnmp3.services.MusicService
import com.harsh.shah.saavnmp3.ui.components.GlassProminence
import com.harsh.shah.saavnmp3.ui.components.IosGroupedRow
import com.harsh.shah.saavnmp3.ui.components.IosGroupedSection
import com.harsh.shah.saavnmp3.ui.components.IosTrackRow
import com.harsh.shah.saavnmp3.ui.components.LiquidAlertDialog
import com.harsh.shah.saavnmp3.ui.components.LiquidGlassSurface
import com.harsh.shah.saavnmp3.ui.components.LiquidIconButton
import com.harsh.shah.saavnmp3.ui.components.LiquidModalSheet
import com.harsh.shah.saavnmp3.ui.components.LiquidPillButton
import com.harsh.shah.saavnmp3.ui.components.LiquidQueueSheet
import com.harsh.shah.saavnmp3.ui.components.LiquidSlider
import com.harsh.shah.saavnmp3.ui.components.LocalLiquidBackdrop
import com.harsh.shah.saavnmp3.ui.components.NetworkArtwork
import com.harsh.shah.saavnmp3.ui.haptics.LocalIosHaptics
import com.harsh.shah.saavnmp3.ui.player.rememberPlayerUiState
import com.harsh.shah.saavnmp3.ui.screens.LiquidSleepTimerSheet
import com.harsh.shah.saavnmp3.ui.theme.IosTheme
import com.harsh.shah.saavnmp3.ui.theme.MelotuneIosTheme
import com.harsh.shah.saavnmp3.utils.IosBackGestureHelper
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.RecommendationManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import com.harsh.shah.saavnmp3.utils.ThemeManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.TvFocusHelper
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import kotlin.math.abs

class MusicOverviewActivity : AppCompatActivity(), ActionPlaying, ServiceConnection {

    private val TAG = "MusicOverviewActivity"
    private var musicService: MusicService? = null
    private var idFromExtra: String? = null
    private var songUrl = ""
    private var shareUrl = ""
    private var isActivityRecreated = false

    private var songResponseState by mutableStateOf<SongResponse?>(null)
    private var offlineCoverBitmap by mutableStateOf<Bitmap?>(null)
    private var lyricsListState by mutableStateOf<List<Pair<Long, String>>>(emptyList())
    private var isDownloadInProgress by mutableStateOf(false)
    private var downloadStatusText by mutableStateOf("")
    private var isCurrentDownloaded by mutableStateOf(false)
    private var uiRefreshTrigger by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        isActivityRecreated = savedInstanceState != null

        showData()

        setContent {
            // Respect user's Light/Dark/System theme so Now Playing adapts seamlessly
            MelotuneIosTheme {
                NowPlayingScreen()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isActivityRecreated = false
        showData()
    }

    override fun onResume() {
        super.onResume()
        com.harsh.shah.saavnmp3.BaseApplicationClass.currentActivity = this
        val intent = Intent(this, MusicService::class.java)
        bindService(intent, this, BIND_AUTO_CREATE)
        uiRefreshTrigger++
    }

    override fun onPause() {
        super.onPause()
        try {
            unbindService(this)
        } catch (e: Exception) {
            Log.e(TAG, "Error unbinding service", e)
        }
    }

    override fun finish() {
        super.finish()
        IosBackGestureHelper.applyModalCloseTransition(this)
    }

    override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
        val binder = service as MusicService.MyBinder
        musicService = binder.service
        musicService?.setCallback(this)
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        musicService = null
    }

    override fun nextClicked() {
        runOnUiThread { uiRefreshTrigger++ }
    }

    override fun prevClicked() {
        runOnUiThread { uiRefreshTrigger++ }
    }

    override fun playClicked() {
        runOnUiThread { uiRefreshTrigger++ }
    }

    override fun onProgressChanged(progress: Int) {}

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (TvFocusHelper.isTvDevice(this) &&
            TvFocusHelper.handleMediaKeyEvent(event, MusicPlayerManager.player)
        ) {
            uiRefreshTrigger++
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun showData() {
        val extras = intent.extras ?: return
        val id = extras.getString("id", "")
        idFromExtra = id
        val apiManager = ApiManager(this)
        val fromMiniPlayer = extras.getBoolean("from_mini_player", false)

        val isSameSongActive = (MusicPlayerManager.MUSIC_ID == id || MusicPlayerManager.currentlyPlayingTrackId == id) &&
            MusicPlayerManager.player != null &&
            !MusicPlayerManager.trackQueue.isNullOrEmpty()

        val shouldClearQueue = !isActivityRecreated && !isSameSongActive && extras.getString("type", "") == "clear"

        val selectionSeq = if (!isActivityRecreated && !fromMiniPlayer && id.isNotBlank()) {
            when {
                shouldClearQueue -> {
                    intent.removeExtra("type")
                    MusicPlayerManager.beginUserSelection(trackId = id, queue = listOf(id), position = 0)
                }
                MusicPlayerManager.trackQueue.isNullOrEmpty() -> {
                    MusicPlayerManager.beginUserSelection(trackId = id, queue = listOf(id), position = 0)
                }
                else -> {
                    val existingQueue = MusicPlayerManager.trackQueue!!
                    val curPos = MusicPlayerManager.track_position
                    val matchedPos = if (curPos in existingQueue.indices && existingQueue[curPos] == id) {
                        curPos
                    } else {
                        existingQueue.indexOf(id)
                    }
                    if (matchedPos >= 0) {
                        MusicPlayerManager.beginUserSelection(trackId = id, position = matchedPos)
                    } else {
                        MusicPlayerManager.beginUserSelection(trackId = id, queue = listOf(id), position = 0)
                    }
                }
            }
        } else {
            MusicPlayerManager.playbackRequestSeq
        }

        val requestListener = object : RequestNetwork.RequestListener {
            override fun onResponse(tag: String?, response: String?, responseHeaders: HashMap<String?, Any?>?) {
                if (MusicPlayerManager.playbackRequestSeq != selectionSeq || (!fromMiniPlayer && MusicPlayerManager.MUSIC_ID != id)) {
                    return
                }
                val parsed = runCatching { Gson().fromJson(response, SongResponse::class.java) }.getOrNull()
                if (parsed?.success == true) {
                    onSongFetched(parsed)
                    SharedPreferenceManager.getInstance(this@MusicOverviewActivity).setSongResponseById(id, parsed)
                } else {
                    val cached = SharedPreferenceManager.getInstance(this@MusicOverviewActivity).getSongResponseById(id)
                    if (cached != null) onSongFetched(cached) else finish()
                }
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                if (MusicPlayerManager.playbackRequestSeq != selectionSeq || (!fromMiniPlayer && MusicPlayerManager.MUSIC_ID != id)) {
                    return
                }
                val cached = SharedPreferenceManager.getInstance(this@MusicOverviewActivity).getSongResponseById(id)
                if (cached != null) onSongFetched(cached)
                else Toast.makeText(this@MusicOverviewActivity, message ?: "Error loading track", Toast.LENGTH_SHORT).show()
            }
        }

        if ((id.startsWith("http") || id.startsWith("www")) && id.contains("jiosaavn.com")) {
            apiManager.retrieveSongByLink(id, requestListener)
            return
        }

        val localFile = TrackDownloader.findDownloadedFile(id)
        if (localFile != null && localFile.exists()) {
            val downloadedTrack = TrackDownloader.getDownloadedTracks(this)
                .firstOrNull { it?.title.equals(id, ignoreCase = true) || it?.trackUID == id }
            if (downloadedTrack != null) {
                offlineCoverBitmap = downloadedTrack.coverImage
                MusicPlayerManager.MUSIC_TITLE = downloadedTrack.title ?: id
                MusicPlayerManager.MUSIC_DESCRIPTION = "${downloadedTrack.artist} | Offline"
                MusicPlayerManager.MUSIC_ID = id
                MusicPlayerManager.prepareMediaPlayer()
                return
            }
        }

        val cached = SharedPreferenceManager.getInstance(this).getSongResponseById(id)
        if (cached != null) {
            onSongFetched(cached)
        } else {
            apiManager.retrieveSongById(id, null, requestListener)
        }
    }

    @OptIn(UnstableApi::class)
    private fun onSongFetched(songResponse: SongResponse, forced: Boolean = false) {
        val song = songResponse.data?.firstOrNull() ?: return
        songResponseState = songResponse
        MusicPlayerManager.CURRENT_TRACK = songResponse
        offlineCoverBitmap = null

        val imageUrl = song.image?.lastOrNull()?.url.orEmpty()
        shareUrl = song.url.orEmpty()
        val desc = "${convertPlayCount(song.playCount ?: 0)} plays • ${song.year ?: ""} • ${song.copyright ?: ""}".trim(' ', '•')
        songUrl = MusicPlayerManager.getDownloadUrl(song.downloadUrl)

        val fromMiniPlayer = intent.getBooleanExtra("from_mini_player", false)
        val isActivelyPlaying = MusicPlayerManager.isPlayerPlaying()
        val isPlayerActive = MusicPlayerManager.player != null &&
            MusicPlayerManager.player?.playbackState != Player.STATE_IDLE &&
            MusicPlayerManager.player?.playbackState != Player.STATE_ENDED
        val isSamePlayingSong = MusicPlayerManager.currentlyPlayingTrackId == idFromExtra

        val shouldPlay = when {
            forced -> true
            fromMiniPlayer || isActivityRecreated -> false
            isSamePlayingSong && isPlayerActive -> {
                if (!isActivelyPlaying) {
                    MusicPlayerManager.player?.play()
                    MusicPlayerManager.showNotification()
                    MusicPlayerManager.updateWidget()
                }
                false
            }
            else -> true
        }

        if (shouldPlay) {
            val resolvedId = idFromExtra ?: song.id
            MusicPlayerManager.setMusicDetails(imageUrl, song.name(), desc, resolvedId)
            MusicPlayerManager.SONG_URL = songUrl
            MusicPlayerManager.prepareMediaPlayer()

            val primaryArtist = song.artists?.primary?.firstOrNull()
            val artistsStr = song.artists?.all?.joinToString(", ") { it?.name().orEmpty() }.orEmpty()
            SharedPreferenceManager.getInstance(this).addRecentlyPlayed(
                SavedLibraries.Library.Songs(song.id, song.name(), artistsStr, imageUrl),
                artistId = primaryArtist?.id,
                artistName = primaryArtist?.name()
            )
        }

        isCurrentDownloaded = TrackDownloader.isAlreadyDownloaded(song.name())
        fetchLyricsForSong(song)
        uiRefreshTrigger++
    }

    private fun fetchLyricsForSong(song: SongResponse.Song) {
        lyricsListState = emptyList()
        val durationSecs = (song.duration ?: -1.0).toInt()
        val artistName = song.artists?.primary?.firstOrNull()?.name().orEmpty()

        lifecycleScope.launch(Dispatchers.IO) {
            val fetched = runCatching {
                com.samyak.lrclib.LrcLib.getLyrics(
                    title = song.name(),
                    artist = artistName,
                    duration = durationSecs
                ).getOrNull()
            }.getOrNull()

            var parsedList: List<Pair<Long, String>> = emptyList()
            if (!fetched.isNullOrEmpty()) {
                val map = com.samyak.lrclib.LrcLib.Lyrics(fetched).sentences
                parsedList = if (!map.isNullOrEmpty()) {
                    map.toList()
                } else {
                    fetched.lines().filter { it.isNotBlank() }.mapIndexed { i, line -> i * 4000L to line }
                }
            } else {
                val localFile = TrackDownloader.findDownloadedFile(song.name())
                if (localFile != null && localFile.exists()) {
                    runCatching {
                        val tag = AudioFileIO.read(localFile).tag
                        val embedded = tag?.getFirst(FieldKey.LYRICS)
                        if (!embedded.isNullOrBlank()) {
                            val map = com.samyak.lrclib.LrcLib.Lyrics(embedded).sentences
                            parsedList = if (!map.isNullOrEmpty()) {
                                map.toList()
                            } else {
                                embedded.lines().filter { it.isNotBlank() }.mapIndexed { i, l -> i * 4000L to l }
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                lyricsListState = parsedList
            }
        }
    }

    private fun currentSongForLike(stateTitle: String, stateDesc: String, stateImg: String): SavedLibraries.Library.Songs? {
        val id = MusicPlayerManager.MUSIC_ID ?: idFromExtra
        if (id.isNullOrBlank()) return null
        val track = MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull { it?.id == id }
            ?: songResponseState?.data?.firstOrNull { it?.id == id }
            ?: songResponseState?.data?.firstOrNull()
        val title = track?.name() ?: stateTitle.ifBlank { return null }
        val artist = track?.artists?.all?.mapNotNull { it?.name() }?.distinct()?.joinToString(", ").orEmpty()
            .ifBlank { stateDesc }
        val img = track?.image?.lastOrNull()?.url ?: stateImg
        return SavedLibraries.Library.Songs(id, title, artist, img)
    }

    private fun startDownload(song: SongResponse.Song) {
        if (TrackDownloader.isAlreadyDownloaded(song.name())) return
        isDownloadInProgress = true
        downloadStatusText = "Downloading \"${song.name()}\"..."
        TrackDownloader.downloadAndEmbedMetadata(
            this,
            song,
            listener = object : TrackDownloader.TrackDownloadListener {
                override fun onStarted() {
                    isDownloadInProgress = true
                }

                override fun onFinished() {
                    isDownloadInProgress = false
                    isCurrentDownloaded = TrackDownloader.isAlreadyDownloaded(song.name())
                    if (isCurrentDownloaded) {
                        Toast.makeText(this@MusicOverviewActivity, "Successfully Downloaded.", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onError(errorMessage: String?) {
                    isDownloadInProgress = false
                    if (errorMessage != "Cancelled") {
                        Toast.makeText(this@MusicOverviewActivity, "Download error: $errorMessage", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    @Composable
    private fun NowPlayingScreen() {
        val context = LocalContext.current
        val haptics = LocalIosHaptics.current
        val scope = rememberCoroutineScope()
        val playerState = rememberPlayerUiState(pollIntervalMs = 200L)
        val settingsPrefs = remember { SettingsSharedPrefManager(context) }

        // Refresh lyrics & download state whenever track changes in queue
        LaunchedEffect(playerState.musicId, uiRefreshTrigger) {
            val activeSong = MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
                ?: songResponseState?.data?.firstOrNull()
            if (activeSong != null) {
                isCurrentDownloaded = TrackDownloader.isAlreadyDownloaded(activeSong.name())
                if (activeSong.id == playerState.musicId && songResponseState?.data?.firstOrNull()?.id != activeSong.id) {
                    songResponseState = MusicPlayerManager.CURRENT_TRACK
                    fetchLyricsForSong(activeSong)
                }
            }
        }

        val isDark = IosTheme.colors.isDark
        val activeSong = songResponseState?.data?.firstOrNull()
            ?: MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
        val displayTitle = playerState.title.ifBlank { activeSong?.name().orEmpty() }
        val displayDesc = playerState.description.ifBlank {
            activeSong?.artists?.primary?.joinToString(", ") { it?.name().orEmpty() }.orEmpty()
        }
        val displayArtwork = playerState.imageUrl.ifBlank { activeSong?.image?.lastOrNull()?.url.orEmpty() }

        // Extract rich 3-stop palette directly from album artwork for full-screen smooth gradient
        var topArtColor by remember { mutableStateOf(playerState.paletteColor) }
        var midArtColor by remember { mutableStateOf(playerState.paletteColor) }
        var bottomArtColor by remember { mutableStateOf(playerState.paletteColor) }

        LaunchedEffect(displayArtwork, offlineCoverBitmap, playerState.paletteColor) {
            val fallbackColor = playerState.paletteColor
            val bmp: Bitmap? = offlineCoverBitmap ?: if (displayArtwork.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        Glide.with(context.applicationContext)
                            .asBitmap()
                            .load(displayArtwork)
                            .submit(128, 128)
                            .get()
                    }.getOrNull()
                }
            } else null

            if (bmp != null) {
                val (cTop, cMid, cBottom) = withContext(Dispatchers.Default) {
                    val palette = Palette.from(bmp).generate()
                    val t = palette.vibrantSwatch?.rgb
                        ?: palette.lightVibrantSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: fallbackColor.hashCode()
                    val tColor = if (t == fallbackColor.hashCode()) fallbackColor else Color(t)
                    val mColor = palette.mutedSwatch?.rgb?.let { Color(it) }
                        ?: palette.dominantSwatch?.rgb?.let { Color(it) }
                        ?: tColor
                    val bColor = palette.darkVibrantSwatch?.rgb?.let { Color(it) }
                        ?: palette.darkMutedSwatch?.rgb?.let { Color(it) }
                        ?: mColor
                    Triple(tColor, mColor, bColor)
                }
                topArtColor = cTop
                midArtColor = cMid
                bottomArtColor = cBottom
            } else {
                topArtColor = fallbackColor
                midArtColor = fallbackColor
                bottomArtColor = fallbackColor
            }
        }

        val animTop by animateColorAsState(topArtColor, tween(750), label = "ambient_top")
        val animMid by animateColorAsState(midArtColor, tween(750), label = "ambient_mid")
        val animBottom by animateColorAsState(bottomArtColor, tween(750), label = "ambient_bottom")

        val baseCanvas = if (isDark) Color(0xFF0A0B0F) else Color(0xFFF2F3F7)
        val stopTop = if (isDark) lerp(animTop, Color(0xFF0E1015), 0.28f) else lerp(animTop, Color(0xFFFAFBFD), 0.34f)
        val stopMid = if (isDark) lerp(animMid, Color(0xFF0A0B10), 0.42f) else lerp(animMid, Color(0xFFF3F4F9), 0.42f)
        val stopBottom = if (isDark) lerp(animBottom, Color(0xFF08090D), 0.52f) else lerp(animBottom, Color(0xFFEAECEF), 0.36f)

        val backdrop = rememberLayerBackdrop {
            drawRect(stopMid)
            drawContent()
        }

        var showLyrics by remember { mutableStateOf(false) }
        var showQueueSheet by remember { mutableStateOf(false) }
        var showMoreSheet by remember { mutableStateOf(false) }
        var showQualitySheet by remember { mutableStateOf(false) }
        var showSpeedSheet by remember { mutableStateOf(false) }
        var showSleepTimerSheet by remember { mutableStateOf(false) }
        var showRecommendationsSheet by remember { mutableStateOf(false) }
        var showAddToLibrarySheet by remember { mutableStateOf(false) }
        var showEqualizerSheet by remember { mutableStateOf(false) }
        var showDeleteDownloadDialog by remember { mutableStateOf(false) }

        var isScrubbing by remember { mutableStateOf(false) }
        var scrubFraction by remember { mutableFloatStateOf(0f) }

        var previousBitmap by remember {
            mutableStateOf(IosBackGestureHelper.getPreviousSnapshot(this@MusicOverviewActivity))
        }
        LaunchedEffect(Unit) {
            if (previousBitmap == null) {
                delay(90L)
                previousBitmap = IosBackGestureHelper.getPreviousSnapshot(this@MusicOverviewActivity)
            }
        }

        val dismissOffsetY = remember { Animatable(0f) }
        var triggeredDismissTick by remember { mutableStateOf(false) }
        val dismissScale = (1f - (dismissOffsetY.value / 3200f)).coerceIn(0.92f, 1f)

        val artworkScale by animateFloatAsState(
            targetValue = if (playerState.isPlaying) 1.0f else 0.88f,
            animationSpec = spring(
                dampingRatio = 0.70f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "artwork_spring"
        )

        val fgPrimary = if (isDark) Color.White else Color(0xFF101116)
        val fgSecondary = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF101116).copy(alpha = 0.65f)
        val sliderTrackColor = if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF101116).copy(alpha = 0.16f)
        val heroBg = if (isDark) Color.White else Color(0xFF101116)
        val heroIconTint = if (isDark) Color(0xFF0A0A0E) else Color.White
        val headerGlassTint = if (isDark) Color(0xFF0D1014).copy(alpha = 0.48f) else Color.White.copy(alpha = 0.74f)
        val headerRingColor = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.90f)
        val headerIconTint = if (isDark) Color.White else Color(0xFF101116)

        CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().background(baseCanvas)) {
                val containerHeightPx = constraints.maxHeight.coerceAtLeast(1).toFloat()
                val dismissProgress = (dismissOffsetY.value / containerHeightPx).coerceIn(0f, 1f)

                if (dismissOffsetY.value > 0.5f && previousBitmap != null) {
                    val underlayScale = lerp(0.94f, 1.0f, dismissProgress)
                    Image(
                        bitmap = previousBitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = underlayScale
                                scaleY = underlayScale
                            }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.38f * (1f - dismissProgress)))
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = dismissOffsetY.value
                            scaleX = dismissScale
                            scaleY = dismissScale
                            val radiusDp = 28f * (dismissOffsetY.value / 140f).coerceIn(0f, 1f)
                            shape = RoundedCornerShape(topStart = radiusDp.dp, topEnd = radiusDp.dp)
                            clip = dismissOffsetY.value > 0.5f
                        }
                        .background(baseCanvas)
                        .pointerInput(settingsPrefs.gesturesEnabled, showLyrics, containerHeightPx) {
                            if (!settingsPrefs.gesturesEnabled || showLyrics) return@pointerInput
                            detectVerticalDragGestures(
                                onDragStart = { triggeredDismissTick = false },
                                onDragEnd = {
                                    scope.launch {
                                        if (dismissOffsetY.value > 200f) {
                                            haptics.confirm()
                                            dismissOffsetY.animateTo(
                                                targetValue = containerHeightPx,
                                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
                                            )
                                            IosBackGestureHelper.finishModalWithoutAnimation(this@MusicOverviewActivity)
                                        } else {
                                            dismissOffsetY.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch { dismissOffsetY.animateTo(0f) }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (dismissOffsetY.value > 0f || dragAmount > 0f) {
                                        change.consume()
                                        scope.launch {
                                            val next = (dismissOffsetY.value + dragAmount).coerceAtLeast(0f)
                                            if (!triggeredDismissTick && next > 200f) {
                                                triggeredDismissTick = true
                                                haptics.tick()
                                            }
                                            dismissOffsetY.snapTo(next)
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    // Layer 1: Full-screen smooth multi-stop ambient gradient matched to track artwork
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(backdrop)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to stopTop,
                                    0.50f to stopMid,
                                    1.0f to stopBottom
                                )
                            )
                    )

                // Layer 2: Foreground Now Playing UI
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    val isWideLandscape = maxWidth > maxHeight && maxWidth > 540.dp

                    @Composable
                    fun ArtworkOrLyricsPane(modifier: Modifier = Modifier) {
                        AnimatedContent(
                            targetState = showLyrics && lyricsListState.isNotEmpty(),
                            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
                            label = "artwork_lyrics",
                            modifier = modifier
                        ) { lyricsActive ->
                            if (lyricsActive) {
                                SyncedLyricsPane(
                                    lyrics = lyricsListState,
                                    positionMs = playerState.positionMs,
                                    textColor = fgPrimary,
                                    onSeek = { ms ->
                                        MusicPlayerManager.player?.seekTo(ms)
                                    }
                                )
                            } else {
                                var horizDrag by remember { mutableFloatStateOf(0f) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(settingsPrefs.gesturesEnabled) {
                                            if (!settingsPrefs.gesturesEnabled) return@pointerInput
                                            detectHorizontalDragGestures(
                                                onDragStart = { horizDrag = 0f },
                                                onDragEnd = {
                                                    if (abs(horizDrag) > 120f) {
                                                        haptics.confirm()
                                                        if (horizDrag < 0) MusicPlayerManager.nextTrack()
                                                        else MusicPlayerManager.prevTrack()
                                                    }
                                                },
                                                onHorizontalDrag = { _, dragAmount -> horizDrag += dragAmount }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .widthIn(max = 350.dp)
                                            .aspectRatio(1f)
                                    ) {
                                        NetworkArtwork(
                                            url = displayArtwork,
                                            bitmapOverride = offlineCoverBitmap,
                                            shape = RoundedRectangle(24.dp),
                                            contentDescription = displayTitle,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = artworkScale
                                                    scaleY = artworkScale
                                                }
                                                .shadow(
                                                    elevation = if (playerState.isPlaying) 28.dp else 10.dp,
                                                    shape = RoundedRectangle(24.dp),
                                                    ambientColor = Color.Black,
                                                    spotColor = Color.Black
                                                )
                                                .clickable {
                                                    if (settingsPrefs.tapAlbumLyricsToggle && lyricsListState.isNotEmpty()) {
                                                        showLyrics = true
                                                    }
                                                }
                                        )
                                        if (lyricsListState.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(12.dp)
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.54f))
                                                    .border(0.6.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                                    .clickable { showLyrics = true },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lyrics,
                                                    contentDescription = "Lyrics",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(17.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    @Composable
                    fun ControlsPane(modifier: Modifier = Modifier) {
                        Column(
                            modifier = modifier,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Centered Title + Artist
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = displayTitle.ifBlank { "Melotune" },
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = fgPrimary,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .basicMarquee()
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = displayDesc,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp),
                                    color = fgSecondary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Spacer(Modifier.height(22.dp))

                            // Liquid Glass Scrubber + Elapsed / Remaining Timestamps
                            val displayFraction = if (isScrubbing) scrubFraction else playerState.progressFraction
                            val shownPosMs = if (isScrubbing) (playerState.durationMs * scrubFraction).toLong() else playerState.positionMs
                            val remainingMs = (playerState.durationMs - shownPosMs).coerceAtLeast(0L)

                            LiquidSlider(
                                value = displayFraction,
                                bufferedFraction = playerState.bufferedFraction,
                                accentColor = fgPrimary,
                                trackColor = sliderTrackColor,
                                backdrop = backdrop,
                                onValueChange = { frac ->
                                    isScrubbing = true
                                    scrubFraction = frac
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    val p = MusicPlayerManager.player
                                    if (p != null && p.duration > 0) {
                                        p.seekTo((p.duration * scrubFraction).toLong())
                                    }
                                }
                            )

                            Spacer(Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = convertDuration(shownPosMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fgSecondary
                                )
                                Text(
                                    text = "-${convertDuration(remainingMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fgSecondary
                                )
                            }

                            Spacer(Modifier.height(20.dp))

                            // Transport Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        val p = MusicPlayerManager.player ?: return@IconButton
                                        val next = !p.shuffleModeEnabled
                                        p.shuffleModeEnabled = next
                                        uiRefreshTrigger++
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = if (playerState.shuffleEnabled) IosTheme.colors.accent else fgSecondary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val p = MusicPlayerManager.player
                                        if (p != null && p.currentPosition > 3000) p.seekTo(0)
                                        else MusicPlayerManager.prevTrack()
                                    },
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous",
                                        tint = fgPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                // High-Contrast Circular Play/Pause Button
                                val playInteraction = remember { MutableInteractionSource() }
                                val isPlayPressed by playInteraction.collectIsPressedAsState()
                                val playScale by animateFloatAsState(
                                    targetValue = if (isPlayPressed) 0.92f else 1f,
                                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                    label = "hero_play_scale"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(74.dp)
                                        .graphicsLayer {
                                            scaleX = playScale
                                            scaleY = playScale
                                        }
                                        .shadow(16.dp, CircleShape)
                                        .clip(CircleShape)
                                        .background(heroBg)
                                        .clickable(
                                            interactionSource = playInteraction,
                                            indication = null
                                        ) {
                                            MusicPlayerManager.togglePlayPause()
                                            uiRefreshTrigger++
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                        tint = heroIconTint,
                                        modifier = Modifier.size(38.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { MusicPlayerManager.nextTrack() },
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Next",
                                        tint = fgPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                val repeatActive = playerState.repeatMode != Player.REPEAT_MODE_OFF
                                IconButton(
                                    onClick = {
                                        val p = MusicPlayerManager.player ?: return@IconButton
                                        p.repeatMode = when (p.repeatMode) {
                                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                                            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                                            else -> Player.REPEAT_MODE_OFF
                                        }
                                        uiRefreshTrigger++
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (playerState.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                        contentDescription = "Repeat",
                                        tint = if (repeatActive) IosTheme.colors.accent else fgSecondary,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(22.dp))

                            // Bottom Utility Bar (Like & Lyrics left; Queue right — spacious layout without Share)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val likeScale by animateFloatAsState(
                                        targetValue = if (playerState.isLiked) 1.15f else 1.0f,
                                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                        label = "like_bounce"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val songItem = currentSongForLike(displayTitle, displayDesc, displayArtwork) ?: return@clickable
                                                SharedPreferenceManager.getInstance(context).toggleLikedSong(songItem)
                                                uiRefreshTrigger++
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (playerState.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = "Like",
                                            tint = if (playerState.isLiked) Color(0xFFFF375F) else fgPrimary,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .graphicsLayer {
                                                    scaleX = likeScale
                                                    scaleY = likeScale
                                                }
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedRectangle(12.dp))
                                            .background(if (showLyrics) IosTheme.colors.accent else Color.Transparent)
                                            .clickable {
                                                if (lyricsListState.isEmpty()) {
                                                    Toast.makeText(context, "No lyrics available for this track", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    showLyrics = !showLyrics
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lyrics,
                                            contentDescription = "Lyrics",
                                            tint = when {
                                                showLyrics -> IosTheme.colors.onAccent
                                                lyricsListState.isEmpty() -> fgSecondary.copy(alpha = 0.45f)
                                                else -> fgPrimary
                                            },
                                            modifier = Modifier.size(23.dp)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .clickable { showQueueSheet = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = "Queue",
                                        tint = fgPrimary,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isWideLandscape) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiquidIconButton(
                                    icon = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Minimize",
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                    backdrop = backdrop,
                                    tint = headerGlassTint,
                                    borderColor = headerRingColor,
                                    iconTint = headerIconTint,
                                    onClick = { finish() }
                                )
                                LiquidIconButton(
                                    icon = Icons.Rounded.MoreHoriz,
                                    contentDescription = "More Options",
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                    backdrop = backdrop,
                                    tint = headerGlassTint,
                                    borderColor = headerRingColor,
                                    iconTint = headerIconTint,
                                    onClick = { showMoreSheet = true }
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ArtworkOrLyricsPane(modifier = Modifier.weight(1f).fillMaxHeight())
                                ControlsPane(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Top Bar: Circular Down Arrow (left) & Circular More (right)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LiquidIconButton(
                                    icon = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Minimize",
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                    backdrop = backdrop,
                                    tint = headerGlassTint,
                                    borderColor = headerRingColor,
                                    iconTint = headerIconTint,
                                    onClick = { finish() }
                                )
                                LiquidIconButton(
                                    icon = Icons.Rounded.MoreHoriz,
                                    contentDescription = "More Options",
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                    backdrop = backdrop,
                                    tint = headerGlassTint,
                                    borderColor = headerRingColor,
                                    iconTint = headerIconTint,
                                    onClick = { showMoreSheet = true }
                                )
                            }

                            Spacer(Modifier.height(12.dp))
                            ArtworkOrLyricsPane(modifier = Modifier.weight(1f).fillMaxWidth())
                            Spacer(Modifier.height(22.dp))
                            ControlsPane(modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }

                // Active Download Progress Pill
                if (isDownloadInProgress) {
                    LiquidGlassSurface(
                        backdrop = backdrop,
                        shape = Capsule(),
                        prominence = GlassProminence.Prominent,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = downloadStatusText,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                }
            }

            // Sheets & Dialogs
            if (showQueueSheet) {
                LiquidQueueSheet(onDismiss = { showQueueSheet = false }, backdrop = backdrop)
            }
            if (showSleepTimerSheet) {
                LiquidSleepTimerSheet(onDismiss = { showSleepTimerSheet = false })
            }
            if (showQualitySheet) {
                QualitySelectorSheet(
                    currentQuality = playerState.trackQuality,
                    onSelect = { quality ->
                        MusicPlayerManager.setTrackQuality(quality)
                        songResponseState?.let {
                            onSongFetched(it, forced = true)
                        }
                        Toast.makeText(context, "Quality: $quality", Toast.LENGTH_SHORT).show()
                        showQualitySheet = false
                    },
                    onDismiss = { showQualitySheet = false }
                )
            }
            if (showSpeedSheet) {
                PlaybackSpeedSheet(
                    currentSpeed = playerState.playbackSpeed,
                    onSelect = { speed ->
                        MusicPlayerManager.setPlaybackSpeed(speed)
                        Toast.makeText(context, "Speed: ${speed}x", Toast.LENGTH_SHORT).show()
                        showSpeedSheet = false
                    },
                    onDismiss = { showSpeedSheet = false }
                )
            }
            if (showMoreSheet) {
                val activeSong = songResponseState?.data?.firstOrNull()
                    ?: MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
                NowPlayingMoreSheet(
                    song = activeSong,
                    title = playerState.title.ifBlank { activeSong?.name().orEmpty() },
                    subtitle = playerState.description,
                    imageUrl = playerState.imageUrl,
                    isDownloaded = isCurrentDownloaded,
                    onDismiss = { showMoreSheet = false },
                    onGoToAlbum = {
                        val album = activeSong?.album ?: return@NowPlayingMoreSheet
                        showMoreSheet = false
                        startActivity(
                            Intent(context, ListActivity::class.java)
                                .putExtra("type", "album")
                                .putExtra("id", album.id)
                                .putExtra("data", Gson().toJson(AlbumItem(album.name(), "", "", album.id)))
                        )
                    },
                    onAddToLibrary = {
                        showMoreSheet = false
                        showAddToLibrarySheet = true
                    },
                    onDownloadClick = {
                        showMoreSheet = false
                        if (activeSong != null) {
                            if (TrackDownloader.isAlreadyDownloaded(activeSong.name())) {
                                showDeleteDownloadDialog = true
                            } else {
                                startDownload(activeSong)
                            }
                        }
                    },
                    onRecommendations = {
                        showMoreSheet = false
                        showRecommendationsSheet = true
                    },
                    onSleepTimer = {
                        showMoreSheet = false
                        showSleepTimerSheet = true
                    },
                    onPlaybackSpeed = {
                        showMoreSheet = false
                        showSpeedSheet = true
                    },
                    onEqualizer = {
                        showMoreSheet = false
                        showEqualizerSheet = true
                    },
                    onArtistClick = { artist ->
                        showMoreSheet = false
                        val img = artist.image?.lastOrNull()?.url.orEmpty()
                        startActivity(
                            Intent(context, ArtistProfileActivity::class.java).putExtra(
                                "data",
                                Gson().toJson(BasicDataRecord(artist.id, artist.name(), "", img))
                            )
                        )
                    }
                )
            }
            if (showRecommendationsSheet) {
                val activeSong = songResponseState?.data?.firstOrNull()
                    ?: MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
                if (activeSong != null) {
                    RecommendationsModalSheet(
                        currentSong = activeSong,
                        onDismiss = { showRecommendationsSheet = false }
                    )
                }
            }
            if (showAddToLibrarySheet) {
                val activeSong = songResponseState?.data?.firstOrNull()
                    ?: MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
                if (activeSong != null) {
                    AddToLibrarySheet(
                        song = activeSong,
                        fallbackDesc = playerState.description,
                        fallbackImg = playerState.imageUrl,
                        onDismiss = { showAddToLibrarySheet = false }
                    )
                }
            }
            if (showEqualizerSheet) {
                EqualizerModalSheet(
                    onDismiss = { showEqualizerSheet = false },
                    onOpenSystemEq = {
                        showEqualizerSheet = false
                        launchSystemEqualizer(MusicPlayerManager.player?.audioSessionId ?: 0)
                    }
                )
            }
            if (showDeleteDownloadDialog) {
                val activeSong = songResponseState?.data?.firstOrNull()
                    ?: MusicPlayerManager.CURRENT_TRACK?.data?.firstOrNull()
                if (activeSong != null) {
                    LiquidAlertDialog(
                        title = "Downloaded Song",
                        message = "\"${activeSong.name()}\" is saved offline on this device.",
                        confirmText = "Delete",
                        dismissText = "Close",
                        isDestructive = true,
                        onDismiss = { showDeleteDownloadDialog = false },
                        onConfirm = {
                            showDeleteDownloadDialog = false
                            if (TrackDownloader.deleteDownloadedSong(context, activeSong.name())) {
                                isCurrentDownloaded = false
                                Toast.makeText(context, "Song deleted from device", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    private fun launchSystemEqualizer(sessionId: Int) {
        try {
            val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                putExtra("android.media.extra.AUDIO_SESSION_ID", sessionId)
                putExtra("android.media.extra.PACKAGE_NAME", packageName)
                putExtra("android.media.extra.CONTENT_TYPE", 0)
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "No system equalizer app found", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Equalizer unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        fun convertPlayCount(playCount: Int): String {
            if (playCount < 1000) return playCount.toString()
            if (playCount < 1000000) return "${playCount / 1000}K"
            return "${playCount / 1000000}M"
        }

        fun convertDuration(duration: Long): String {
            val safe = duration.coerceAtLeast(0L)
            val hours = (safe / (1000 * 60 * 60)).toInt()
            val minutes = (safe % (1000 * 60 * 60)).toInt() / (1000 * 60)
            val seconds = ((safe % (1000 * 60 * 60)) % (1000 * 60) / 1000).toInt()
            val minStr = if (hours > 0 && minutes < 10) "0$minutes" else "$minutes"
            val secStr = if (seconds < 10) "0$seconds" else "$seconds"
            return if (hours > 0) "$hours:$minStr:$secStr" else "$minStr:$secStr"
        }
    }
}

@Composable
private fun SyncedLyricsPane(
    lyrics: List<Pair<Long, String>>,
    positionMs: Long,
    textColor: Color = Color.White,
    onSeek: (Long) -> Unit
) {
    val listState = rememberLazyListState()
    val activeIdx = remember(lyrics, positionMs) {
        var idx = -1
        for (i in lyrics.indices) {
            if (lyrics[i].first <= positionMs) idx = i else break
        }
        idx
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val centerOffsetPx = -(constraints.maxHeight / 3)
        LaunchedEffect(activeIdx) {
            if (activeIdx >= 0) {
                listState.animateScrollToItem(index = activeIdx, scrollOffset = centerOffsetPx)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(vertical = 72.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            itemsIndexed(lyrics, key = { idx, item -> "${item.first}_$idx" }) { idx, item ->
                val isActive = idx == activeIdx
                val scale by animateFloatAsState(
                    targetValue = if (isActive) 1.06f else 0.96f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "lyric_scale"
                )
                Text(
                    text = item.second,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = if (isActive) 22.sp else 18.sp,
                        lineHeight = if (isActive) 30.sp else 25.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = if (isActive) textColor else textColor.copy(alpha = 0.40f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedRectangle(12.dp))
                        .clickable { onSeek(item.first) }
                        .padding(vertical = 4.dp, horizontal = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun QualitySelectorSheet(
    currentQuality: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf("320kbps", "160kbps", "96kbps", "48kbps", "12kbps")
    LiquidModalSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("Audio Quality", style = MaterialTheme.typography.headlineMedium, color = IosTheme.colors.label)
            Spacer(Modifier.height(12.dp))
            IosGroupedSection {
                options.forEachIndexed { idx, q ->
                    IosGroupedRow(
                        title = q,
                        subtitle = if (q == "320kbps") "Highest fidelity" else null,
                        showDivider = idx < options.lastIndex,
                        trailing = {
                            if (q == currentQuality) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = IosTheme.colors.accent)
                            }
                        },
                        onClick = { onSelect(q) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun PlaybackSpeedSheet(
    currentSpeed: Float,
    onSelect: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = listOf(0.5f to "0.5x", 0.75f to "0.75x", 1.0f to "1.0x (Normal)", 1.25f to "1.25x", 1.5f to "1.5x", 2.0f to "2.0x")
    LiquidModalSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("Playback Speed", style = MaterialTheme.typography.headlineMedium, color = IosTheme.colors.label)
            Spacer(Modifier.height(12.dp))
            IosGroupedSection {
                speeds.forEachIndexed { idx, (value, label) ->
                    val selected = abs(value - currentSpeed) < 0.05f
                    IosGroupedRow(
                        title = label,
                        showDivider = idx < speeds.lastIndex,
                        trailing = {
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = IosTheme.colors.accent)
                            }
                        },
                        onClick = { onSelect(value) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun NowPlayingMoreSheet(
    song: SongResponse.Song?,
    title: String,
    subtitle: String,
    imageUrl: String,
    isDownloaded: Boolean,
    onDismiss: () -> Unit,
    onGoToAlbum: () -> Unit,
    onAddToLibrary: () -> Unit,
    onDownloadClick: () -> Unit,
    onRecommendations: () -> Unit,
    onSleepTimer: () -> Unit,
    onPlaybackSpeed: () -> Unit,
    onEqualizer: () -> Unit,
    onArtistClick: (SongResponse.Artist) -> Unit
) {
    val colors = IosTheme.colors
    LiquidModalSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NetworkArtwork(url = imageUrl, shape = RoundedRectangle(12.dp), modifier = Modifier.size(50.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = colors.label)
                    Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
                }
            }

            Spacer(Modifier.height(10.dp))
            IosGroupedSection {
                if (song?.album != null) {
                    IosGroupedRow(
                        title = "Go to Album",
                        subtitle = song.album.name(),
                        icon = Icons.Rounded.Album,
                        iconBackground = Color(0xFF5E5CE6),
                        showChevron = true,
                        onClick = onGoToAlbum
                    )
                }
                IosGroupedRow(
                    title = "Add to Playlist",
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    iconBackground = colors.accent,
                    showChevron = true,
                    onClick = onAddToLibrary
                )
                IosGroupedRow(
                    title = if (isDownloaded) "Downloaded Offline" else "Download Track",
                    icon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                    iconBackground = Color(0xFF30D158),
                    onClick = onDownloadClick
                )
                IosGroupedRow(
                    title = "Similar Songs",
                    icon = Icons.Rounded.AutoAwesome,
                    iconBackground = Color(0xFFAF52DE),
                    showChevron = true,
                    onClick = onRecommendations
                )
                IosGroupedRow(
                    title = "Sleep Timer",
                    icon = Icons.Rounded.Bedtime,
                    iconBackground = Color(0xFF0A84FF),
                    showChevron = true,
                    onClick = onSleepTimer
                )
                IosGroupedRow(
                    title = "Playback Speed",
                    icon = Icons.Rounded.Speed,
                    iconBackground = Color(0xFFFF9500),
                    showChevron = true,
                    onClick = onPlaybackSpeed
                )
                IosGroupedRow(
                    title = "Equalizer",
                    icon = Icons.Rounded.Equalizer,
                    iconBackground = Color(0xFF32ADE6),
                    showChevron = true,
                    showDivider = false,
                    onClick = onEqualizer
                )
            }

            val artists = song?.artists?.primary?.filterNotNull().orEmpty()
            if (artists.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                IosGroupedSection(header = "Artists") {
                    artists.forEachIndexed { idx, artist ->
                        IosGroupedRow(
                            title = artist.name(),
                            icon = Icons.Rounded.Person,
                            iconBackground = colors.tertiaryBackground,
                            showChevron = true,
                            showDivider = idx < artists.lastIndex,
                            onClick = { onArtistClick(artist) }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RecommendationsModalSheet(
    currentSong: SongResponse.Song,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val haptics = LocalIosHaptics.current
    var isLoading by remember { mutableStateOf(true) }
    val recs = remember { mutableStateListOf<SongResponse.Song>() }

    LaunchedEffect(currentSong.id) {
        isLoading = true
        RecommendationManager.getRecommendationsForSong(context, currentSong, limit = 15) { list ->
            recs.clear()
            recs.addAll(list)
            isLoading = false
        }
    }

    LiquidModalSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recommended", style = MaterialTheme.typography.headlineMedium, color = colors.label)
                    Text("Similar to ${currentSong.name()}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = colors.secondaryLabel)
                }
                if (recs.isNotEmpty()) {
                    LiquidPillButton(
                        onClick = {
                            val ids = recs.mapNotNull { it.id }
                            if (ids.isNotEmpty()) {
                                haptics.confirm()
                                MusicPlayerManager.beginUserSelection(trackId = ids[0], queue = ids, position = 0)
                                MusicPlayerManager.playTrack()
                            }
                            onDismiss()
                        },
                        tint = colors.accent,
                        height = 34.dp,
                        horizontalPadding = 14.dp
                    ) {
                        Text("Play All", style = MaterialTheme.typography.labelMedium, color = colors.onAccent)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else if (recs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("No recommendations found", style = MaterialTheme.typography.bodyMedium, color = colors.secondaryLabel)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    itemsIndexed(recs, key = { idx, s -> "${s.id}_$idx" }) { idx, song ->
                        IosTrackRow(
                            title = song.name(),
                            subtitle = song.artists?.primary?.joinToString(", ") { it?.name().orEmpty() }.orEmpty(),
                            imageUrl = song.image?.lastOrNull()?.url ?: currentSong.image?.lastOrNull()?.url,
                            trackIdForQueue = song.id,
                            onClick = {
                                val ids = recs.mapNotNull { it.id }
                                MusicPlayerManager.beginUserSelection(trackId = song.id, queue = ids, position = idx)
                                MusicPlayerManager.playTrack()
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddToLibrarySheet(
    song: SongResponse.Song,
    fallbackDesc: String,
    fallbackImg: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferenceManager.getInstance(context) }
    val saved = prefs.savedLibrariesData ?: SavedLibraries(ArrayList())
    val userLists = saved.lists?.filterNotNull()?.filter { it.isCreatedByUser }.orEmpty()

    LiquidModalSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text("Add to Playlist", style = MaterialTheme.typography.headlineMedium, color = IosTheme.colors.label)
            Spacer(Modifier.height(10.dp))
            if (userLists.isEmpty()) {
                Text(
                    text = "Create a custom playlist in Library first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = IosTheme.colors.secondaryLabel,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                IosGroupedSection {
                    userLists.forEachIndexed { idx, lib ->
                        IosGroupedRow(
                            title = lib.name.orEmpty(),
                            subtitle = "${lib.songs?.size ?: 0} songs",
                            showDivider = idx < userLists.lastIndex,
                            onClick = {
                                val img = song.image?.lastOrNull()?.url ?: fallbackImg
                                val entry = SavedLibraries.Library.Songs(song.id, song.name(), fallbackDesc, img)
                                lib.songs?.add(entry)
                                prefs.savedLibrariesData = saved
                                Toast.makeText(context, "Added to ${lib.name}", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun EqualizerModalSheet(
    onDismiss: () -> Unit,
    onOpenSystemEq: () -> Unit
) {
    val context = LocalContext.current
    val colors = IosTheme.colors
    val sessionId = MusicPlayerManager.player?.audioSessionId ?: 0
    val hwPresets = remember(sessionId) {
        MusicPlayerManager.getEqualizerPresets()
    }
    var selectedPreset by remember { mutableIntStateOf(MusicPlayerManager.eqPresetIndex) }

    val presetItems = remember(hwPresets) {
        buildList {
            if (hwPresets.none { it.equals("Bass Boost", ignoreCase = true) }) {
                add(MusicPlayerManager.PRESET_BASS_BOOST to "Bass Boost")
            }
            hwPresets.forEachIndexed { idx, name ->
                add(idx to name)
            }
        }
    }

    LiquidModalSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Equalizer", style = MaterialTheme.typography.headlineMedium, color = colors.label)
                LiquidPillButton(onClick = onOpenSystemEq, height = 34.dp, horizontalPadding = 12.dp) {
                    Text("System DSP", style = MaterialTheme.typography.labelMedium, color = colors.label)
                }
            }
            Spacer(Modifier.height(14.dp))

            if (sessionId == 0) {
                Text(
                    text = "Start playing a track or open System DSP to configure audio presets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.secondaryLabel,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                IosGroupedSection {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(320.dp)) {
                        itemsIndexed(presetItems, key = { _, item -> item.first }) { listIdx, (presetIdx, name) ->
                            val isBassBoost = presetIdx == MusicPlayerManager.PRESET_BASS_BOOST
                            IosGroupedRow(
                                title = name,
                                subtitle = if (isBassBoost) "Deep sub-bass & warm low-end" else null,
                                showDivider = listIdx < presetItems.lastIndex,
                                trailing = {
                                    if (selectedPreset == presetIdx) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = colors.accent
                                        )
                                    }
                                },
                                onClick = {
                                    selectedPreset = presetIdx
                                    MusicPlayerManager.setEqualizerPreset(presetIdx)
                                    Toast.makeText(context, "Preset: $name", Toast.LENGTH_SHORT).show()
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
