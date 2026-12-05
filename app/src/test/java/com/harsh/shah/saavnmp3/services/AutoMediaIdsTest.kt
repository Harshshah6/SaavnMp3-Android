package com.harsh.shah.saavnmp3.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for the Android Auto media-id scheme. These pin the contract
 * between browse ([AutoMediaLibraryService.childrenBlocking]), queue
 * construction ([AutoMediaLibraryService.buildFullQueueBlocking]) and
 * resumption, so a malformed id can never silently break the car UI.
 */
class AutoMediaIdsTest {

    @Test
    fun songMediaId_buildsExpectedFormat() {
        assertEquals(
            "song:trending:default:abc123",
            AutoMediaIds.songMediaId(AutoMediaIds.CTX_TRENDING, "default", "abc123")
        )
        assertEquals(
            "song:liked:default:s9",
            AutoMediaIds.songMediaId(AutoMediaIds.CTX_LIKED, "default", "s9")
        )
    }

    @Test
    fun songIdOf_extractsTrailingSegment() {
        assertEquals("abc123", AutoMediaIds.songIdOf("song:trending:default:abc123"))
        assertEquals("s9", AutoMediaIds.songIdOf("song:liked:default:s9"))
    }

    @Test
    fun songIdOf_passesThroughBareIds() {
        assertEquals("abc123", AutoMediaIds.songIdOf("abc123"))
    }

    @Test
    fun contextOf_recoversQueueContext() {
        assertEquals(
            "trending:default",
            AutoMediaIds.contextOf("song:trending:default:abc123")
        )
        assertEquals(
            "playlist:pl42:default",
            AutoMediaIds.contextOf("song:playlist:pl42:default:s7")
        )
    }

    @Test
    fun contextOf_keepsColonsInsideSearchQuery() {
        // Query "love: 80s hits" must not be mistaken for id segments.
        val mediaId = AutoMediaIds.songMediaId(
            "${AutoMediaIds.CTX_SEARCH}:love: 80s hits", "default", "s1"
        )
        assertEquals("s1", AutoMediaIds.songIdOf(mediaId))
        assertEquals("search:love: 80s hits:default", AutoMediaIds.contextOf(mediaId))
    }

    @Test
    fun mediaId_roundTripsThroughBuilder() {
        val contexts = listOf(
            AutoMediaIds.CTX_TRENDING,
            "${AutoMediaIds.CTX_PLAYLIST_PREFIX}pl1",
            AutoMediaIds.CTX_LIKED,
            "${AutoMediaIds.CTX_SEARCH}:q"
        )
        for (context in contexts) {
            val mediaId = AutoMediaIds.songMediaId(context, "default", "songX")
            assertEquals("songX", AutoMediaIds.songIdOf(mediaId))
            assertEquals("$context:default", AutoMediaIds.contextOf(mediaId))
        }
    }

    @Test
    fun contextOf_handlesSearchIdsWithoutTagSegment() {
        // Production search items are `song:search:<query>:<id>` (no tag).
        assertEquals("s1", AutoMediaIds.songIdOf("song:search:love songs:s1"))
        assertEquals("search:love songs", AutoMediaIds.contextOf("song:search:love songs:s1"))
    }

    @Test
    fun normalizeResumptionIds_reducesFullMediaIds() {
        val normalized = AutoMediaIds.normalizeResumptionIds(
            listOf(
                "song:trending:default:abc",
                "song:search:hits:default:def",
                "ghi"
            )
        )
        assertEquals(listOf("abc", "def", "ghi"), normalized)
    }

    @Test
    fun normalizeResumptionIds_dropsStaleUrls() {
        // Older builds persisted raw stream URLs; those must never reach
        // the song lookup or the car gets an unresolvable queue.
        val normalized = AutoMediaIds.normalizeResumptionIds(
            listOf(
                "https://cdn.example.com/abc.mp3",
                "http://cdn.example.com/def.mp3",
                "/storage/song.mp3",
                "",
                "song:liked:default:ok1"
            )
        )
        assertEquals(listOf("ok1"), normalized)
    }

    @Test
    fun normalizeResumptionIds_emptyStaysEmpty() {
        assertTrue(AutoMediaIds.normalizeResumptionIds(emptyList()).isEmpty())
    }

    @Test
    fun saavnSchemePart_stripsHierarchicalSlashes() {
        // Uri.parse("saavn://abc").schemeSpecificPart is "//abc": the lookup
        // must see the bare id or every queue item burns a doomed fetch.
        assertEquals("abc123", AutoMediaIds.songIdFromSaavnSchemePart("//abc123"))
        assertEquals("abc123", AutoMediaIds.songIdFromSaavnSchemePart("abc123"))
        assertEquals("", AutoMediaIds.songIdFromSaavnSchemePart("//"))
    }

    @Test
    fun remapStartIndex_findsTappedSongAfterDrops() {
        // Tapped s3 sat at pre-resolution index 2; s1 was dropped, so the
        // resolved position is 1, not 2.
        val resolved = listOf(
            "song:playlist:p:s2",
            "song:playlist:p:s3",
            "song:playlist:p:s4"
        )
        assertEquals(1, AutoMediaIds.remapStartIndex("s3", resolved, 2))
    }

    @Test
    fun remapStartIndex_clampsFallbackWhenTappedDropped() {
        val resolved = listOf("song:playlist:p:s2", "song:playlist:p:s3")
        assertEquals(1, AutoMediaIds.remapStartIndex("s9", resolved, 7))
        assertEquals(0, AutoMediaIds.remapStartIndex("s9", resolved, -1))
    }

    @Test
    fun remapStartIndex_emptyQueueReturnsZero() {
        assertEquals(0, AutoMediaIds.remapStartIndex("s1", emptyList(), 0))
    }
}
