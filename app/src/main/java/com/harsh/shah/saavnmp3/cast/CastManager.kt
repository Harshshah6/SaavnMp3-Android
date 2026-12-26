package com.harsh.shah.saavnmp3.cast

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.harsh.shah.saavnmp3.utils.MusicPlayerManager
import com.harsh.shah.saavnmp3.utils.TrackDownloader
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Coordinates FOSS Chromecast (mDNS + Cast v2) and UPnP / DLNA MediaRenderer discovery and playback.
 */
object CastManager {

    enum class CastConnectionState { IDLE, CONNECTING, CONNECTED, FAILED }

    interface CastStateListener {
        fun onCastDevicesUpdated(devices: List<CastDevice>, scanning: Boolean)
        fun onCastSessionChanged(connectedDevice: CastDevice?, isRemotePlaying: Boolean)
        fun onCastConnectionStateChanged(
            state: CastConnectionState,
            targetDevice: CastDevice?,
            errorMessage: String?
        ) {}
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newCachedThreadPool()
    private val pollScheduler = Executors.newSingleThreadScheduledExecutor()
    private var pollFuture: ScheduledFuture<*>? = null
    private val listeners = CopyOnWriteArraySet<CastStateListener>()
    private val chromecast = ChromecastV2Controller().apply {
        onMediaStatusUpdated = { posMs, durMs, playing ->
            lastKnownPositionMs = posMs
            if (durMs > 0L) lastKnownDurationMs = durMs
            lastPositionTimestampMs = SystemClock.elapsedRealtime()
            val changed = isRemotePlaying != playing
            isRemotePlaying = playing
            if (changed) {
                mainHandler.post { notifySession() }
            }
        }
        onTrackFinished = {
            if (!advancingTrack) {
                advancingTrack = true
                mainHandler.post {
                    MusicPlayerManager.nextTrack()
                    mainHandler.postDelayed({ advancingTrack = false }, 2500L)
                }
            }
        }
    }

    @Volatile
    private var advancingTrack: Boolean = false

    @Volatile
    private var hasStartedCurrentUpnpTrack: Boolean = false

    @Volatile
    var connectionState: CastConnectionState = CastConnectionState.IDLE
        private set

    @Volatile
    var connectingDevice: CastDevice? = null
        private set

    @Volatile
    var connectionError: String? = null
        private set

    @Volatile
    private var lastKnownPositionMs: Long = 0L

    @Volatile
    private var lastKnownDurationMs: Long = 0L

    @Volatile
    private var lastPositionTimestampMs: Long = 0L

    private var castDevices = listOf<CastDevice>()
    private var upnpDevices = listOf<CastDevice>()

    @Volatile
    var connectedDevice: CastDevice? = null
        private set

    @Volatile
    var isRemotePlaying: Boolean = false
        private set

    @Volatile
    var isScanning: Boolean = false
        private set

    fun isCasting(): Boolean = connectedDevice != null

    fun addListener(listener: CastStateListener) {
        listeners.add(listener)
        listener.onCastDevicesUpdated(mergedDevices(), isScanning)
        listener.onCastSessionChanged(connectedDevice, isRemotePlaying)
        listener.onCastConnectionStateChanged(connectionState, connectingDevice, connectionError)
    }

    fun removeListener(listener: CastStateListener) {
        listeners.remove(listener)
    }

    fun startDiscovery(context: Context) {
        val appCtx = context.applicationContext
        isScanning = true
        notifyDevices()

        chromecast.startDiscovery(appCtx) { list ->
            castDevices = list
            mainHandler.post { notifyDevices() }
        }

        ioExecutor.execute {
            val found = UpnpDlnaController.discover(appCtx)
            upnpDevices = found
            isScanning = false
            mainHandler.post { notifyDevices() }
        }
    }

    fun stopDiscovery() {
        isScanning = false
        chromecast.stopDiscovery()
        notifyDevices()
    }

    fun connectAndCastCurrentTrack(context: Context, device: CastDevice, onResult: (Boolean) -> Unit = {}) {
        val appCtx = context.applicationContext
        connectionState = CastConnectionState.CONNECTING
        connectingDevice = device
        connectionError = null
        mainHandler.post { notifyConnectionState() }

        ioExecutor.execute {
            val resolvedUrl = resolveCastableUrl(appCtx)
            if (resolvedUrl.isNullOrBlank()) {
                mainHandler.post {
                    connectionState = CastConnectionState.FAILED
                    connectionError = "No active track URL available to cast."
                    notifyConnectionState()
                    onResult(false)
                }
                return@execute
            }
            val title = MusicPlayerManager.MUSIC_TITLE.orEmpty().ifBlank { "Melotune Track" }
            val artist = MusicPlayerManager.MUSIC_DESCRIPTION.orEmpty()
            val rawArt = MusicPlayerManager.IMAGE_URL.orEmpty()
            val art = CastMediaHttpServer.prepareWatermarkedArtwork(appCtx, rawArt) ?: rawArt

            val ok = when (device.type) {
                CastProtocolType.CHROMECAST -> chromecast.connectAndPlay(device, resolvedUrl, title, artist, art)
                CastProtocolType.UPNP_DLNA -> UpnpDlnaController.playMedia(device.controlUrl, resolvedUrl, title, artist, art)
            }
            mainHandler.post {
                if (ok) {
                    connectedDevice = device
                    connectingDevice = null
                    connectionState = CastConnectionState.CONNECTED
                    connectionError = null
                    isRemotePlaying = true
                    hasStartedCurrentUpnpTrack = false
                    lastKnownPositionMs = 0L
                    lastKnownDurationMs = MusicPlayerManager.player?.duration?.coerceAtLeast(0L) ?: 0L
                    lastPositionTimestampMs = SystemClock.elapsedRealtime()
                    MusicPlayerManager.player?.pause()
                    startStatusPolling()
                } else {
                    connectionState = CastConnectionState.FAILED
                    connectingDevice = device
                    connectionError = "Could not connect to ${device.name}. Check Wi-Fi and try again."
                }
                notifyConnectionState()
                notifySession()
                onResult(ok)
            }
        }
    }

    fun onTrackChanged(context: Context) {
        val dev = connectedDevice ?: return
        val appCtx = context.applicationContext
        ioExecutor.execute {
            val resolvedUrl = resolveCastableUrl(appCtx) ?: return@execute
            val title = MusicPlayerManager.MUSIC_TITLE.orEmpty().ifBlank { "Melotune Track" }
            val artist = MusicPlayerManager.MUSIC_DESCRIPTION.orEmpty()
            val rawArt = MusicPlayerManager.IMAGE_URL.orEmpty()
            val art = CastMediaHttpServer.prepareWatermarkedArtwork(appCtx, rawArt) ?: rawArt
            val ok = when (dev.type) {
                CastProtocolType.CHROMECAST -> chromecast.loadMedia(resolvedUrl, title, artist, art)
                CastProtocolType.UPNP_DLNA -> UpnpDlnaController.playMedia(dev.controlUrl, resolvedUrl, title, artist, art)
            }
            if (ok) {
                isRemotePlaying = true
                hasStartedCurrentUpnpTrack = false
                lastKnownPositionMs = 0L
                lastKnownDurationMs = 0L
                lastPositionTimestampMs = SystemClock.elapsedRealtime()
                mainHandler.post {
                    MusicPlayerManager.player?.pause()
                    notifySession()
                }
            }
        }
    }

    fun togglePlayPause() {
        val dev = connectedDevice ?: return
        val targetPlay = !isRemotePlaying
        lastKnownPositionMs = getRemotePositionMs()
        lastPositionTimestampMs = SystemClock.elapsedRealtime()
        ioExecutor.execute {
            val ok = when (dev.type) {
                CastProtocolType.CHROMECAST -> if (targetPlay) chromecast.play() else chromecast.pause()
                CastProtocolType.UPNP_DLNA -> if (targetPlay) UpnpDlnaController.play(dev.controlUrl) else UpnpDlnaController.pause(dev.controlUrl)
            }
            if (ok) {
                isRemotePlaying = targetPlay
                lastPositionTimestampMs = SystemClock.elapsedRealtime()
                mainHandler.post { notifySession() }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val dev = connectedDevice ?: return
        lastKnownPositionMs = positionMs
        lastPositionTimestampMs = SystemClock.elapsedRealtime()
        ioExecutor.execute {
            when (dev.type) {
                CastProtocolType.CHROMECAST -> chromecast.seek(positionMs)
                CastProtocolType.UPNP_DLNA -> UpnpDlnaController.seek(dev.controlUrl, positionMs)
            }
        }
    }

    fun getRemotePositionMs(): Long {
        val dev = connectedDevice ?: return 0L
        if (dev.type == CastProtocolType.CHROMECAST) {
            val est = chromecast.getEstimatedPositionMs()
            if (est > 0L) return est
        }
        if (!isRemotePlaying || lastPositionTimestampMs <= 0L) return lastKnownPositionMs
        val delta = (SystemClock.elapsedRealtime() - lastPositionTimestampMs).coerceAtLeast(0L)
        val est = lastKnownPositionMs + delta
        return if (lastKnownDurationMs > 0L) est.coerceIn(0L, lastKnownDurationMs) else est
    }

    fun getRemoteDurationMs(): Long {
        val dev = connectedDevice ?: return 0L
        if (dev.type == CastProtocolType.CHROMECAST) {
            val d = chromecast.getDurationMs()
            if (d > 0L) return d
        }
        return lastKnownDurationMs
    }

    private fun startStatusPolling() {
        stopStatusPolling()
        pollFuture = pollScheduler.scheduleWithFixedDelay({
            val dev = connectedDevice ?: return@scheduleWithFixedDelay
            when (dev.type) {
                CastProtocolType.CHROMECAST -> chromecast.requestMediaStatus()
                CastProtocolType.UPNP_DLNA -> {
                    val info = UpnpDlnaController.getPositionInfo(dev.controlUrl)
                    if (info != null) {
                        lastKnownPositionMs = info.relTimeMs
                        if (info.trackDurationMs > 0L) lastKnownDurationMs = info.trackDurationMs
                        lastPositionTimestampMs = SystemClock.elapsedRealtime()
                        if (info.relTimeMs > 4000L) hasStartedCurrentUpnpTrack = true
                        if (hasStartedCurrentUpnpTrack && info.trackDurationMs > 10_000L && info.relTimeMs >= info.trackDurationMs - 1500L && !advancingTrack) {
                            advancingTrack = true
                            hasStartedCurrentUpnpTrack = false
                            mainHandler.post {
                                MusicPlayerManager.nextTrack()
                                mainHandler.postDelayed({ advancingTrack = false }, 2500L)
                            }
                        }
                    }
                }
            }
        }, 1, 2, TimeUnit.SECONDS)
    }

    private fun stopStatusPolling() {
        pollFuture?.cancel(true)
        pollFuture = null
    }

    fun disconnect() {
        stopStatusPolling()
        val dev = connectedDevice
        connectedDevice = null
        connectingDevice = null
        connectionState = CastConnectionState.IDLE
        connectionError = null
        isRemotePlaying = false
        hasStartedCurrentUpnpTrack = false
        lastKnownPositionMs = 0L
        lastKnownDurationMs = 0L
        lastPositionTimestampMs = 0L
        CastMediaHttpServer.stop()
        ioExecutor.execute {
            when (dev?.type) {
                CastProtocolType.CHROMECAST -> chromecast.disconnect()
                CastProtocolType.UPNP_DLNA -> UpnpDlnaController.stop(dev.controlUrl)
                null -> {}
            }
        }
        notifyConnectionState()
        notifySession()
    }

    private fun resolveCastableUrl(context: Context): String? {
        val localFile = TrackDownloader.findDownloadedFile(MusicPlayerManager.MUSIC_TITLE)
        if (localFile != null && localFile.exists()) {
            val proxied = CastMediaHttpServer.startAndServe(context, localFile)
            if (!proxied.isNullOrBlank()) return proxied
        }
        val remote = MusicPlayerManager.SONG_URL.orEmpty()
        if (remote.isBlank()) return null
        return if (remote.startsWith("http:")) remote.replaceFirst("http:", "https:") else remote
    }

    private fun mergedDevices(): List<CastDevice> {
        val map = LinkedHashMap<String, CastDevice>()
        castDevices.forEach { map[it.id] = it }
        upnpDevices.forEach { map[it.id] = it }
        return map.values.toList()
    }

    private fun notifyDevices() {
        val list = mergedDevices()
        listeners.forEach { it.onCastDevicesUpdated(list, isScanning) }
    }

    private fun notifySession() {
        listeners.forEach { it.onCastSessionChanged(connectedDevice, isRemotePlaying) }
    }

    private fun notifyConnectionState() {
        listeners.forEach { it.onCastConnectionStateChanged(connectionState, connectingDevice, connectionError) }
    }
}
