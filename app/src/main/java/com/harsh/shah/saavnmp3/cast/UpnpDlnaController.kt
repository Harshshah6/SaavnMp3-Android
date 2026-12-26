package com.harsh.shah.saavnmp3.cast

import android.content.Context
import android.net.wifi.WifiManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Pure-Kotlin FOSS UPnP / DLNA MediaRenderer discovery (SSDP) and AVTransport:1 SOAP controller.
 */
object UpnpDlnaController {

    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val AV_TRANSPORT_SERVICE = "urn:schemas-upnp-org:service:AVTransport:1"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun discover(context: Context, timeoutMs: Int = 2800): List<CastDevice> {
        val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = try {
            wifiMgr?.createMulticastLock("melotune_upnp_ssdp")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        } catch (_: Exception) {
            null
        }

        val locations = linkedSetOf<String>()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                soTimeout = 700
                broadcast = true
            }
            val group = InetAddress.getByName(SSDP_ADDRESS)
            val targets = listOf(
                "urn:schemas-upnp-org:device:MediaRenderer:1",
                AV_TRANSPORT_SERVICE
            )
            for (st in targets) {
                val query = buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 2\r\n")
                    append("ST: $st\r\n\r\n")
                }.toByteArray()
                val packet = DatagramPacket(query, query.size, group, SSDP_PORT)
                socket.send(packet)
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                try {
                    val respPacket = DatagramPacket(buf, buf.size)
                    socket.receive(respPacket)
                    val msg = String(respPacket.data, 0, respPacket.length)
                    parseSsdpLocation(msg)?.let { locations.add(it) }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (lock?.isHeld == true) lock.release()
            } catch (_: Exception) {
            }
        }

        val devices = mutableListOf<CastDevice>()
        val seenIds = hashSetOf<String>()
        for (loc in locations) {
            fetchDeviceDescription(loc)?.let { dev ->
                if (seenIds.add(dev.id)) devices.add(dev)
            }
        }
        return devices
    }

    internal fun parseSsdpLocation(ssdpResponse: String): String? {
        for (line in ssdpResponse.lines()) {
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                if (key == "location") {
                    return line.substring(idx + 1).trim().takeIf { it.startsWith("http") }
                }
            }
        }
        return null
    }

    private fun fetchDeviceDescription(locationUrl: String): CastDevice? {
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            val xml = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string() ?: return null
            }
            parseDeviceXml(locationUrl, xml)
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseDeviceXml(locationUrl: String, xml: String): CastDevice? {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(InputSource(StringReader(xml)))

        fun firstTagText(tag: String): String {
            val nodes = doc.getElementsByTagName(tag)
            for (i in 0 until nodes.length) {
                val txt = nodes.item(i)?.textContent?.trim().orEmpty()
                if (txt.isNotEmpty()) return txt
            }
            return ""
        }

        val friendlyName = firstTagText("friendlyName")
        val modelName = firstTagText("modelName")
        val udn = firstTagText("UDN")
        var avTransportControlUrl = ""

        val services = doc.getElementsByTagName("service")
        for (i in 0 until services.length) {
            val elem = services.item(i) as? org.w3c.dom.Element ?: continue
            val st = elem.getElementsByTagName("serviceType").item(0)?.textContent?.trim().orEmpty()
            val cu = elem.getElementsByTagName("controlURL").item(0)?.textContent?.trim().orEmpty()
            if (st.contains("AVTransport", ignoreCase = true) && cu.isNotEmpty()) {
                avTransportControlUrl = cu
                break
            }
        }

        if (avTransportControlUrl.isEmpty()) return null
        val uri = URI.create(locationUrl)
        val resolvedControl = uri.resolve(avTransportControlUrl).toString()
        val id = udn.ifBlank { resolvedControl }
        return CastDevice(
            id = id,
            name = friendlyName.ifBlank { uri.host ?: "UPnP Renderer" },
            model = modelName.ifBlank { "UPnP / DLNA" },
            type = CastProtocolType.UPNP_DLNA,
            host = uri.host.orEmpty(),
            port = if (uri.port > 0) uri.port else 80,
            controlUrl = resolvedControl
        )
    }

    fun playMedia(
        controlUrl: String,
        mediaUrl: String,
        title: String,
        artist: String,
        artworkUrl: String
    ): Boolean {
        val setBody = buildSetAvTransportUriEnvelope(mediaUrl, title, artist, artworkUrl)
        if (!sendSoapAction(controlUrl, "SetAVTransportURI", setBody)) return false
        return play(controlUrl)
    }

    fun play(controlUrl: String): Boolean {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Play xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                  <Speed>1</Speed>
                </u:Play>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return sendSoapAction(controlUrl, "Play", body)
    }

    fun pause(controlUrl: String): Boolean {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Pause xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                </u:Pause>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return sendSoapAction(controlUrl, "Pause", body)
    }

    fun stop(controlUrl: String): Boolean {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Stop xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                </u:Stop>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return sendSoapAction(controlUrl, "Stop", body)
    }

    fun seek(controlUrl: String, positionMs: Long): Boolean {
        val target = formatUpnpTime(positionMs)
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:Seek xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                  <Unit>REL_TIME</Unit>
                  <Target>$target</Target>
                </u:Seek>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return sendSoapAction(controlUrl, "Seek", body)
    }

    internal fun buildSetAvTransportUriEnvelope(
        mediaUrl: String,
        title: String,
        artist: String,
        artworkUrl: String
    ): String {
        val didl = buildString {
            append("""<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" """)
            append("""xmlns:dc="http://purl.org/dc/elements/1.1/" """)
            append("""xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/">""")
            append("""<item id="0" parentID="-1" restricted="1">""")
            append("<dc:title>${escapeXml(title)}</dc:title>")
            append("<upnp:artist>${escapeXml(artist)}</upnp:artist>")
            if (artworkUrl.isNotBlank()) {
                append("<upnp:albumArtURI>${escapeXml(artworkUrl)}</upnp:albumArtURI>")
            }
            append("<upnp:class>object.item.audioItem.musicTrack</upnp:class>")
            append("""<res protocolInfo="http-get:*:audio/mp4:*">${escapeXml(mediaUrl)}</res>""")
            append("</item></DIDL-Lite>")
        }
        return """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:SetAVTransportURI xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                  <CurrentURI>${escapeXml(mediaUrl)}</CurrentURI>
                  <CurrentURIMetaData>${escapeXml(didl)}</CurrentURIMetaData>
                </u:SetAVTransportURI>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
    }

    private fun sendSoapAction(controlUrl: String, action: String, envelopeXml: String): Boolean {
        return try {
            val req = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"$AV_TRANSPORT_SERVICE#$action\"")
                .post(envelopeXml.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    internal fun formatUpnpTime(positionMs: Long): String {
        val totalSec = (positionMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }

    internal fun parseUpnpTime(timeStr: String?): Long {
        if (timeStr.isNullOrBlank()) return 0L
        val parts = timeStr.trim().substringBefore('.').split(":")
        if (parts.size != 3) return 0L
        val h = parts[0].toLongOrNull() ?: return 0L
        val m = parts[1].toLongOrNull() ?: return 0L
        val s = parts[2].toLongOrNull() ?: return 0L
        return ((h * 3600L) + (m * 60L) + s).coerceAtLeast(0L) * 1000L
    }

    data class PositionInfo(val relTimeMs: Long, val trackDurationMs: Long)

    fun getPositionInfo(controlUrl: String): PositionInfo? {
        val body = """
            <?xml version="1.0" encoding="utf-8"?>
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/">
              <s:Body>
                <u:GetPositionInfo xmlns:u="$AV_TRANSPORT_SERVICE">
                  <InstanceID>0</InstanceID>
                </u:GetPositionInfo>
              </s:Body>
            </s:Envelope>
        """.trimIndent()
        return try {
            val req = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"$AV_TRANSPORT_SERVICE#GetPositionInfo\"")
                .post(body.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            val xml = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string() ?: return null
            }
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
            }.newDocumentBuilder().parse(InputSource(StringReader(xml)))
            val rel = doc.getElementsByTagName("RelTime").item(0)?.textContent
            val dur = doc.getElementsByTagName("TrackDuration").item(0)?.textContent
            PositionInfo(parseUpnpTime(rel), parseUpnpTime(dur))
        } catch (_: Exception) {
            null
        }
    }

    internal fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
