package com.harsh.shah.saavnmp3.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastProtocolTest {

    @Test
    fun castMessage_protobufEncodeDecode_roundTripsCorrectly() {
        val payload = """{"type":"LOAD","requestId":42,"autoplay":true}"""
        val encoded = ChromecastV2Controller.encodeCastMessage(
            sourceId = "sender-0",
            destinationId = "transport-123",
            namespace = "urn:x-cast:com.google.cast.media",
            payloadUtf8 = payload
        )
        val decoded = ChromecastV2Controller.decodeCastMessage(encoded)
        assertEquals("sender-0", decoded.sourceId)
        assertEquals("transport-123", decoded.destinationId)
        assertEquals("urn:x-cast:com.google.cast.media", decoded.namespace)
        assertEquals(payload, decoded.payloadUtf8)
    }

    @Test
    fun upnp_parseSsdpLocation_extractsLocationHeader() {
        val raw = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.42:49152/description.xml
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()
        assertEquals("http://192.168.1.42:49152/description.xml", UpnpDlnaController.parseSsdpLocation(raw))
    }

    @Test
    fun upnp_parseDeviceXml_extractsNameAndAvTransportControlUrl() {
        val xml = """
            <?xml version="1.0"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>Living Room Speaker</friendlyName>
                <modelName>Sonos One</modelName>
                <UDN>uuid:abc-123</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/MediaRenderer/AVTransport/Control</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()
        val dev = UpnpDlnaController.parseDeviceXml("http://192.168.1.50:1400/xml/device_description.xml", xml)
        assertNotNull(dev)
        assertEquals("Living Room Speaker", dev!!.name)
        assertEquals("Sonos One", dev.model)
        assertEquals(CastProtocolType.UPNP_DLNA, dev.type)
        assertEquals("http://192.168.1.50:1400/MediaRenderer/AVTransport/Control", dev.controlUrl)
    }

    @Test
    fun upnp_formatAndParseTimeAndBuildSoapEnvelope_workCorrectly() {
        assertEquals("01:02:03", UpnpDlnaController.formatUpnpTime(3723000L))
        assertEquals(3723000L, UpnpDlnaController.parseUpnpTime("01:02:03"))
        assertEquals(185000L, UpnpDlnaController.parseUpnpTime("00:03:05.500"))
        assertEquals(0L, UpnpDlnaController.parseUpnpTime(""))
        val envelope = UpnpDlnaController.buildSetAvTransportUriEnvelope(
            mediaUrl = "https://cdn.example.com/song.mp4?a=1&b=2",
            title = "Rock & Roll <Live>",
            artist = "A & B",
            artworkUrl = ""
        )
        assertTrue(envelope.contains("SetAVTransportURI"))
        assertTrue(envelope.contains("a=1&amp;b=2"))
        assertTrue(envelope.contains("Rock &amp;amp; Roll &amp;lt;Live&amp;gt;"))
    }
}
