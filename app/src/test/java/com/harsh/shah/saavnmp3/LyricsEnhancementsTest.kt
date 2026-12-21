package com.harsh.shah.saavnmp3.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsEnhancementsTest {

    @Test
    fun romanizesDevanagariHindiReadable() {
        assertTrue(LyricsRomanizer.containsIndicScript("केसरिया तेरा"))
        val out = LyricsRomanizer.romanize("केसरिया तेरा इश्क")
        assertTrue("Expected Latin output, got: $out", out.contains("kesariy"))
        assertTrue("Expected tera in output, got: $out", out.contains("tera"))
        assertFalse(LyricsRomanizer.containsIndicScript(out))
    }

    @Test
    fun romanizesGurmukhiPunjabiReadable() {
        val sample = "ਸਤਿ ਸ੍ਰੀ"
        assertTrue(LyricsRomanizer.containsIndicScript(sample))
        val out = LyricsRomanizer.romanize(sample)
        assertFalse(LyricsRomanizer.containsIndicScript(out))
        assertTrue(out.contains("sat"))
    }

    @Test
    fun preservesEnglishAndPunctuationUnchanged() {
        val english = "Shape of You (2017) ♪"
        assertFalse(LyricsRomanizer.containsIndicScript(english))
        assertEquals(english, LyricsRomanizer.romanize(english))
    }

    @Test
    fun detectsRomanizableLyricsInTrackLines() {
        val englishOnly = listOf(0L to "Hello world", 2000L to "Another line")
        assertFalse(LyricsRomanizer.hasRomanizableLyrics(englishOnly))

        val hindiLines = listOf(0L to "रब्बा ने तुझको बनाने में")
        assertTrue(LyricsRomanizer.hasRomanizableLyrics(hindiLines))
    }
}
