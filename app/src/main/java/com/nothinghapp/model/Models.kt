package com.nothinghapp.model

import java.util.UUID

enum class ProtocolType { VLESS, VMESS, TROJAN, SHADOWSOCKS, SOCKS5, HYSTERIA2 }

enum class RoutingMode(val label: String) {
    GLOBAL("GLOBAL PROXY"),
    BYPASS_LAN("BYPASS LAN"),
    BYPASS_RU("BYPASS RU + LAN")
}

enum class PingMode(val label: String) {
    REAL("REAL TLS"),
    TCP("TCPING"),
    HTTP("HTTPING")
}

data class ServerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val protocol: ProtocolType,
    val address: String,
    val port: Int,
    val uuidOrPass: String,
    val security: String = "none",
    val sni: String = "",
    val fingerprint: String = "chrome",
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "/",
    val flow: String = "",
    val network: String = "tcp",
    val path: String = "/",
    val hostHeader: String = "",
    val serviceName: String = "",
    val ssMethod: String = "2022-blake3-aes-128-gcm",
    val socksUser: String = "",
    val hy2Obfs: String = "",
    val hy2ObfsPassword: String = "",
    val allowInsecure: Boolean = false,
    val rawUri: String = "",
    val subId: String? = null,
    val pingMs: Int = -1
)

data class SubscriptionInfo(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireTimestamp: Long = 0L,
    val updateIntervalHours: Int = 12,
    val supportUrl: String = "",
    val lastUpdatedMs: Long = System.currentTimeMillis()
)

data class AppSettings(
    val routingMode: RoutingMode = RoutingMode.BYPASS_RU,
    val blockAds: Boolean = true,
    val enableFakeDns: Boolean = true,
    val enableSniffing: Boolean = true,
    val enableMux: Boolean = false,
    val muxConcurrency: Int = 8,
    val enableFragment: Boolean = false,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "10-20",
    val fragmentInterval: String = "10-20",
    val enableUdpNoise: Boolean = false,
    val allowLan: Boolean = false,
    val socksPort: Int = 10808,
    val httpPort: Int = 10809,
    val pingMode: PingMode = PingMode.REAL,
    val bypassAppsMode: Boolean = true,
    val selectedPackages: Set<String> = emptySet(),
    val excludedCidrs: String = "10.0.0.0/8,172.16.0.0/12,192.168.0.0/16"
)
