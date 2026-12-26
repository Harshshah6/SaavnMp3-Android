package com.harsh.shah.saavnmp3.cast

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Pure-Kotlin FOSS Chromecast (Cast v2) discovery via Android NsdManager (_googlecast._tcp.)
 * and CastChannel TLS/protobuf media control using the Default Media Receiver (CC1AD845).
 */
class ChromecastV2Controller {

    companion object {
        private const val SERVICE_TYPE = "_googlecast._tcp."
        private const val DEFAULT_MEDIA_RECEIVER_APP_ID = "CC1AD845"
        private const val NS_CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
        private const val NS_HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
        private const val NS_RECEIVER = "urn:x-cast:com.google.cast.receiver"
        private const val NS_MEDIA = "urn:x-cast:com.google.cast.media"

        internal fun encodeCastMessage(
            sourceId: String,
            destinationId: String,
            namespace: String,
            payloadUtf8: String
        ): ByteArray {
            val out = ByteArrayOutputStream()
            writeVarintField(out, 1, 0) // protocol_version = CASTV2_1_0 (0)
            writeStringField(out, 2, sourceId)
            writeStringField(out, 3, destinationId)
            writeStringField(out, 4, namespace)
            writeVarintField(out, 5, 0) // payload_type = STRING (0)
            writeStringField(out, 6, payloadUtf8)
            return out.toByteArray()
        }

        internal data class CastWireMessage(
            val sourceId: String,
            val destinationId: String,
            val namespace: String,
            val payloadUtf8: String
        )

        internal fun decodeCastMessage(bytes: ByteArray): CastWireMessage {
            var idx = 0
            var src = ""
            var dst = ""
            var ns = ""
            var payload = ""
            while (idx < bytes.size) {
                val tag = readVarint(bytes, idx)
                idx = tag.nextIndex
                val fieldNum = (tag.value ushr 3).toInt()
                val wireType = (tag.value and 0x7).toInt()
                when (wireType) {
                    0 -> {
                        val v = readVarint(bytes, idx)
                        idx = v.nextIndex
                    }
                    2 -> {
                        val len = readVarint(bytes, idx)
                        idx = len.nextIndex
                        val strLen = len.value.toInt().coerceIn(0, bytes.size - idx)
                        val str = String(bytes, idx, strLen, Charsets.UTF_8)
                        idx += strLen
                        when (fieldNum) {
                            2 -> src = str
                            3 -> dst = str
                            4 -> ns = str
                            6 -> payload = str
                        }
                    }
                    else -> break
                }
            }
            return CastWireMessage(src, dst, ns, payload)
        }

        private data class VarintResult(val value: Long, val nextIndex: Int)

        private fun readVarint(bytes: ByteArray, start: Int): VarintResult {
            var i = start
            var res = 0L
            var shift = 0
            while (i < bytes.size) {
                val b = bytes[i++].toInt() and 0xFF
                res = res or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) break
                shift += 7
            }
            return VarintResult(res, i)
        }

        private fun writeVarint(out: ByteArrayOutputStream, value: Int) {
            var v = value
            while ((v and 0x7F.inv()) != 0) {
                out.write((v and 0x7F) or 0x80)
                v = v ushr 7
            }
            out.write(v and 0x7F)
        }

        private fun writeVarintField(out: ByteArrayOutputStream, fieldNumber: Int, value: Int) {
            writeVarint(out, (fieldNumber shl 3) or 0)
            writeVarint(out, value)
        }

        private fun writeStringField(out: ByteArrayOutputStream, fieldNumber: Int, value: String) {
            val bytes = value.toByteArray(Charsets.UTF_8)
            writeVarint(out, (fieldNumber shl 3) or 2)
            writeVarint(out, bytes.size)
            out.write(bytes)
        }
    }

    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val discoveredDevices = CopyOnWriteArrayList<CastDevice>()
    private val executor = Executors.newSingleThreadScheduledExecutor()

    private var socket: SSLSocket? = null
    private var outputStream: OutputStream? = null
    private var heartbeatFuture: ScheduledFuture<*>? = null
    private val requestId = AtomicInteger(1)

    @Volatile
    private var transportId: String? = null

    @Volatile
    private var mediaSessionId: Int = 0

    @Volatile
    private var lastReportedPositionMs: Long = 0L

    @Volatile
    private var lastStatusElapsedMs: Long = 0L

    @Volatile
    private var lastDurationMs: Long = 0L

    @Volatile
    var isMediaPlaying: Boolean = false
        private set

    var onMediaStatusUpdated: ((positionMs: Long, durationMs: Long, playing: Boolean) -> Unit)? = null
    var onTrackFinished: (() -> Unit)? = null

    fun startDiscovery(context: Context, onUpdated: (List<CastDevice>) -> Unit) {
        stopDiscovery()
        discoveredDevices.clear()
        val mgr = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        nsdManager = mgr

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo?) {
                val name = serviceInfo?.serviceName ?: return
                discoveredDevices.removeAll { it.id == name || it.name == name }
                onUpdated(discoveredDevices.toList())
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                val info = serviceInfo ?: return
                @Suppress("DEPRECATION")
                mgr.resolveService(info, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(si: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo?) {
                        val r = resolved ?: return
                        @Suppress("DEPRECATION")
                        val host = r.host?.hostAddress ?: return
                        val port = r.port.takeIf { it > 0 } ?: 8009
                        val attrs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) r.attributes else emptyMap()
                        val fn = attrs["fn"]?.let { String(it, Charsets.UTF_8) } ?: r.serviceName
                        val md = attrs["md"]?.let { String(it, Charsets.UTF_8) } ?: "Chromecast"
                        val id = attrs["id"]?.let { String(it, Charsets.UTF_8) } ?: "${host}:$port"
                        val dev = CastDevice(
                            id = id,
                            name = fn,
                            model = md,
                            type = CastProtocolType.CHROMECAST,
                            host = host,
                            port = port
                        )
                        discoveredDevices.removeAll { it.id == dev.id }
                        discoveredDevices.add(dev)
                        onUpdated(discoveredDevices.toList())
                    }
                })
            }
        }
        discoveryListener = listener
        try {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener ?: return
        discoveryListener = null
        try {
            nsdManager?.stopServiceDiscovery(listener)
        } catch (_: Exception) {
        }
    }

    fun connectAndPlay(
        device: CastDevice,
        mediaUrl: String,
        title: String,
        artist: String,
        artworkUrl: String
    ): Boolean {
        disconnect()
        return try {
            val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            val sslCtx = SSLContext.getInstance("TLS")
            sslCtx.init(null, trustAll, SecureRandom())
            val sslSocket = sslCtx.socketFactory.createSocket(device.host, device.port) as SSLSocket
            sslSocket.soTimeout = 10000
            sslSocket.startHandshake()
            socket = sslSocket
            outputStream = sslSocket.outputStream

            sendPacket("sender-0", "receiver-0", NS_CONNECTION, """{"type":"CONNECT"}""")
            sendPacket(
                "sender-0",
                "receiver-0",
                NS_RECEIVER,
                """{"type":"LAUNCH","appId":"$DEFAULT_MEDIA_RECEIVER_APP_ID","requestId":${requestId.getAndIncrement()}}"""
            )

            // Start read loop briefly to capture RECEIVER_STATUS transportId
            val input = sslSocket.inputStream
            val deadline = System.currentTimeMillis() + 6000
            while (transportId == null && System.currentTimeMillis() < deadline) {
                val msg = readPacket(input) ?: break
                handleIncoming(msg)
            }

            val tid = transportId ?: return false
            sendPacket("sender-0", tid, NS_CONNECTION, """{"type":"CONNECT"}""")
            loadMediaInternal(tid, mediaUrl, title, artist, artworkUrl)

            heartbeatFuture = executor.scheduleWithFixedDelay({
                try {
                    sendPacket("sender-0", "receiver-0", NS_HEARTBEAT, """{"type":"PING"}""")
                } catch (_: Exception) {
                }
            }, 5, 5, TimeUnit.SECONDS)

            // Keep listening asynchronously for mediaSessionId / PING
            Thread {
                try {
                    sslSocket.soTimeout = 0
                    while (!sslSocket.isClosed) {
                        val msg = readPacket(input) ?: break
                        handleIncoming(msg)
                    }
                } catch (_: Exception) {
                }
            }.start()

            true
        } catch (_: Exception) {
            disconnect()
            false
        }
    }

    fun loadMedia(mediaUrl: String, title: String, artist: String, artworkUrl: String): Boolean {
        val tid = transportId ?: return false
        return try {
            loadMediaInternal(tid, mediaUrl, title, artist, artworkUrl)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun loadMediaInternal(
        tid: String,
        mediaUrl: String,
        title: String,
        artist: String,
        artworkUrl: String
    ) {
        val metadata = JSONObject().apply {
            put("metadataType", 3) // MusicTrackMediaMetadata
            put("title", title)
            put("artist", artist)
            put("albumName", "Melotune")
            if (artworkUrl.isNotBlank()) {
                put("images", JSONArray().put(JSONObject().put("url", artworkUrl)))
            }
        }
        val media = JSONObject().apply {
            put("contentId", mediaUrl)
            put("streamType", "BUFFERED")
            put("contentType", "audio/mp4")
            put("metadata", metadata)
        }
        val payload = JSONObject().apply {
            put("type", "LOAD")
            put("requestId", requestId.getAndIncrement())
            put("autoplay", true)
            put("media", media)
        }
        sendPacket("sender-0", tid, NS_MEDIA, payload.toString())
    }

    fun play(): Boolean = sendMediaCommand("PLAY").also { if (it) { isMediaPlaying = true; lastStatusElapsedMs = android.os.SystemClock.elapsedRealtime() } }
    fun pause(): Boolean = sendMediaCommand("PAUSE").also { if (it) { lastReportedPositionMs = getEstimatedPositionMs(); isMediaPlaying = false; lastStatusElapsedMs = android.os.SystemClock.elapsedRealtime() } }
    fun seek(positionMs: Long): Boolean {
        val tid = transportId ?: return false
        val sid = mediaSessionId.takeIf { it > 0 } ?: return false
        val payload = JSONObject().apply {
            put("type", "SEEK")
            put("requestId", requestId.getAndIncrement())
            put("mediaSessionId", sid)
            put("currentTime", positionMs / 1000.0)
        }
        return try {
            sendPacket("sender-0", tid, NS_MEDIA, payload.toString())
            lastReportedPositionMs = positionMs
            lastStatusElapsedMs = android.os.SystemClock.elapsedRealtime()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun requestMediaStatus() {
        val tid = transportId ?: return
        val payload = JSONObject().apply {
            put("type", "GET_STATUS")
            put("requestId", requestId.getAndIncrement())
        }
        try {
            sendPacket("sender-0", tid, NS_MEDIA, payload.toString())
        } catch (_: Exception) {
        }
    }

    fun getEstimatedPositionMs(): Long {
        if (!isMediaPlaying || lastStatusElapsedMs <= 0L) return lastReportedPositionMs
        val delta = (android.os.SystemClock.elapsedRealtime() - lastStatusElapsedMs).coerceAtLeast(0L)
        val est = lastReportedPositionMs + delta
        return if (lastDurationMs > 0L) est.coerceIn(0L, lastDurationMs) else est
    }

    fun getDurationMs(): Long = lastDurationMs

    private fun sendMediaCommand(type: String): Boolean {
        val tid = transportId ?: return false
        val sid = mediaSessionId.takeIf { it > 0 } ?: return false
        val payload = JSONObject().apply {
            put("type", type)
            put("requestId", requestId.getAndIncrement())
            put("mediaSessionId", sid)
        }
        return try {
            sendPacket("sender-0", tid, NS_MEDIA, payload.toString())
            true
        } catch (_: Exception) {
            false
        }
    }

    fun disconnect() {
        heartbeatFuture?.cancel(true)
        heartbeatFuture = null
        try {
            val tid = transportId
            if (tid != null) {
                sendPacket("sender-0", tid, NS_CONNECTION, """{"type":"CLOSE"}""")
            }
            sendPacket("sender-0", "receiver-0", NS_CONNECTION, """{"type":"CLOSE"}""")
        } catch (_: Exception) {
        }
        transportId = null
        mediaSessionId = 0
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        socket = null
        outputStream = null
    }

    @Synchronized
    private fun sendPacket(src: String, dst: String, ns: String, payloadJson: String) {
        val out = outputStream ?: return
        val protoBytes = encodeCastMessage(src, dst, ns, payloadJson)
        val header = ByteBuffer.allocate(4).putInt(protoBytes.size).array()
        out.write(header)
        out.write(protoBytes)
        out.flush()
    }

    private fun readPacket(input: InputStream): CastWireMessage? {
        val dis = DataInputStream(input)
        val len = dis.readInt()
        if (len <= 0 || len > 1_048_576) return null
        val buf = ByteArray(len)
        dis.readFully(buf)
        return decodeCastMessage(buf)
    }

    private fun handleIncoming(msg: CastWireMessage) {
        if (msg.payloadUtf8.isBlank()) return
        try {
            val json = JSONObject(msg.payloadUtf8)
            when (json.optString("type")) {
                "PING" -> sendPacket("sender-0", msg.sourceId, NS_HEARTBEAT, """{"type":"PONG"}""")
                "RECEIVER_STATUS" -> {
                    val apps = json.optJSONObject("status")?.optJSONArray("applications")
                    if (apps != null && apps.length() > 0) {
                        val tid = apps.getJSONObject(0).optString("transportId")
                        if (tid.isNotBlank()) transportId = tid
                    }
                }
                "MEDIA_STATUS" -> {
                    val statuses = json.optJSONArray("status")
                    if (statuses != null && statuses.length() > 0) {
                        val st = statuses.getJSONObject(0)
                        val sid = st.optInt("mediaSessionId", 0)
                        if (sid > 0) mediaSessionId = sid
                        val playerState = st.optString("playerState", "")
                        val idleReason = st.optString("idleReason", "")
                        if (playerState.isNotBlank()) {
                            isMediaPlaying = (playerState == "PLAYING" || playerState == "BUFFERING")
                        }
                        if (st.has("currentTime")) {
                            lastReportedPositionMs = (st.optDouble("currentTime", 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                            lastStatusElapsedMs = android.os.SystemClock.elapsedRealtime()
                        }
                        val durSec = st.optJSONObject("media")?.optDouble("duration", -1.0) ?: -1.0
                        if (durSec > 0.0) {
                            lastDurationMs = (durSec * 1000.0).toLong()
                        }
                        onMediaStatusUpdated?.invoke(lastReportedPositionMs, lastDurationMs, isMediaPlaying)
                        if (playerState == "IDLE" && idleReason == "FINISHED") {
                            onTrackFinished?.invoke()
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }
}
