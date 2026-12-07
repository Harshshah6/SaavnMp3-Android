package com.harsh.shah.saavnmp3.services

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for the Android Auto seed queries. These pin that the car
 * honors the phone's home language filter exactly like the phone home
 * screen, and that "All" keeps the generic seeds.
 */
class AutoSeedsTest {

    @Test
    fun trendingSeeds_allKeepsGenericSeeds() {
        val expected = listOf("Trending Hits", "Top Songs", "Hits")
        assertEquals(expected, AutoSeeds.trendingSeeds("All"))
        assertEquals(expected, AutoSeeds.trendingSeeds("all"))
        assertEquals(expected, AutoSeeds.trendingSeeds("ALL"))
        assertEquals(expected, AutoSeeds.trendingSeeds(""))
        assertEquals(expected, AutoSeeds.trendingSeeds("   "))
    }

    @Test
    fun trendingSeeds_languageBakesIntoQueryText() {
        assertEquals(
            listOf(
                "Telugu Hits",
                "Telugu 2026",
                "Telugu Latest",
                "Telugu Romantic",
                "Telugu Top",
                "Telugu"
            ),
            AutoSeeds.trendingSeeds("Telugu")
        )
    }

    @Test
    fun playlistSeeds_allKeepsGenericSeeds() {
        val expected = listOf("Hits", "Top", "Party", "Love")
        assertEquals(expected, AutoSeeds.playlistSeeds("All"))
        assertEquals(expected, AutoSeeds.playlistSeeds("all"))
        assertEquals(expected, AutoSeeds.playlistSeeds(""))
    }

    @Test
    fun playlistSeeds_languageBakesIntoQueryText() {
        assertEquals(
            listOf(
                "Hindi Hits",
                "Best of Hindi",
                "Hindi Top 50",
                "Hindi"
            ),
            AutoSeeds.playlistSeeds("Hindi")
        )
    }
}
