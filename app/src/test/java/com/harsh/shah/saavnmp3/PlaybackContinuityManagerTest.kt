package com.harsh.shah.saavnmp3

import androidx.media3.common.Player
import com.harsh.shah.saavnmp3.utils.PlaybackContinuityManager
import com.harsh.shah.saavnmp3.utils.PlaybackSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackContinuityManagerTest {

    @Test
    fun roundTrip_preservesTrackQueuePositionAndModes() {
        val original = PlaybackSnapshot(
            musicId = "song_2",
            title = "Kesariya",
            description = "Pritam",
            imageUrl = "https://example.com/art.jpg",
            songUrl = "https://example.com/song.mp4",
            queue = listOf("song_1", "song_2", "song_3"),
            trackPosition = 1,
            playbackPositionMs = 74_500L,
            durationMs = 268_000L,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ALL,
            imageBgColor = -123456,
            textOnImageColor = -1,
            textOnImageColor1 = -2236963,
            savedAtMs = 1_700_000_000L
        )

        val json = PlaybackContinuityManager.serialize(original)
        val restored = PlaybackContinuityManager.deserialize(json)

        assertNotNull(restored)
        assertEquals(original, restored)
    }

    @Test
    fun normalize_rejectsBlankMusicId() {
        val invalid = PlaybackSnapshot(
            musicId = "   ",
            queue = listOf("song_1")
        )
        assertNull(PlaybackContinuityManager.serialize(invalid))
        assertNull(PlaybackContinuityManager.deserialize("{\"musicId\":\"\"}"))
    }

    @Test
    fun normalize_cleansQueueAndRealignsTrackPosition() {
        val messy = PlaybackSnapshot(
            musicId = "song_b",
            queue = listOf("", "song_a", "song_b", "  ", "song_c"),
            trackPosition = 99,
            playbackPositionMs = -500L,
            durationMs = 120_000L,
            repeatMode = 42
        )

        val normalized = PlaybackContinuityManager.normalize(messy)
        assertNotNull(normalized)
        assertEquals(listOf("song_a", "song_b", "song_c"), normalized!!.queue)
        assertEquals(1, normalized.trackPosition)
        assertEquals(0L, normalized.playbackPositionMs)
        assertEquals(Player.REPEAT_MODE_OFF, normalized.repeatMode)
    }

    @Test
    fun normalize_fallsBackToMusicIdQueueWhenQueueEmpty() {
        val emptyQueue = PlaybackSnapshot(
            musicId = "solo_1",
            queue = emptyList(),
            trackPosition = 3,
            playbackPositionMs = 500_000L,
            durationMs = 180_000L
        )

        val normalized = PlaybackContinuityManager.normalize(emptyQueue)!!
        assertEquals(listOf("solo_1"), normalized.queue)
        assertEquals(0, normalized.trackPosition)
        assertEquals(180_000L, normalized.playbackPositionMs)
        assertTrue(normalized.durationMs == 180_000L)
    }
}
