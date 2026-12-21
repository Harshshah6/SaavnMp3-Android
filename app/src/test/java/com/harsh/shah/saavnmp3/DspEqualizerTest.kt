package com.harsh.shah.saavnmp3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DspEqualizerTest {

    @Test
    fun parseGraphicEq_interpolatesAllTenBands() {
        val sample = "GraphicEQ: 25 6.0; 100 3.0; 1000 0.0; 16000 -4.0"
        val profile = DspEqualizerAudioProcessor.AutoEqParser.parse(sample)

        assertNotNull(profile)
        assertEquals("GraphicEQ", profile!!.sourceFormat)
        assertEquals(DspEqualizerAudioProcessor.BAND_COUNT, profile.bandGainsDb.size)
        assertTrue("32 Hz should stay positive boost", profile.bandGainsDb[0] > 4.5f)
        assertTrue("16 kHz should match -4 dB target", abs(profile.bandGainsDb[9] - (-4.0f)) < 0.1f)
        assertTrue("Preamp should compensate positive peak", profile.preampDb < 0f)
    }

    @Test
    fun parseParametricEq_extractsPreampAndBands() {
        val sample = """
            Preamp: -4.8 dB
            Filter 1: ON PK Fc 64 Hz Gain 5.0 dB Q 1.41
            Filter 2: ON PK Fc 4000 Hz Gain -3.5 dB Q 2.0
            Filter 3: OFF PK Fc 1000 Hz Gain 9.0 dB Q 1.0
        """.trimIndent()
        val profile = DspEqualizerAudioProcessor.AutoEqParser.parse(sample)

        assertNotNull(profile)
        assertEquals("ParametricEQ", profile!!.sourceFormat)
        assertEquals(-4.8f, profile.preampDb, 0.05f)
        assertTrue("64 Hz band should boost strongly", profile.bandGainsDb[1] > 4.0f)
        assertTrue("4 kHz band should attenuate", profile.bandGainsDb[7] < -2.5f)
        assertTrue("Disabled filter 3 should be ignored", abs(profile.bandGainsDb[5]) < 0.5f)
    }

    @Test
    fun parseInvalidAutoEq_returnsNull() {
        assertNull(DspEqualizerAudioProcessor.AutoEqParser.parse("   "))
        assertNull(DspEqualizerAudioProcessor.AutoEqParser.parse("hello world"))
    }

    @Test
    fun pcm16Processing_bypassVsBassBoostDiffersCleanly() {
        val dsp = DspEqualizerAudioProcessor()
        dsp.configure(AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
        dsp.flush()

        // Generate 512 stereo frames of a 60 Hz sub-bass sine wave
        val frames = 512
        val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 60.0 * i / 44100.0) * 6000.0).toInt().toShort()
            input.putShort(s)
            input.putShort(s)
        }

        // Bypass
        dsp.updateParameters(
            enabled = false,
            gainsDb = FloatArray(10),
            preampDb = 0f,
            bassBoostStrength = 0f,
            loudnessNormalizationEnabled = false
        )
        input.position(0)
        dsp.queueInput(input)
        val bypassed = dsp.output
        assertEquals(frames * 4, bypassed.remaining())

        // Boost sub-bass strongly (+6 dB at 64 Hz + 80% Bass Boost)
        val gains = FloatArray(10).also { it[1] = 6.0f }
        dsp.updateParameters(
            enabled = true,
            gainsDb = gains,
            preampDb = 0f,
            bassBoostStrength = 0.8f,
            loudnessNormalizationEnabled = false
        )
        input.position(0)
        dsp.queueInput(input)
        val boosted = dsp.output
        assertEquals(frames * 4, boosted.remaining())

        var peakBoosted = 0
        while (boosted.hasRemaining()) {
            peakBoosted = maxOf(peakBoosted, abs(boosted.short.toInt()))
        }
        assertTrue("Boosted 60 Hz output should exceed input amplitude 6000 (was $peakBoosted)", peakBoosted > 7500)
    }

    @Test
    fun builtInPresets_resolveById() {
        assertEquals("Bass Boost", DspEqualizerAudioProcessor.Presets.byId(-2)?.name)
        assertEquals("Vocal Clarity", DspEqualizerAudioProcessor.Presets.byId(DspEqualizerAudioProcessor.Presets.PRESET_VOCAL)?.name)
        assertNull(DspEqualizerAudioProcessor.Presets.byId(-999))
    }
}
