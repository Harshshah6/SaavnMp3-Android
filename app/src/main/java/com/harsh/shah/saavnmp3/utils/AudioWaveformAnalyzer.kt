package com.harsh.shah.saavnmp3.utils

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time PCM audio frequency & loudness analyzer hooked into ExoPlayer's
 * [TeeAudioProcessor] (zero runtime permissions required).
 * Extracts true FFT frequency spectrum bins and track-position RMS envelope directly
 * from decoded PCM frames for the Now Playing waveform seekbar.
 */
@OptIn(UnstableApi::class)
object AudioWaveformAnalyzer : TeeAudioProcessor.AudioBufferSink {

    const val BAR_COUNT = 64
    private const val FFT_SIZE = 256
    private const val SPECTRUM_BINS = FFT_SIZE / 2

    private var sampleRateHz = 44100
    private var channelCount = 2
    private var encoding = C.ENCODING_PCM_16BIT

    // Audio-thread buffers (no heap allocations per frame)
    private val sampleRing = FloatArray(FFT_SIZE)
    private var ringWriteIdx = 0
    private var samplesSinceFft = 0

    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }
    private val bitReversed = IntArray(FFT_SIZE)
    private val cosTable = FloatArray(FFT_SIZE / 2)
    private val sinTable = FloatArray(FFT_SIZE / 2)

    private val rawBins = FloatArray(SPECTRUM_BINS)
    private val spectrumWork = FloatArray(BAR_COUNT)
    private val spectrumPublished = FloatArray(BAR_COUNT) { 0.12f }
    private val trackEnvelope = FloatArray(BAR_COUNT) { 0f }
    private val snapshotLock = Any()

    // Distribute bass, midrange, and treble bins naturally across bar positions so waveform
    // clusters stay organic rather than forming a monotonic left-to-right ramp.
    private val barToBinBand = IntArray(BAR_COUNT) { bar ->
        val groupPattern = intArrayOf(1, 3, 6, 2, 10, 4, 14, 8, 20, 5, 28, 12, 36, 7, 16, 44)
        val base = groupPattern[bar % groupPattern.size]
        val cycleOffset = (bar / groupPattern.size) * 2
        (base + cycleOffset).coerceIn(1, SPECTRUM_BINS - 2)
    }

    @Volatile
    var currentRms: Float = 0f
        private set

    init {
        val bits = Integer.numberOfTrailingZeros(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            var rev = 0
            var x = i
            for (b in 0 until bits) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            bitReversed[i] = rev
        }
        for (k in 0 until FFT_SIZE / 2) {
            val angle = -2.0 * PI * k / FFT_SIZE
            cosTable[k] = cos(angle).toFloat()
            sinTable[k] = sin(angle).toFloat()
        }
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        if (sampleRateHz > 0) this.sampleRateHz = sampleRateHz
        if (channelCount > 0) this.channelCount = channelCount
        this.encoding = encoding
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val remaining = buffer.remaining()
        if (remaining <= 0) return

        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val ch = channelCount.coerceAtLeast(1)

        when (encoding) {
            C.ENCODING_PCM_FLOAT -> processPcmFloat(dup, ch)
            else -> processPcm16(dup, ch)
        }
    }

    private fun processPcm16(buf: ByteBuffer, channels: Int) {
        val frameBytes = channels * 2
        val totalFrames = buf.remaining() / frameBytes
        if (totalFrames <= 0) return

        // Use contiguous frames so FFT bin frequencies stay true to sampleRateHz
        val startFrame = max(0, totalFrames - FFT_SIZE * 2)
        var sumSq = 0f
        var count = 0

        for (frame in startFrame until totalFrames) {
            val bytePos = buf.position() + frame * frameBytes
            var mono = 0f
            for (c in 0 until channels) {
                mono += buf.getShort(bytePos + c * 2) / 32768f
            }
            mono /= channels.toFloat()
            pushSample(mono)
            sumSq += mono * mono
            count++
        }

        if (count > 0) {
            currentRms = sqrt(sumSq / count).coerceIn(0f, 1f)
        }
    }

    private fun processPcmFloat(buf: ByteBuffer, channels: Int) {
        val frameBytes = channels * 4
        val totalFrames = buf.remaining() / frameBytes
        if (totalFrames <= 0) return

        val startFrame = max(0, totalFrames - FFT_SIZE * 2)
        var sumSq = 0f
        var count = 0

        for (frame in startFrame until totalFrames) {
            val bytePos = buf.position() + frame * frameBytes
            var mono = 0f
            for (c in 0 until channels) {
                mono += buf.getFloat(bytePos + c * 4)
            }
            mono /= channels.toFloat()
            pushSample(mono)
            sumSq += mono * mono
            count++
        }

        if (count > 0) {
            currentRms = sqrt(sumSq / count).coerceIn(0f, 1f)
        }
    }

    private fun pushSample(sample: Float) {
        sampleRing[ringWriteIdx] = sample
        ringWriteIdx = (ringWriteIdx + 1) % FFT_SIZE
        samplesSinceFft++
        if (samplesSinceFft >= FFT_SIZE / 2) {
            samplesSinceFft = 0
            computeSpectrum()
        }
    }

    private fun computeSpectrum() {
        for (i in 0 until FFT_SIZE) {
            val idx = (ringWriteIdx + i) % FFT_SIZE
            val windowed = sampleRing[idx] * hannWindow[i]
            val targetIdx = bitReversed[i]
            fftReal[targetIdx] = windowed
            fftImag[targetIdx] = 0f
        }

        var size = 2
        while (size <= FFT_SIZE) {
            val halfSize = size / 2
            val tableStep = FFT_SIZE / size
            var i = 0
            while (i < FFT_SIZE) {
                var k = 0
                for (j in i until i + halfSize) {
                    val cosW = cosTable[k]
                    val sinW = sinTable[k]
                    val idx2 = j + halfSize
                    val tReal = cosW * fftReal[idx2] - sinW * fftImag[idx2]
                    val tImag = sinW * fftReal[idx2] + cosW * fftImag[idx2]
                    fftReal[idx2] = fftReal[j] - tReal
                    fftImag[idx2] = fftImag[j] - tImag
                    fftReal[j] += tReal
                    fftImag[j] += tImag
                    k += tableStep
                }
                i += size
            }
            size = size shl 1
        }

        for (bin in 1 until SPECTRUM_BINS) {
            val re = fftReal[bin]
            val im = fftImag[bin]
            val mag = sqrt(re * re + im * im)
            val preEmphasis = 1f + (bin.toFloat() / SPECTRUM_BINS) * 1.8f
            rawBins[bin] = (ln(1f + mag * preEmphasis * 1.2f) / 2.8f).coerceIn(0f, 1f)
        }

        for (bar in 0 until BAR_COUNT) {
            val centerBin = barToBinBand[bar]
            val b0 = max(1, centerBin - 1)
            val b1 = min(SPECTRUM_BINS - 1, centerBin + 1)
            var sum = 0f
            for (b in b0..b1) sum += rawBins[b]
            val level = (sum / (b1 - b0 + 1)).coerceIn(0f, 1f)

            val prev = spectrumWork[bar]
            val coeff = if (level > prev) 0.58f else 0.22f
            spectrumWork[bar] = prev + (level - prev) * coeff
        }

        synchronized(snapshotLock) {
            System.arraycopy(spectrumWork, 0, spectrumPublished, 0, BAR_COUNT)
        }
    }

    /**
     * Records the real instantaneous audio energy at [progressFraction] (0..1) so
     * previously played bars retain their measured song amplitude envelope.
     */
    fun recordEnvelopeAt(progressFraction: Float) {
        val rms = currentRms
        if (rms <= 0.001f) return
        val idx = (progressFraction.coerceIn(0f, 0.9999f) * BAR_COUNT).toInt()
        val scaled = (rms * 2.4f).coerceIn(0.12f, 1f)
        synchronized(snapshotLock) {
            val prev = trackEnvelope[idx]
            trackEnvelope[idx] = if (prev <= 0f) scaled else (prev * 0.4f + scaled * 0.6f)
        }
    }

    /**
     * Copies smoothed frequency levels and measured envelope into [dest] for drawing.
     */
    fun copyWaveformBars(dest: FloatArray, progressFraction: Float) {
        val n = min(dest.size, BAR_COUNT)
        val activeIdx = (progressFraction.coerceIn(0f, 1f) * n).toInt()
        synchronized(snapshotLock) {
            for (i in 0 until n) {
                val freqLevel = spectrumPublished[i]
                val env = trackEnvelope[i]
                dest[i] = if (i <= activeIdx && env > 0f) {
                    (env * 0.55f + freqLevel * 0.55f).coerceIn(0.08f, 1f)
                } else {
                    freqLevel.coerceIn(0.08f, 1f)
                }
            }
        }
    }

    /**
     * Copies raw FFT frequency bins (1..SPECTRUM_BINS-1) for testing/inspection.
     */
    fun getLowVsHighBandEnergy(): Pair<Float, Float> {
        synchronized(snapshotLock) {
            var low = 0f
            for (b in 1..6) low += rawBins[b]
            var high = 0f
            for (b in 20..50) high += rawBins[b]
            return (low / 6f) to (high / 31f)
        }
    }

    fun analyzePcm16Samples(samples: ShortArray, sampleRate: Int = 44100, channels: Int = 1) {
        flush(sampleRate, channels, C.ENCODING_PCM_16BIT)
        val buf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) buf.putShort(s)
        buf.flip()
        handleBuffer(buf)
    }

    fun reset() {
        sampleRing.fill(0f)
        rawBins.fill(0f)
        spectrumWork.fill(0.12f)
        currentRms = 0f
        synchronized(snapshotLock) {
            spectrumPublished.fill(0.12f)
            trackEnvelope.fill(0f)
        }
    }
}
