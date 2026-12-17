package com.harsh.shah.saavnmp3.utils

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Fetches public playlist pages from external music services (Spotify, Apple Music,
 * YouTube Music, Amazon Music, etc.) and delegates HTML/JSON extraction to [ExternalPlaylistParser].
 */
object ExternalPlaylistFetcher {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    suspend fun fetchFromUrl(rawUrl: String): ExternalPlaylistParser.ParsedExternalPlaylist =
        withContext(Dispatchers.IO) {
            val cleanUrl = ExternalPlaylistParser.extractFirstHttpUrl(rawUrl)
                ?: throw IllegalArgumentException("Please enter a valid playlist URL or track list.")

            // Follow short-link redirects first (spotify.link, spoti.fi, amzn.to, youtu.be)
            val (resolvedUrl, initialHtml) = fetchPage(cleanUrl)
            val source = ExternalPlaylistParser.detectSource(resolvedUrl)

            if (source == ExternalPlaylistParser.PlaylistSource.SPOTIFY) {
                ExternalPlaylistParser.extractSpotifyEntity(resolvedUrl)?.let { (entityType, entityId) ->
                    val embedUrl = "https://open.spotify.com/embed/$entityType/$entityId"
                    val (_, embedHtml) = runCatching { fetchPage(embedUrl) }.getOrNull() ?: (embedUrl to "")
                    if (embedHtml.isNotBlank()) {
                        ExternalPlaylistParser.parseSpotifyHtml(embedHtml)?.let { return@withContext it }
                    }
                }
            }

            if (source == ExternalPlaylistParser.PlaylistSource.YOUTUBE_MUSIC) {
                val listId = ExternalPlaylistParser.extractYouTubePlaylistId(resolvedUrl)
                if (!listId.isNullOrBlank()) {
                    // Prefer standard youtube.com playlist URL as it SSR-renders ytInitialData consistently.
                    val ytPlaylistUrl = "https://www.youtube.com/playlist?list=$listId&hl=en"
                    val (_, ytHtml) = runCatching { fetchPage(ytPlaylistUrl) }.getOrNull() ?: (ytPlaylistUrl to "")
                    if (ytHtml.isNotBlank()) {
                        ExternalPlaylistParser.parseYouTubeHtml(ytHtml)?.let { return@withContext it }
                    }
                }
            }

            ExternalPlaylistParser.parseHtmlBySource(initialHtml, resolvedUrl, source)
                ?: throw IllegalStateException(
                    "Could not read tracks from this ${source.label} link. Make sure the playlist is public, or paste/import its CSV or song list instead."
                )
        }

    private fun fetchPage(url: String): Pair<String, String> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val finalUrl = response.request.url.toString()
            val body = response.body?.string().orEmpty()
            if (ExternalPlaylistParser.isAntiBotChallengePage(body)) {
                return finalUrl to body
            }
            if (!response.isSuccessful && body.isBlank()) {
                throw IOException("Server returned HTTP ${response.code}")
            }
            return finalUrl to body
        }
    }
}
