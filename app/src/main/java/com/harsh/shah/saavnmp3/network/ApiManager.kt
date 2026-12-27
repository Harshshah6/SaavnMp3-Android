package com.harsh.shah.saavnmp3.network

import android.content.Context
import android.util.Log
import com.harsh.shah.saavnmp3.network.utility.RequestNetwork
import com.harsh.shah.saavnmp3.network.utility.RequestNetworkController
import org.json.JSONObject

class ApiManager(private val context: Context?) {
    private val requestNetwork: RequestNetwork = RequestNetwork(context)

    fun globalSearch(text: String?, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = text ?: ""
        request("search", queryMap, listener)
    }

    fun searchSongs(
        query: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = query
        if (page != null) queryMap["page"] = page
        if (limit != null) queryMap["limit"] = limit
        request("search/songs", queryMap, listener)
    }

    fun searchAlbums(
        query: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = query
        if (page != null) queryMap["page"] = page
        if (limit != null) queryMap["limit"] = limit
        request("search/albums", queryMap, listener)
    }

    fun searchArtists(
        query: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = query
        if (page != null) queryMap["page"] = page
        if (limit != null) queryMap["limit"] = limit
        request("search/artists", queryMap, listener)
    }

    fun searchPlaylists(
        query: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = query
        if (page != null) queryMap["page"] = page
        if (limit != null) queryMap["limit"] = limit
        request("search/playlists", queryMap, listener)
    }

    fun retrieveSongsByIds(ids: String, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["ids"] = ids
        request("songs", queryMap, listener)
    }

    fun retrieveSongByLink(link: String, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["link"] = link
        request("songs", queryMap, listener)
    }

    fun retrieveSongById(id: String, lyrics: Boolean?, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        if (lyrics != null) queryMap["lyrics"] = lyrics
        request("songs/$id", queryMap, listener)
    }

    fun retrieveLyricsById(id: String, listener: RequestNetwork.RequestListener?) {
        request("songs/$id/lyrics", null, listener)
    }

    fun retrieveSongSuggestions(
        id: String,
        limit: Int?,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        if (limit != null) queryMap["limit"] = limit
        request("songs/$id/suggestions", queryMap, listener)
    }

    fun retrieveAlbumById(id: String, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["id"] = id
        request("albums", queryMap, listener)
    }

    fun retrieveAlbumByLink(link: String, listener: RequestNetwork.RequestListener?) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["link"] = link
        request("albums", queryMap, listener)
    }

    fun retrieveArtistsById(
        id: String, page: Int?, songCount: Int?, albumCount: Int?,
        sortBy: String?, sortOrder: String?, listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["id"] = id

        if (page != null) queryMap["page"] = page
        if (songCount != null) queryMap["songCount"] = songCount
        if (albumCount != null) queryMap["albumCount"] = albumCount
        if (sortBy != null) queryMap["sortBy"] = sortBy
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder

        request("artists", queryMap, listener)
    }

    fun retrieveArtistsByLink(
        link: String, page: Int?, songCount: Int?, albumCount: Int?,
        sortBy: String?, sortOrder: String?, listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["link"] = link

        if (page != null) queryMap["page"] = page
        if (songCount != null) queryMap["songCount"] = songCount
        if (albumCount != null) queryMap["albumCount"] = albumCount
        if (sortBy != null) queryMap["sortBy"] = sortBy
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder

        request("artists", queryMap, listener)
    }

    fun retrieveArtistById(
        id: String, page: Int?, songCount: Int?, albumCount: Int?,
        sortBy: SortBy?, sortOrder: SortOrder?, listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()

        if (page != null) queryMap["page"] = page
        if (songCount != null) queryMap["songCount"] = songCount
        if (albumCount != null) queryMap["albumCount"] = albumCount
        if (sortBy != null) queryMap["sortBy"] = sortBy.name
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder.name

        request("artists/$id", queryMap, listener)
    }

    fun retrieveArtistSongs(
        id: String, page: Int?, sortBy: SortBy?, sortOrder: SortOrder?,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        if (page != null) queryMap["page"] = page
        if (sortBy != null) queryMap["sortBy"] = sortBy.name
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder.name
        request("artists/$id/songs", queryMap, listener)
    }

    fun retrieveArtistAlbums(
        id: String, page: Int?, sortBy: SortBy?, sortOrder: SortOrder?,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        if (page != null) queryMap["page"] = page
        if (sortBy != null) queryMap["sortBy"] = sortBy.name
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder.name
        request("artists/$id/albums", queryMap, listener)
    }

    fun retrievePlaylistById(
        id: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = buildPlaylistQuery(id = id, link = null, page = page, limit = limit)
        request("playlists", queryMap, listener)
    }

    fun retrievePlaylistByLink(
        link: String, page: Int?, limit: Int?,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = buildPlaylistQuery(id = null, link = link, page = page, limit = limit)
        request("playlists", queryMap, listener)
    }

    /**
     * Currently trending content. `language` is required by the API.
     * @param type one of "song", "album" or "playlist" (defaults to "song")
     */
    fun retrieveTrending(
        type: String?,
        language: String,
        listener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["language"] = language
        if (!type.isNullOrBlank()) queryMap["type"] = type
        request("trending", queryMap, listener)
    }

    /** Editorial charts. Each chart can be opened as a playlist by its id. */
    fun retrieveCharts(listener: RequestNetwork.RequestListener?) {
        request("charts", null, listener)
    }

    /**
     * Pings a server without any failover so the settings screen can report
     * whether a URL is actually reachable.
     */
    fun testServer(baseUrl: String, listener: RequestNetwork.RequestListener?) {
        if (listener == null) return
        if (!ServerConfig.isValidBaseUrl(baseUrl)) {
            listener.onErrorResponse(null, "Invalid server URL")
            return
        }

        val queryMap = HashMap<String?, Any?>()
        queryMap["query"] = "test"
        queryMap["limit"] = 1

        val testNetwork = RequestNetwork(context)
        testNetwork.setParams(queryMap, RequestNetworkController.REQUEST_PARAM)
        testNetwork.startRequestNetwork(
            RequestNetworkController.GET,
            ServerConfig.normalizeBaseUrl(baseUrl) + "search/songs",
            "",
            listener
        )
    }

    fun retrieveArtistById(artistId: String, requestListener: RequestNetwork.RequestListener?) {
        retrieveArtistById(artistId, null, null, null, null, null, requestListener)
    }

    fun retrieveArtistSongs(
        artistId: String, page: Int, sortBy: SortBy?, sortOrder: SortOrder?,
        requestListener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["page"] = if (page == -1) 0 else page
        if (sortBy != null) queryMap["sortBy"] = sortBy.name
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder.name

        request("artists/$artistId/songs", queryMap, requestListener)
    }

    fun retrieveArtistSongs(artistId: String, requestListener: RequestNetwork.RequestListener?) {
        retrieveArtistSongs(artistId, 0, null, null, requestListener)
    }

    fun retrieveArtistAlbums(
        artistId: String, page: Int, sortBy: SortBy?, sortOrder: SortOrder?,
        requestListener: RequestNetwork.RequestListener?
    ) {
        val queryMap = HashMap<String?, Any?>()
        queryMap["page"] = if (page == -1) 0 else page
        if (sortBy != null) queryMap["sortBy"] = sortBy.name
        if (sortOrder != null) queryMap["sortOrder"] = sortOrder.name

        request("artists/$artistId/albums", queryMap, requestListener)
    }

    fun retrieveArtistAlbums(
        artistId: String,
        page: Int,
        requestListener: RequestNetwork.RequestListener?
    ) {
        retrieveArtistAlbums(artistId, page, null, null, requestListener)
    }

    private fun request(
        path: String,
        params: HashMap<String?, Any?>?,
        listener: RequestNetwork.RequestListener?
    ) {
        if (listener == null) {
            Log.w(TAG, "Skipping request without a listener: $path")
            return
        }

        val baseUrls = ServerConfig.getBaseUrls(context)
        if (baseUrls.isEmpty()) {
            listener.onErrorResponse(null, "No API server configured")
            return
        }
        executeWithFailover(path, params, baseUrls, 0, listener)
    }

    /**
     * Tries [path] against [baseUrls] in order. A server is skipped when the
     * request throws, when the body is not JSON at all, or when the API reports
     * `success: false`. On the last server a valid JSON error is forwarded to
     * the caller so its existing error UI can still show the server message,
     * while a broken (non-JSON/blank) body is reported as an error instead of
     * being handed to Gson.
     */
    private fun executeWithFailover(
        path: String,
        params: HashMap<String?, Any?>?,
        baseUrls: List<String>,
        index: Int,
        listener: RequestNetwork.RequestListener
    ) {
        val baseUrl = baseUrls[index]
        val wrappedListener = object : RequestNetwork.RequestListener {
            override fun onResponse(
                tag: String?,
                response: String?,
                responseHeaders: HashMap<String?, Any?>?
            ) {
                val json = parseApiResponse(response)
                val success = json?.optBoolean("success", false) == true

                if ((json == null || !success) && index < baseUrls.lastIndex) {
                    Log.w(TAG, "Server $baseUrl returned an unusable response, trying next")
                    if (json == null) ServerConfig.markBaseUrlFailure(baseUrl)
                    executeWithFailover(path, params, baseUrls, index + 1, listener)
                    return
                }

                if (json == null) {
                    ServerConfig.markBaseUrlFailure(baseUrl)
                    listener.onErrorResponse(tag, "Server returned an invalid response")
                    return
                }

                if (success) {
                    ServerConfig.markBaseUrlSuccess(baseUrl)
                }
                listener.onResponse(tag, response, responseHeaders)
            }

            override fun onErrorResponse(tag: String?, message: String?) {
                if (index < baseUrls.lastIndex) {
                    Log.w(TAG, "Server $baseUrl failed ($message), trying next")
                    ServerConfig.markBaseUrlFailure(baseUrl)
                    executeWithFailover(path, params, baseUrls, index + 1, listener)
                } else {
                    listener.onErrorResponse(tag, message)
                }
            }
        }

        requestNetwork.setParams(params, RequestNetworkController.REQUEST_PARAM)
        requestNetwork.startRequestNetwork(
            RequestNetworkController.GET,
            baseUrl + path,
            "",
            wrappedListener
        )
    }

    /**
     * Returns the parsed JSON object for a response body, or null when the body
     * is empty, HTML, or otherwise not a JSON object.
     */
    private fun parseApiResponse(response: String?): JSONObject? {
        if (response.isNullOrBlank()) return null
        return try {
            JSONObject(response.trim())
        } catch (e: Exception) {
            null
        }
    }

    enum class SortBy {
        popularity,
        latest,
        alphabetical
    }

    enum class SortOrder {
        asc,
        desc
    }

    companion object {
        private const val TAG = "ApiManager"

        @Deprecated("Use ServerConfig.DEFAULT_BASE_URL")
        const val BASE_URL = ServerConfig.DEFAULT_BASE_URL

        const val DEFAULT_PLAYLIST_PAGE = 0
        const val DEFAULT_PLAYLIST_LIMIT = 500

        fun buildPlaylistQuery(
            id: String?,
            link: String?,
            page: Int?,
            limit: Int?
        ): HashMap<String?, Any?> {
            val queryMap = HashMap<String?, Any?>()
            if (!id.isNullOrBlank()) queryMap["id"] = id
            if (!link.isNullOrBlank()) queryMap["link"] = link
            queryMap["page"] = page ?: DEFAULT_PLAYLIST_PAGE
            queryMap["limit"] = limit ?: DEFAULT_PLAYLIST_LIMIT
            return queryMap
        }

        const val SONGS = "songs"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val PLAYLISTS = "playlists"
    }
}
