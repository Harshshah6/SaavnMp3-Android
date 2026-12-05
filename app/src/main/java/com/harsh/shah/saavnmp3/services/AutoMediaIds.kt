package com.harsh.shah.saavnmp3.services

/**
 * Pure, Android-free helpers for the Android Auto media-id scheme.
 *
 * Car queue items look like `song:<context>:<tag>:<songId>` where context is
 * one of trending / playlist:&lt;playlistId&gt; / liked / search:&lt;query&gt;.
 * Everything here is plain string logic so it runs on the JVM unit-test
 * source set; [AutoMediaLibraryService] is the only production caller.
 */
object AutoMediaIds {
    const val PREFIX_SONG = "song:"
    const val CTX_TRENDING = "trending"
    const val CTX_PLAYLIST_PREFIX = "playlist:"
    const val CTX_LIKED = "liked"
    const val CTX_DOWNLOADS = "downloads"
    const val CTX_SEARCH = "search"

    /** Builds a car queue item id, e.g. `song:trending:default:abc123`. */
    fun songMediaId(context: String, tag: String, songId: String): String =
        "$PREFIX_SONG$context:$tag:$songId"

    /** Reduces any stored id (full mediaId or bare song id) to the song id. */
    fun songIdOf(mediaId: String): String = mediaId.substringAfterLast(":")

    /**
     * Recovers the queue context from a mediaId, e.g. `search:love songs`
     * from `song:search:love songs:s123`. Colons inside the tag survive
     * because only the final `:<songId>` segment is stripped. Ids without
     * the prefix pass through unchanged.
     */
    fun contextOf(mediaId: String): String {
        val withoutPrefix = mediaId.removePrefix(PREFIX_SONG)
        return withoutPrefix.substringBeforeLast(":${songIdOf(mediaId)}", withoutPrefix)
    }

    /**
     * Normalizes persisted queue ids (full mediaIds, bare song ids, or stale
     * stream URLs from older builds) down to playable song ids.
     */
    fun normalizeResumptionIds(ids: List<String>): List<String> =
        ids.map(::songIdOf)
            .filter { it.isNotEmpty() && "://" !in it && !it.startsWith("/") }

    /**
     * Reduces a `saavn://` scheme-specific part to a bare song id.
     * `android.net.Uri` keeps the `//` of hierarchical URIs
     * (`Uri.parse("saavn://abc").schemeSpecificPart == "//abc"`), which must
     * never reach the song lookup; opaque forms (`saavn:abc`) pass through.
     */
    fun songIdFromSaavnSchemePart(schemeSpecificPart: String): String =
        schemeSpecificPart.trimStart('/')

    /**
     * Remaps the tapped position onto the *resolved* queue: resolution drops
     * unplayable items, so the pre-resolution index can point at the wrong
     * song (or out of bounds). Finds the tapped song by id, else clamps the
     * fallback into the resolved bounds (0 when empty).
     */
    fun remapStartIndex(
        tappedSongId: String,
        resolvedMediaIds: List<String>,
        fallbackIndex: Int
    ): Int {
        val found = resolvedMediaIds.indexOfFirst { songIdOf(it) == tappedSongId }
        if (found >= 0) return found
        if (resolvedMediaIds.isEmpty()) return 0
        return fallbackIndex.coerceIn(0, resolvedMediaIds.size - 1)
    }
}
