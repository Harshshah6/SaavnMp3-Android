package com.harsh.shah.saavnmp3.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Software 10-band graphic EQ + bass-boost shelf + preamp + gentle RMS loudness normalizer
 * implemented as a Media3 [BaseAudioProcessor].
 *
 * Runs inside ExoPlayer's [androidx.media3.exoplayer.audio.DefaultAudioSink] prior to any
 * [androidx.media3.exoplayer.audio.TeeAudioProcessor], ensuring consistent audio shaping across
 * speakers, Bluetooth, wired headsets, Android Auto, and background playback regardless of OEM
 * hardware AudioEffect quirks.
 */
@UnstableApi
class DspEqualizerAudioProcessor : BaseAudioProcessor() {

    companion object {
        const val BAND_COUNT = 10
        val BAND_FREQUENCIES_HZ = floatArrayOf(
            32f, 64f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )
        val BAND_LABELS = arrayOf(
            "32", "64", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
        )
        const val MIN_GAIN_DB = -12.0f
        const val MAX_GAIN_DB = 12.0f
        private const val PEAKING_Q = 1.41f
        private const val BASS_SHELF_HZ = 85f
        private const val BASS_SHELF_Q = 0.707f
        private const val BASS_BOOST_MAX_DB = 6.5f
        private const val TARGET_RMS = 0.22f
        private const val MIN_NORM_GAIN = 0.65f
        private const val MAX_NORM_GAIN = 2.15f
    }

    data class AutoEqProfile(
        val bandGainsDb: FloatArray,
        val preampDb: Float,
        val sourceFormat: String
    )

    data class PresetDefinition(
        val id: Int,
        val name: String,
        val bandGainsDb: FloatArray,
        val preampDb: Float = 0f,
        val bassBoostStrength: Float = 0f
    )

    private class BiquadCoeffs(
        val b0: Double = 1.0,
        val b1: Double = 0.0,
        val b2: Double = 0.0,
        val a1: Double = 0.0,
        val a2: Double = 0.0
    ) {
        val isIdentity: Boolean =
            b0 == 1.0 && b1 == 0.0 && b2 == 0.0 && a1 == 0.0 && a2 == 0.0
    }

    private class FilterChainSnapshot(
        val enabled: Boolean,
        val preampLinear: Float,
        val loudnessNormalization: Boolean,
        val filters: Array<BiquadCoeffs>
    )

    @Volatile
    private var bandGainsDb = FloatArray(BAND_COUNT)

    @Volatile
    private var preampDb: Float = 0f

    @Volatile
    private var bassBoostStrength: Float = 0f

    @Volatile
    private var dspEnabled: Boolean = false

    @Volatile
    private var loudnessNormalizationEnabled: Boolean = false

    @Volatile
    private var snapshot = FilterChainSnapshot(
        enabled = false,
        preampLinear = 1f,
        loudnessNormalization = false,
        filters = emptyArray()
    )

    // Transposed Direct Form II delay state indexed by [filterIdx * channels + ch]
    private var z1 = DoubleArray(0)
    private var z2 = DoubleArray(0)
    private var stateChannelCount = 0
    private var normEnvelopeRms = TARGET_RMS
    private var normGain = 1.0f

    fun isDspEnabled(): Boolean = dspEnabled

    fun isLoudnessNormalizationEnabled(): Boolean = loudnessNormalizationEnabled

    fun getBandGainsDb(): FloatArray = bandGainsDb.copyOf()

    fun getPreampDb(): Float = preampDb

    fun getBassBoostStrength(): Float = bassBoostStrength

    fun updateParameters(
        enabled: Boolean,
        gainsDb: FloatArray,
        preampDb: Float,
        bassBoostStrength: Float,
        loudnessNormalizationEnabled: Boolean
    ) {
        val safeGains = FloatArray(BAND_COUNT) { idx ->
            gainsDb.getOrElse(idx) { 0f }.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        this.dspEnabled = enabled
        this.bandGainsDb = safeGains
        this.preampDb = preampDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        this.bassBoostStrength = bassBoostStrength.coerceIn(0f, 1f)
        this.loudnessNormalizationEnabled = loudnessNormalizationEnabled
        rebuildSnapshot()
    }

    fun setLoudnessNormalization(enabled: Boolean) {
        if (this.loudnessNormalizationEnabled == enabled) return
        this.loudnessNormalizationEnabled = enabled
        rebuildSnapshot()
    }

    fun applyPreset(preset: PresetDefinition, enabled: Boolean = true) {
        updateParameters(
            enabled = enabled,
            gainsDb = preset.bandGainsDb,
            preampDb = preset.preampDb,
            bassBoostStrength = preset.bassBoostStrength,
            loudnessNormalizationEnabled = this.loudnessNormalizationEnabled
        )
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supported = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supported) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        rebuildSnapshot(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val activeSnapshot = snapshot
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val needsProcessing =
            (activeSnapshot.enabled && (activeSnapshot.filters.isNotEmpty() || abs(activeSnapshot.preampLinear - 1f) > 0.001f)) ||
                activeSnapshot.loudnessNormalization

        if (!needsProcessing) {
            val size = inputBuffer.remaining()
            val out = replaceOutputBuffer(size)
            out.put(inputBuffer)
            out.flip()
            return
        }

        ensureStateCapacity(activeSnapshot.filters.size, channels)
        val byteCount = inputBuffer.remaining()
        val out = replaceOutputBuffer(byteCount)

        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            processPcm16(inputBuffer, out, channels, activeSnapshot)
        } else {
            processPcmFloat(inputBuffer, out, channels, activeSnapshot)
        }

        out.flip()
    }

    override fun onFlush() {
        clearDelayLines()
        normEnvelopeRms = TARGET_RMS
        normGain = 1.0f
    }

    override fun onReset() {
        z1 = DoubleArray(0)
        z2 = DoubleArray(0)
        stateChannelCount = 0
        normEnvelopeRms = TARGET_RMS
        normGain = 1.0f
    }

    private fun clearDelayLines() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    private fun ensureStateCapacity(filterCount: Int, channels: Int) {
        val required = filterCount * channels
        if (z1.size < required || stateChannelCount != channels) {
            z1 = DoubleArray(required)
            z2 = DoubleArray(required)
            stateChannelCount = channels
        }
    }

    private fun processPcm16(
        input: ByteBuffer,
        output: ByteBuffer,
        channels: Int,
        snap: FilterChainSnapshot
    ) {
        val filters = snap.filters
        val preamp = if (snap.enabled) snap.preampLinear else 1.0f
        val applyEq = snap.enabled
        val normalize = snap.loudnessNormalization
        val sampleCount = input.remaining() / 2
        val frames = sampleCount / channels

        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val attackCoeff = 1.0f - kotlin.math.exp((-1.0 / (0.18 * sr)).toFloat())
        val releaseCoeff = 1.0f - kotlin.math.exp((-1.0 / (1.8 * sr)).toFloat())

        for (frame in 0 until frames) {
            var frameSqSum = 0.0f
            for (ch in 0 until channels) {
                var x = (input.short.toFloat() / 32768.0f) * preamp
                if (applyEq) {
                    x = runBiquads(x.toDouble(), ch, channels, filters).toFloat()
                }
                if (normalize) {
                    frameSqSum += x * x
                    x *= normGain
                }
                val limited = softLimit(x)
                val pcm16 = (limited * 32767.0f).toInt().coerceIn(-32768, 32767).toShort()
                output.putShort(pcm16)
            }
            if (normalize) {
                val frameRms = sqrt((frameSqSum / channels).coerceAtLeast(1e-8f))
                val coeff = if (frameRms > normEnvelopeRms) attackCoeff else releaseCoeff
                normEnvelopeRms += coeff * (frameRms - normEnvelopeRms)
                val desired = if (normEnvelopeRms > 0.012f) {
                    (TARGET_RMS / normEnvelopeRms).coerceIn(MIN_NORM_GAIN, MAX_NORM_GAIN)
                } else {
                    1.0f
                }
                normGain += 0.002f * (desired - normGain)
            }
        }
    }

    private fun processPcmFloat(
        input: ByteBuffer,
        output: ByteBuffer,
        channels: Int,
        snap: FilterChainSnapshot
    ) {
        val filters = snap.filters
        val preamp = if (snap.enabled) snap.preampLinear else 1.0f
        val applyEq = snap.enabled
        val normalize = snap.loudnessNormalization
        val sampleCount = input.remaining() / 4
        val frames = sampleCount / channels

        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val attackCoeff = 1.0f - kotlin.math.exp((-1.0 / (0.18 * sr)).toFloat())
        val releaseCoeff = 1.0f - kotlin.math.exp((-1.0 / (1.8 * sr)).toFloat())

        for (frame in 0 until frames) {
            var frameSqSum = 0.0f
            for (ch in 0 until channels) {
                var x = input.float * preamp
                if (applyEq) {
                    x = runBiquads(x.toDouble(), ch, channels, filters).toFloat()
                }
                if (normalize) {
                    frameSqSum += x * x
                    x *= normGain
                }
                output.putFloat(softLimit(x))
            }
            if (normalize) {
                val frameRms = sqrt((frameSqSum / channels).coerceAtLeast(1e-8f))
                val coeff = if (frameRms > normEnvelopeRms) attackCoeff else releaseCoeff
                normEnvelopeRms += coeff * (frameRms - normEnvelopeRms)
                val desired = if (normEnvelopeRms > 0.012f) {
                    (TARGET_RMS / normEnvelopeRms).coerceIn(MIN_NORM_GAIN, MAX_NORM_GAIN)
                } else {
                    1.0f
                }
                normGain += 0.002f * (desired - normGain)
            }
        }
    }

    private fun runBiquads(
        sample: Double,
        channel: Int,
        channels: Int,
        filters: Array<BiquadCoeffs>
    ): Double {
        var x = sample
        for (i in filters.indices) {
            val c = filters[i]
            if (c.isIdentity) continue
            val idx = i * channels + channel
            val z1Val = z1[idx]
            val z2Val = z2[idx]
            val y = c.b0 * x + z1Val
            val nextZ1 = c.b1 * x - c.a1 * y + z2Val
            val nextZ2 = c.b2 * x - c.a2 * y
            z1[idx] = if (abs(nextZ1) < 1e-24) 0.0 else nextZ1
            z2[idx] = if (abs(nextZ2) < 1e-24) 0.0 else nextZ2
            x = y
        }
        return x
    }

    private fun softLimit(x: Float): Float {
        return when {
            x > 0.92f -> 0.92f + 0.08f * tanh((x - 0.92f) / 0.08f)
            x < -0.92f -> -0.92f + 0.08f * tanh((x + 0.92f) / 0.08f)
            else -> x
        }
    }

    private fun rebuildSnapshot(
        sampleRate: Int = inputAudioFormat.sampleRate,
        channels: Int = inputAudioFormat.channelCount
    ) {
        val sr = if (sampleRate > 0) sampleRate else 44100
        val builtFilters = ArrayList<BiquadCoeffs>(BAND_COUNT + 1)

        if (bassBoostStrength > 0.01f) {
            builtFilters.add(
                createLowShelf(
                    sampleRate = sr,
                    centerHz = BASS_SHELF_HZ.toDouble(),
                    gainDb = (bassBoostStrength * BASS_BOOST_MAX_DB).toDouble(),
                    q = BASS_SHELF_Q.toDouble()
                )
            )
        }

        val currentGains = bandGainsDb
        for (i in 0 until BAND_COUNT) {
            val gain = currentGains.getOrElse(i) { 0f }
            if (abs(gain) >= 0.05f) {
                builtFilters.add(
                    createPeakingEq(
                        sampleRate = sr,
                        centerHz = BAND_FREQUENCIES_HZ[i].toDouble(),
                        gainDb = gain.toDouble(),
                        q = PEAKING_Q.toDouble()
                    )
                )
            }
        }

        val preampLinear = 10.0.pow(preampDb / 20.0).toFloat()
        if (channels > 0) {
            ensureStateCapacity(builtFilters.size, channels)
        }
        snapshot = FilterChainSnapshot(
            enabled = dspEnabled,
            preampLinear = preampLinear,
            loudnessNormalization = loudnessNormalizationEnabled,
            filters = builtFilters.toTypedArray()
        )
    }

    private fun createPeakingEq(
        sampleRate: Int,
        centerHz: Double,
        gainDb: Double,
        q: Double
    ): BiquadCoeffs {
        val safeFc = centerHz.coerceIn(20.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * safeFc / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a

        return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    private fun createLowShelf(
        sampleRate: Int,
        centerHz: Double,
        gainDb: Double,
        q: Double
    ): BiquadCoeffs {
        val safeFc = centerHz.coerceIn(20.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * safeFc / sampleRate
        val sinW = sin(omega)
        val cosW = cos(omega)
        val alpha = sinW / (2.0 * q)
        val beta = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW + beta)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW - beta)
        val a0 = (a + 1.0) + (a - 1.0) * cosW + beta
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
        val a2 = (a + 1.0) + (a - 1.0) * cosW - beta

        return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
    }

    object Presets {
        const val PRESET_VOCAL = -3
        const val PRESET_ROCK = -4
        const val PRESET_POP = -5
        const val PRESET_CLASSICAL = -6
        const val PRESET_ELECTRONIC = -7
        const val PRESET_CUSTOM = -8

        val ALL: List<PresetDefinition> = listOf(
            PresetDefinition(
                id = -1,
                name = "Flat (Off)",
                bandGainsDb = FloatArray(BAND_COUNT),
                preampDb = 0f,
                bassBoostStrength = 0f
            ),
            PresetDefinition(
                id = -2,
                name = "Bass Boost",
                bandGainsDb = floatArrayOf(5.5f, 4.5f, 3.0f, 1.0f, -0.5f, -0.5f, 0.5f, 1.0f, 1.5f, 1.5f),
                preampDb = -2.5f,
                bassBoostStrength = 0.72f
            ),
            PresetDefinition(
                id = PRESET_VOCAL,
                name = "Vocal Clarity",
                bandGainsDb = floatArrayOf(-2.0f, -1.5f, -1.0f, 0.5f, 2.5f, 4.0f, 4.5f, 3.0f, 1.5f, 0.5f),
                preampDb = -1.5f
            ),
            PresetDefinition(
                id = PRESET_ROCK,
                name = "Rock",
                bandGainsDb = floatArrayOf(4.0f, 3.0f, 1.5f, -1.0f, -1.5f, 0.5f, 2.5f, 4.0f, 4.5f, 3.5f),
                preampDb = -2.0f
            ),
            PresetDefinition(
                id = PRESET_POP,
                name = "Pop",
                bandGainsDb = floatArrayOf(-1.0f, 1.5f, 3.0f, 3.5f, 2.0f, -0.5f, -1.0f, 1.0f, 2.5f, 3.0f),
                preampDb = -1.5f
            ),
            PresetDefinition(
                id = PRESET_CLASSICAL,
                name = "Classical",
                bandGainsDb = floatArrayOf(3.5f, 2.5f, 1.5f, 0.0f, -1.0f, -1.0f, 0.0f, 2.0f, 3.0f, 3.5f),
                preampDb = -1.5f
            ),
            PresetDefinition(
                id = PRESET_ELECTRONIC,
                name = "Electronic",
                bandGainsDb = floatArrayOf(5.0f, 4.0f, 2.0f, 0.0f, -2.0f, 1.5f, 1.0f, 2.5f, 4.5f, 5.0f),
                preampDb = -2.5f,
                bassBoostStrength = 0.45f
            )
        )

        fun byId(id: Int): PresetDefinition? = ALL.firstOrNull { it.id == id }
    }

    object AutoEqParser {
        private val PREAMP_REGEX = Regex("""Preamp:\s*([-+]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
        private val PARAM_REGEX = Regex(
            """Filter\s+\d+:\s*(ON|OFF)\s+(PK|LSC?|HSC?)\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([-+]?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+(\d+(?:\.\d+)?))?""",
            RegexOption.IGNORE_CASE
        )

        /**
         * Parses both AutoEQ `GraphicEQ: freq db; ...` and parametric EqualizerAPO
         * (`Preamp: -X dB` + `Filter N: ON PK Fc ... Gain ... Q ...`) profiles into Melotune's
         * 10-band curve.
         */
        fun parse(rawText: String): AutoEqProfile? {
            if (rawText.isBlank()) return null

            // 1. GraphicEQ format
            val graphicLine = rawText.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("GraphicEQ:", ignoreCase = true) }

            if (graphicLine != null) {
                val payload = graphicLine.substringAfter(":").trim()
                val points = payload.split(';')
                    .mapNotNull { entry ->
                        val parts = entry.trim().split(Regex("\\s+"))
                        if (parts.size >= 2) {
                            val freq = parts[0].toDoubleOrNull()
                            val db = parts[1].toDoubleOrNull()
                            if (freq != null && db != null && freq > 0.0) freq to db else null
                        } else null
                    }
                    .sortedBy { it.first }

                if (points.isNotEmpty()) {
                    val mapped = FloatArray(BAND_COUNT) { idx ->
                        interpolateLogFrequency(BAND_FREQUENCIES_HZ[idx].toDouble(), points)
                            .toFloat()
                            .coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                    }
                    val peak = mapped.maxOrNull() ?: 0f
                    val autoPreamp = if (peak > 0f) (-peak).coerceIn(MIN_GAIN_DB, 0f) else 0f
                    return AutoEqProfile(mapped, autoPreamp, "GraphicEQ")
                }
            }

            // 2. Parametric EqualizerAPO format
            val preamp = PREAMP_REGEX.find(rawText)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: 0f
            val filters = PARAM_REGEX.findAll(rawText)
                .mapNotNull { match ->
                    val state = match.groupValues[1].uppercase(Locale.US)
                    if (state != "ON") return@mapNotNull null
                    val type = match.groupValues[2].uppercase(Locale.US)
                    val fc = match.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
                    val gain = match.groupValues[4].toDoubleOrNull() ?: return@mapNotNull null
                    val q = match.groupValues[5].toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.707
                    ParametricFilter(type, fc, gain, q)
                }
                .toList()

            if (filters.isNotEmpty()) {
                val mapped = FloatArray(BAND_COUNT) { idx ->
                    val f = BAND_FREQUENCIES_HZ[idx].toDouble()
                    var totalDb = 0.0
                    for (flt in filters) {
                        totalDb += flt.gainDbAt(f)
                    }
                    totalDb.toFloat().coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
                }
                return AutoEqProfile(
                    bandGainsDb = mapped,
                    preampDb = preamp.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                    sourceFormat = "ParametricEQ"
                )
            }

            return null
        }

        private fun interpolateLogFrequency(
            targetHz: Double,
            points: List<Pair<Double, Double>>
        ): Double {
            if (targetHz <= points.first().first) return points.first().second
            if (targetHz >= points.last().first) return points.last().second
            for (i in 0 until points.size - 1) {
                val (f1, g1) = points[i]
                val (f2, g2) = points[i + 1]
                if (targetHz in f1..f2) {
                    val t = (ln(targetHz) - ln(f1)) / (ln(f2) - ln(f1)).coerceAtLeast(1e-9)
                    return g1 + t * (g2 - g1)
                }
            }
            return 0.0
        }

        private data class ParametricFilter(
            val type: String,
            val fc: Double,
            val gainDb: Double,
            val q: Double
        ) {
            fun gainDbAt(freqHz: Double): Double {
                val ratio = freqHz / fc.coerceAtLeast(1.0)
                return when {
                    type == "PK" -> {
                        val octaves = ln(ratio) / ln(2.0)
                        val bw = (1.0 / q).coerceAtLeast(0.15)
                        gainDb * kotlin.math.exp(-0.5 * (octaves / (bw * 0.5)).pow(2.0))
                    }
                    type.startsWith("LS") -> {
                        val slope = 1.0 / (1.0 + ratio.pow(2.0 * q.coerceAtLeast(0.5)))
                        gainDb * slope
                    }
                    type.startsWith("HS") -> {
                        val slope = ratio.pow(2.0 * q.coerceAtLeast(0.5)) /
                            (1.0 + ratio.pow(2.0 * q.coerceAtLeast(0.5)))
                        gainDb * slope
                    }
                    else -> 0.0
                }
            }
        }
    }
}
