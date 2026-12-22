package com.harsh.shah.saavnmp3.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningStatsAndQuickPicksTest {

    @Test
    fun statsAggregation_filtersByPeriodAndRanksCorrectly() {
        val now = 1_797_862_000_000L
        val twoDaysAgo = now - (2L * 24 * 60 * 60 * 1000L)
        val twentyDaysAgo = now - (20L * 24 * 60 * 60 * 1000L)

        val events = listOf(
            PlayEventEntity(1, "s1", "Kesariya", "Pritam, Arijit", "Brahmastra", "", 180_000L, twoDaysAgo),
            PlayEventEntity(2, "s1", "Kesariya", "Pritam", "Brahmastra", "", 120_000L, now - 60_000L),
            PlayEventEntity(3, "s2", "Tum Hi Ho", "Arijit Singh", "Aashiqui 2", "", 210_000L, twoDaysAgo),
            PlayEventEntity(4, "s3", "Old Hit", "Classic Artist", "Archive", "", 240_000L, twentyDaysAgo)
        )

        val weekSummary = ListeningStatsManager.aggregate(events, ListeningStatsManager.Period.WEEK, now)
        assertEquals(3, weekSummary.totalPlayCount)
        assertEquals(510_000L, weekSummary.totalListeningMs)
        assertEquals("s1", weekSummary.topSongs.first().songId)
        assertEquals(2, weekSummary.topSongs.first().playCount)

        val monthSummary = ListeningStatsManager.aggregate(events, ListeningStatsManager.Period.MONTH, now)
        assertEquals(4, monthSummary.totalPlayCount)
        assertEquals(750_000L, monthSummary.totalListeningMs)
    }

    @Test
    fun statsAggregation_ignoresDescriptionStringsInTopArtists() {
        val now = 1_797_862_000_000L
        val events = listOf(
            PlayEventEntity(1, "s1", "Song 1", "14.2M plays | 2024 | Sony Music", "", "", 60_000L, now),
            PlayEventEntity(2, "s2", "Song 2", "Arijit Singh, Pritam", "", "", 90_000L, now)
        )
        val summary = ListeningStatsManager.aggregate(events, ListeningStatsManager.Period.ALL_TIME, now)
        assertEquals(1, summary.topArtists.size)
        assertEquals("Arijit Singh", summary.topArtists.first().name)
    }

    @Test
    fun formatDurationHuman_rendersReadableUnits() {
        assertEquals("0m", ListeningStatsManager.formatDurationHuman(0L))
        assertEquals("<1m", ListeningStatsManager.formatDurationHuman(12_000L))
        assertEquals("45m", ListeningStatsManager.formatDurationHuman(45 * 60_000L))
        assertEquals("2h 15m", ListeningStatsManager.formatDurationHuman((2 * 60 + 15) * 60_000L))
    }

    @Test
    fun quickPicks_togglesAndCapsAtMaxItems() {
        var list = emptyList<QuickPicksManager.QuickPickItem>()
        for (i in 1..10) {
            val (next, pinned) = QuickPicksManager.toggleItemInList(
                list,
                QuickPicksManager.QuickPickItem("id_$i", "Song $i", "Artist", "", QuickPicksManager.TYPE_SONG, i.toLong())
            )
            assertTrue(pinned)
            list = next
        }
        assertEquals(QuickPicksManager.MAX_PINNED_ITEMS, list.size)
        assertEquals("id_10", list.first().id)

        // Toggling an existing item removes it cleanly
        val (afterUnpin, pinnedAfter) = QuickPicksManager.toggleItemInList(
            list,
            QuickPicksManager.QuickPickItem("id_10", "Song 10", "Artist", "", QuickPicksManager.TYPE_SONG)
        )
        assertFalse(pinnedAfter)
        assertEquals(QuickPicksManager.MAX_PINNED_ITEMS - 1, afterUnpin.size)
        assertTrue(afterUnpin.none { it.id == "id_10" })
    }

    @Test
    fun updateUtil_versionComparisonAndReleaseFormattingWork() {
        assertTrue(UpdateUtil.isVersionGreater("1.0.28", "1.0.27"))
        assertTrue(UpdateUtil.isVersionGreater("v2.0.0", "1.9.9"))
        assertFalse(UpdateUtil.isVersionGreater("1.0.27", "1.0.27"))
        assertFalse(UpdateUtil.isVersionGreater("1.0.26", "1.0.27"))

        val formatted = UpdateUtil.formatReleaseNotes("### Audio\n- 10-band EQ\n* AutoEQ support")
        assertTrue(formatted.contains("AUDIO"))
        assertTrue(formatted.contains("• 10-band EQ"))
        assertTrue(formatted.contains("• AutoEQ support"))
    }
}
