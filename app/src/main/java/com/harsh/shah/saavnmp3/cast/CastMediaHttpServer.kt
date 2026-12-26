package com.harsh.shah.saavnmp3.cast

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.LinkProperties
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight single-file HTTP/1.1 range server for streaming local/offline
 * downloaded audio files to Chromecast and UPnP/DLNA devices on the LAN.
 */
object CastMediaHttpServer {

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newCachedThreadPool()

    @Volatile
    private var currentFile: File? = null

    @Volatile
    private var currentMimeType: String = "audio/mp4"

    @Volatile
    private var currentWatermarkArtBytes: ByteArray? = null

    private fun ensureServerStarted(): Int? {
        if (!running.get()) {
            try {
                val ss = ServerSocket(0)
                ss.reuseAddress = true
                serverSocket = ss
                running.set(true)
                executor.execute { acceptLoop(ss) }
            } catch (_: Exception) {
                return null
            }
        }
        return serverSocket?.localPort
    }

    fun startAndServe(context: Context, file: File): String? {
        if (!file.exists() || !file.canRead()) return null
        currentFile = file
        currentMimeType = guessMimeType(file.name)
        val port = ensureServerStarted() ?: return null
        val ip = findLanIpv4(context) ?: return null
        return "http://$ip:$port/track"
    }

    fun prepareWatermarkedArtwork(context: Context, sourceUrl: String?): String? {
        if (sourceUrl.isNullOrBlank()) return null
        val port = ensureServerStarted() ?: return null
        val ip = findLanIpv4(context) ?: return null
        return try {
            val conn = URL(sourceUrl).openConnection().apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            val bmp = conn.getInputStream().use { BitmapFactory.decodeStream(it) } ?: return null
            val mutable = bmp.copy(Bitmap.Config.ARGB_8888, true)
            bmp.recycle()
            val canvas = Canvas(mutable)
            val w = mutable.width.toFloat()
            val h = mutable.height.toFloat()
            val textSize = (w * 0.048f).coerceIn(16f, 44f)
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                this.textSize = textSize
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val label = "Melotune"
            val textW = textPaint.measureText(label)
            val fm = textPaint.fontMetrics
            val textH = fm.descent - fm.ascent
            val padX = textSize * 0.7f
            val padY = textSize * 0.35f
            val margin = (w * 0.04f).coerceAtLeast(12f)
            val box = RectF(
                w - margin - textW - padX * 2,
                h - margin - textH - padY * 2,
                w - margin,
                h - margin
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(180, 11, 14, 20)
            }
            canvas.drawRoundRect(box, textH * 0.6f, textH * 0.6f, bgPaint)
            canvas.drawText(label, box.left + padX, box.top + padY - fm.ascent, textPaint)

            val baos = ByteArrayOutputStream()
            mutable.compress(Bitmap.CompressFormat.JPEG, 90, baos)
            mutable.recycle()
            currentWatermarkArtBytes = baos.toByteArray()
            "http://$ip:$port/art?ts=${System.currentTimeMillis()}"
        } catch (_: Exception) {
            null
        }
    }

    fun stop() {
        running.set(false)
        currentFile = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get() && !ss.isClosed) {
            try {
                val client = ss.accept()
                executor.execute { handleClient(client) }
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            try {
                sock.soTimeout = 15000
                val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val isHead = requestLine.startsWith("HEAD ", ignoreCase = true)
                val path = requestLine.split(" ").getOrNull(1).orEmpty()
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(":").trim()
                    }
                }

                val out: OutputStream = sock.getOutputStream()
                if (path.startsWith("/art")) {
                    val art = currentWatermarkArtBytes
                    if (art == null) {
                        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    } else {
                        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${art.size}\r\nAccess-Control-Allow-Origin: *\r\nConnection: close\r\n\r\n"
                        out.write(hdr.toByteArray())
                        if (!isHead) out.write(art)
                    }
                    out.flush()
                    return
                }

                val file = currentFile
                if (file == null || !file.exists()) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }

                val totalLen = file.length()
                var start = 0L
                var end = (totalLen - 1).coerceAtLeast(0L)
                var isPartial = false

                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    val spec = rangeHeader.removePrefix("bytes=").substringBefore(",")
                    val parts = spec.split("-")
                    val s = parts.getOrNull(0)?.toLongOrNull()
                    val e = parts.getOrNull(1)?.toLongOrNull()
                    if (s != null) {
                        start = s.coerceIn(0L, totalLen - 1)
                        end = e?.coerceIn(start, totalLen - 1) ?: (totalLen - 1)
                        isPartial = true
                    }
                }

                val contentLen = (end - start + 1).coerceAtLeast(0L)
                val headers = buildString {
                    append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $currentMimeType\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $contentLen\r\n")
                    if (isPartial) {
                        append("Content-Range: bytes $start-$end/$totalLen\r\n")
                    }
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(headers.toByteArray())

                if (!isHead && contentLen > 0) {
                    BufferedInputStream(FileInputStream(file)).use { fis ->
                        var remainingSkip = start
                        while (remainingSkip > 0) {
                            val skipped = fis.skip(remainingSkip)
                            if (skipped <= 0) break
                            remainingSkip -= skipped
                        }
                        val buf = ByteArray(16384)
                        var remaining = contentLen
                        while (remaining > 0) {
                            val read = fis.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            remaining -= read
                        }
                    }
                }
                out.flush()
            } catch (_: Exception) {
            }
        }
    }

    private fun guessMimeType(name: String): String {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".flac") -> "audio/flac"
            lower.endsWith(".ogg") || lower.endsWith(".opus") -> "audio/ogg"
            lower.endsWith(".wav") -> "audio/wav"
            else -> "audio/mp4"
        }
    }

    fun findLanIpv4(context: Context): String? {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val props: LinkProperties? = cm?.getLinkProperties(network)
            props?.linkAddresses?.forEach { la ->
                val addr = la.address
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    return addr.hostAddress
                }
            }
        } catch (_: Exception) {
        }
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
        } catch (_: Exception) {
        }
        return null
    }
}
