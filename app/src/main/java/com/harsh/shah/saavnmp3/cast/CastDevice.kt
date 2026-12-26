package com.harsh.shah.saavnmp3.cast

enum class CastProtocolType {
    CHROMECAST,
    UPNP_DLNA
}

data class CastDevice(
    val id: String,
    val name: String,
    val model: String,
    val type: CastProtocolType,
    val host: String,
    val port: Int = 0,
    val controlUrl: String = ""
)
