package com.harsh.shah.saavnmp3

import com.harsh.shah.saavnmp3.utils.TrackDownloader
import com.harsh.shah.saavnmp3.utils.UpdateUtil
import com.samyak.lrclib.LrcLib
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MelotuneUnitTests {

    @Test
    fun testTrackFilenameSanitization() {
        assertEquals("Song_Name", TrackDownloader.sanitizeFilename("Song/Name"))
        assertEquals("Song_Name___", TrackDownloader.sanitizeFilename("Song:Name?*\""))
        assertEquals("Hello World", TrackDownloader.sanitizeFilename("  Hello World  "))
        assertEquals("Collection", TrackDownloader.sanitizeFilename("   ...   "))
    }

    @Test
    fun testVersionComparison() {
        val method = UpdateUtil::class.java.getDeclaredMethod("isVersionGreater", String::class.java, String::class.java)
        method.isAccessible = true

        val isGreater1 = method.invoke(UpdateUtil, "1.0.24", "1.0.23") as Boolean
        assertTrue(isGreater1)

        val isGreater2 = method.invoke(UpdateUtil, "1.0.23", "1.0.23") as Boolean
        assertFalse(isGreater2)

        val isGreater3 = method.invoke(UpdateUtil, "1.0.22", "1.0.23") as Boolean
        assertFalse(isGreater3)

        val isGreater4 = method.invoke(UpdateUtil, "2.0.0", "1.0.23") as Boolean
        assertTrue(isGreater4)
    }

    @Test
    fun testLrcLyricsParsing() {
        val lrcSample = """
            [ti:Test Title]
            [ar:Test Artist]
            [00:05.50]First line of lyrics
            [00:10.123]Second line of lyrics with 3-digit ms
            [01:00.00]Third line
        """.trimIndent()

        val parsed = LrcLib.Lyrics(lrcSample).sentences
        assertNotNull(parsed)
        val map = parsed!!
        assertEquals("", map[0L])
        assertEquals("First line of lyrics", map[5500L])
        assertEquals("Second line of lyrics with 3-digit ms", map[10123L])
        assertEquals("Third line", map[60000L])
    }

    @Test
    fun testLrcLyricsMultiTimestamp() {
        val lrcSample = """
            [00:02.00][00:08.00]Repeated line
        """.trimIndent()

        val parsed = LrcLib.Lyrics(lrcSample).sentences
        assertNotNull(parsed)
        val map = parsed!!
        assertEquals("Repeated line", map[2000L])
        assertEquals("Repeated line", map[8000L])
    }
}
