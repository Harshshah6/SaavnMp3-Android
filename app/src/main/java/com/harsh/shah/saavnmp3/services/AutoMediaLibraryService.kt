package com.harsh.shah.saavnmp3.services

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.gson.Gson
import com.harsh.shah.saavnmp3.network.ApiManager
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.records.SongResponse
import com.harsh.shah.saavnmp3.records.sharedpref.SavedLibraries
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.SharedPreferenceManager
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Media3 MediaLibraryService that exposes the app's catalog to Android Auto
 * (and other media browse surfaces).
 *
 * Browse tree:
 *   Root
 *    ├── Recently Played   (flat song list from shared prefs)
 *    └── Liked Songs       (flat song list from shared prefs)
 *
 * Selecting a song resolves its stream URL via the JioSaavn API and plays it
 * with the shared ExoPlayer instance owned by MusicPlayerManager, so playback
 * state stays consistent with the rest of the app.
 */
@OptIn(UnstableApi::class)
class AutoMediaLibraryService : MediaLibraryService() {

    companion object {
        private const val TAG = "AutoMediaLibrarySvc"
        private const val ROOT_ID = "root"
        private const val RECENT_ID = "recently_played"
        private const val LIKED_ID = "liked_songs"
        /** Uri scheme used to signal "resolve via API then play". */
        private const val SCHEME_SAAVN = "saavn"
    }

    private var mediaSession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        // Reuse the app-wide player so Auto and the app share playback state.
        MusicPlayerManager.init(this)

        mediaSession = MediaLibrarySession.Builder(this, MusicPlayerManager.player!!, Callback())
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
        // Don't release the shared player — the app may still be using it.
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private inner class Callback : MediaLibrarySession.Callback {

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            return Futures.immediateFuture(resolveItemsBlocking(mediaItems))
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    resolveItemsBlocking(mediaItems),
                    startIndex.coerceAtLeast(0),
                    startPositionMs
                )
            )
        }

        /** Resolve saavn://<id> items into playable HTTP URLs (blocking). */
        private fun resolveItemsBlocking(
            mediaItems: MutableList<MediaItem>
        ): MutableList<MediaItem> {
            val resolved = mutableListOf<MediaItem>()
            for (item in mediaItems) {
                val uri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
                if (uri != null && uri.scheme == SCHEME_SAAVN) {
                    val songId = uri.schemeSpecificPart
                    val url = fetchStreamUrlBlocking(songId)
                    if (!url.isNullOrEmpty()) {
                        resolved.add(
                            item.buildUpon()
                                .setUri(url)
                                .setMediaId(songId)
                                .build()
                        )
                        continue
                    }
                }
                // Pass through items that already have a playable URI
                if (item.localConfiguration?.uri != null) resolved.add(item)
            }
            return resolved
        }

        // ------------------------------------------------------------------
        // Library / browse tree (MediaLibrarySession.Callback)
        // ------------------------------------------------------------------

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = MediaItem.Builder()
                .setMediaId(ROOT_ID)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                        .setTitle("Melotune")
                        .build()
                )
                .build()
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val prefs = SharedPreferenceManager.getInstance(this@AutoMediaLibraryService)
            val children: List<MediaItem> = when (parentId) {
                ROOT_ID -> listOf(
                    folderItem(RECENT_ID, "Recently Played", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                    folderItem(LIKED_ID, "Liked Songs", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS)
                )
                RECENT_ID -> prefs.getRecentlyPlayed().filterNotNull().map { it.toMediaItem() }
                LIKED_ID -> prefs.getLikedSongs().filterNotNull().map { it.toMediaItem() }
                else -> emptyList()
            }
            return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(children), params))
        }

        private fun folderItem(id: String, title: String, mediaType: Int): MediaItem =
            MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(mediaType)
                        .setTitle(title)
                        .build()
                )
                .build()

        private fun SavedLibraries.Library.Songs.toMediaItem(): MediaItem {
            val songId = id ?: ""
            return MediaItem.Builder()
                .setMediaId(songId)
                .setUri("${SCHEME_SAAVN}://$songId")
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .setTitle(title ?: "Unknown")
                        .setArtist(description ?: "")
                        .setArtworkUri(image?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                        .build()
                )
                .build()
        }
    }

    /** Blocking stream-URL fetch (runs on a media3 service thread). */
    private fun fetchStreamUrlBlocking(songId: String): String? {
        var resultUrl: String? = null
        val latch = CountDownLatch(1)
        try {
            ApiManager(this).retrieveSongById(songId, null, object : RequestNetwork.RequestListener {
                override fun onResponse(
                    tag: String?,
                    response: String?,
                    responseHeaders: HashMap<String?, Any?>?
                ) {
                    try {
                        val parsed = Gson().fromJson(response, SongResponse::class.java)
                        val first = parsed.data?.firstOrNull()
                        resultUrl = first?.let { MusicPlayerManager.getDownloadUrl(it.downloadUrl) }
                    } catch (e: Exception) {
                        Log.e(TAG, "parse error", e)
                    }
                    latch.countDown()
                }

                override fun onErrorResponse(tag: String?, message: String?) {
                    Log.e(TAG, "stream fetch failed: $message")
                    latch.countDown()
                }
            })
        } catch (e: Exception) {
            Log.e(TAG, "fetch error", e)
            latch.countDown()
        }
        latch.await(15, TimeUnit.SECONDS)
        return resultUrl?.takeIf { it.isNotBlank() }
    }
}
