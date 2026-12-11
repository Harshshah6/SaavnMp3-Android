package com.harsh.shah.saavnmp3

import androidx.compose.ui.graphics.Color
import com.harsh.shah.saavnmp3.activities.MusicOverviewActivity
import com.harsh.shah.saavnmp3.ui.player.PlayerUiState
import com.harsh.shah.saavnmp3.ui.theme.buildIosColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IosUiUnitTests {

    @Test
    fun testBuildIosColors_darkAndAmoled() {
        val light = buildIosColors(isDark = false, isAmoled = false, palette = "crimson")
        val dark = buildIosColors(isDark = true, isAmoled = false, palette = "crimson")
        val amoled = buildIosColors(isDark = true, isAmoled = true, palette = "crimson")

        assertFalse(light.isDark)
        assertTrue(dark.isDark)
        assertEquals(Color(0xFFF2F2F7), light.background)
        assertEquals(Color(0xFF0A0A0E), dark.background)
        assertEquals(Color(0xFF000000), amoled.background)
        assertNotEquals(light.accent, dark.accent)
    }

    @Test
    fun testBuildIosColors_palettesDiffer() {
        val palettes = listOf("emerald", "ocean", "purple", "crimson", "amber")
        val accents = palettes.map { buildIosColors(isDark = true, isAmoled = false, palette = it).accent }.toSet()
        assertEquals(palettes.size, accents.size)
    }

    @Test
    fun testPlayerUiState_progressClamping() {
        val empty = PlayerUiState()
        assertFalse(empty.hasActiveTrack)
        assertEquals(0f, empty.progressFraction, 0.0001f)

        val mid = PlayerUiState(musicId = "abc", positionMs = 50_000L, durationMs = 200_000L, bufferedMs = 100_000L)
        assertTrue(mid.hasActiveTrack)
        assertEquals(0.25f, mid.progressFraction, 0.0001f)
        assertEquals(0.50f, mid.bufferedFraction, 0.0001f)

        val overflow = PlayerUiState(musicId = "abc", positionMs = 300_000L, durationMs = 200_000L)
        assertEquals(1.0f, overflow.progressFraction, 0.0001f)
    }

    @Test
    fun testMusicOverviewFormatters() {
        assertEquals("0:05", MusicOverviewActivity.convertDuration(5_000L))
        assertEquals("3:25", MusicOverviewActivity.convertDuration(205_000L))
        assertEquals("1:02:05", MusicOverviewActivity.convertDuration(3_725_000L))
        assertEquals("500", MusicOverviewActivity.convertPlayCount(500))
        assertEquals("12K", MusicOverviewActivity.convertPlayCount(12_400))
        assertEquals("3M", MusicOverviewActivity.convertPlayCount(3_400_000))
    }

    @Test
    fun testBuildIosColors_accessibleOnAccentContrast() {
        val emerald = buildIosColors(isDark = true, isAmoled = false, palette = "emerald")
        val amber = buildIosColors(isDark = true, isAmoled = false, palette = "amber")
        val crimson = buildIosColors(isDark = true, isAmoled = false, palette = "crimson")

        assertEquals(Color(0xFF080A0C), emerald.onAccent)
        assertEquals(Color(0xFF080A0C), amber.onAccent)
        assertEquals(Color.White, crimson.onAccent)
    }
}
