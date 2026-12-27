package com.harsh.shah.saavnmp3

import com.harsh.shah.saavnmp3.utils.AudioWaveformAnalyzer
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

    @Test
    fun testAudioWaveformAnalyzer_frequencyDiscrimination() {
        AudioWaveformAnalyzer.reset()
        val sampleRate = 44100
        val sampleCount = 512

        // 180 Hz bass sine wave (below 1 kHz)
        val bassPcm = ShortArray(sampleCount) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 180.0 * i / sampleRate) * 20000.0).toInt().toShort()
        }
        AudioWaveformAnalyzer.analyzePcm16Samples(bassPcm, sampleRate = sampleRate, channels = 1)
        val (bassLowEnergy, bassHighEnergy) = AudioWaveformAnalyzer.getLowVsHighBandEnergy()
        assertTrue("Bass signal must produce strong low-band energy", bassLowEnergy > bassHighEnergy)

        // Reset and feed 5500 Hz treble sine wave
        AudioWaveformAnalyzer.reset()
        val treblePcm = ShortArray(sampleCount) { i ->
            (kotlin.math.sin(2.0 * kotlin.math.PI * 5500.0 * i / sampleRate) * 20000.0).toInt().toShort()
        }
        AudioWaveformAnalyzer.analyzePcm16Samples(treblePcm, sampleRate = sampleRate, channels = 1)
        val (trebleLowEnergy, trebleHighEnergy) = AudioWaveformAnalyzer.getLowVsHighBandEnergy()
        assertTrue("Treble signal must produce stronger high-band energy", trebleHighEnergy > trebleLowEnergy)
    }

    @Test
    fun testPlaylistQuery_defaultsToHighLimitForFullCharts() {
        val q = com.harsh.shah.saavnmp3.network.ApiManager.buildPlaylistQuery(
            id = "1134543272",
            link = null,
            page = null,
            limit = null
        )
        assertEquals("1134543272", q["id"])
        assertEquals(0, q["page"])
        assertEquals(500, q["limit"])

        val explicit = com.harsh.shah.saavnmp3.network.ApiManager.buildPlaylistQuery(
            id = null,
            link = "https://www.jiosaavn.com/featured/top-charts/123",
            page = 2,
            limit = 75
        )
        assertEquals("https://www.jiosaavn.com/featured/top-charts/123", explicit["link"])
        assertEquals(2, explicit["page"])
        assertEquals(75, explicit["limit"])
    }
}
