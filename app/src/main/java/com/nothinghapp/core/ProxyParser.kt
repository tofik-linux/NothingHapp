package com.nothinghapp.core

import android.util.Base64
import com.google.gson.JsonParser
import com.nothinghapp.model.ProtocolType
import com.nothinghapp.model.ServerProfile
import java.net.URI
import java.net.URLDecoder

object ProxyParser {
    private val SEP = ":" + '/' + '/'

    fun parseBatch(rawText: String, subId: String? = null): List<ServerProfile> {
        val cleaned = rawText.trim()
        val lines = if (!cleaned.contains(SEP)) {
            decodeBase64Safe(cleaned).lines()
        } else {
            cleaned.lines()
        }
        return lines.mapNotNull { parseSingle(it.trim(), subId) }
    }

    fun parseSingle(rawLine: String, subId: String? = null): ServerProfile? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null
        return try {
            when {
                line.startsWith("vless" + SEP, true) -> parseVless(line, subId)
                line.startsWith("vmess" + SEP, true) -> parseVmess(line, subId)
                line.startsWith("trojan" + SEP, true) -> parseTrojan(line, subId)
                line.startsWith("ss" + SEP, true) -> parseShadowsocks(line, subId)
                line.startsWith("socks" + SEP, true) || line.startsWith("socks5" + SEP, true) -> parseSocks(line, subId)
                line.startsWith("hy2" + SEP, true) || line.startsWith("hysteria2" + SEP, true) -> parseHysteria2(line, subId)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseVless(raw: String, subId: String?): ServerProfile {
        val uri = URI(raw)
        val q = parseQuery(uri.rawQuery)
        val remark = decodeUrl(uri.fragment ?: "${uri.host}:${uri.port}")
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.VLESS,
            address = uri.host,
            port = if (uri.port > 0) uri.port else 443,
            uuidOrPass = uri.userInfo ?: "",
            security = q["security"] ?: "none",
            sni = q["sni"] ?: q["peer"] ?: uri.host,
            fingerprint = q["fp"] ?: "chrome",
            publicKey = q["pbk"] ?: "",
            shortId = q["sid"] ?: "",
            spiderX = decodeUrl(q["spx"] ?: "/"),
            flow = q["flow"] ?: "",
            network = q["type"] ?: "tcp",
            path = decodeUrl(q["path"] ?: "/"),
            hostHeader = q["host"] ?: "",
            serviceName = q["serviceName"] ?: q["path"] ?: "",
            allowInsecure = (q["allowInsecure"] == "1" || q["insecure"] == "1"),
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseVmess(raw: String, subId: String?): ServerProfile {
        val b64 = raw.substringAfter(SEP)
        val jsonStr = decodeBase64Safe(b64)
        val obj = JsonParser.parseString(jsonStr).asJsonObject
        val remark = obj.get("ps")?.asString ?: obj.get("add")?.asString ?: "VMess Node"
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.VMESS,
            address = obj.get("add").asString,
            port = obj.get("port").asInt,
            uuidOrPass = obj.get("id").asString,
            security = obj.get("tls")?.asString?.ifEmpty { "none" } ?: "none",
            sni = obj.get("sni")?.asString?.ifEmpty { obj.get("host")?.asString ?: "" } ?: "",
            fingerprint = obj.get("fp")?.asString ?: "chrome",
            network = obj.get("net")?.asString ?: "tcp",
            path = obj.get("path")?.asString ?: "/",
            hostHeader = obj.get("host")?.asString ?: "",
            serviceName = obj.get("path")?.asString ?: "",
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseTrojan(raw: String, subId: String?): ServerProfile {
        val uri = URI(raw)
        val q = parseQuery(uri.rawQuery)
        val remark = decodeUrl(uri.fragment ?: "${uri.host}:${uri.port}")
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.TROJAN,
            address = uri.host,
            port = if (uri.port > 0) uri.port else 443,
            uuidOrPass = uri.userInfo ?: "",
            security = q["security"] ?: "tls",
            sni = q["sni"] ?: q["peer"] ?: uri.host,
            fingerprint = q["fp"] ?: "chrome",
            network = q["type"] ?: "tcp",
            path = decodeUrl(q["path"] ?: "/"),
            hostHeader = q["host"] ?: "",
            serviceName = q["serviceName"] ?: "",
            allowInsecure = (q["allowInsecure"] == "1" || q["insecure"] == "1"),
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseShadowsocks(raw: String, subId: String?): ServerProfile {
        val withoutScheme = raw.substringAfter(SEP)
        val remark = if ("#" in withoutScheme) decodeUrl(withoutScheme.substringAfterLast("#")) else "Shadowsocks"
        val mainPart = withoutScheme.substringBefore("#").substringBefore("?")
        val method: String
        val password: String
        val host: String
        val port: Int
        if ("@" in mainPart) {
            val userPart = mainPart.substringBefore("@")
            val hostPort = mainPart.substringAfter("@")
            val decodedUser = if (":" in userPart) userPart else decodeBase64Safe(userPart)
            method = decodedUser.substringBefore(":")
            password = decodedUser.substringAfter(":")
            host = hostPort.substringBeforeLast(":")
            port = hostPort.substringAfterLast(":").toInt()
        } else {
            val decoded = decodeBase64Safe(mainPart)
            method = decoded.substringBefore(":")
            val rest = decoded.substringAfter(":")
            password = rest.substringBeforeLast("@")
            val hp = rest.substringAfterLast("@")
            host = hp.substringBeforeLast(":")
            port = hp.substringAfterLast(":").toInt()
        }
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.SHADOWSOCKS,
            address = host,
            port = port,
            uuidOrPass = password,
            ssMethod = method,
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseSocks(raw: String, subId: String?): ServerProfile {
        val normalized = if (raw.startsWith("socks" + SEP, true)) "socks5" + SEP + raw.substringAfter(SEP) else raw
        val uri = URI(normalized)
        val remark = decodeUrl(uri.fragment ?: "SOCKS5 ${uri.host}")
        val userInfo = uri.userInfo ?: ""
        val decodedAuth = if (userInfo.isNotEmpty() && ":" !in userInfo) decodeBase64Safe(userInfo) else userInfo
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.SOCKS5,
            address = uri.host,
            port = if (uri.port > 0) uri.port else 1080,
            uuidOrPass = decodedAuth.substringAfter(":", ""),
            socksUser = decodedAuth.substringBefore(":", ""),
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseHysteria2(raw: String, subId: String?): ServerProfile {
        val normalized = if (raw.startsWith("hy2" + SEP, true)) "hysteria2" + SEP + raw.substringAfter(SEP) else raw
        val uri = URI(normalized)
        val q = parseQuery(uri.rawQuery)
        val remark = decodeUrl(uri.fragment ?: "HY2 ${uri.host}")
        return ServerProfile(
            name = remark,
            protocol = ProtocolType.HYSTERIA2,
            address = uri.host,
            port = if (uri.port > 0) uri.port else 443,
            uuidOrPass = uri.userInfo ?: "",
            security = "tls",
            sni = q["sni"] ?: uri.host,
            hy2Obfs = q["obfs"] ?: "",
            hy2ObfsPassword = q["obfs-password"] ?: "",
            allowInsecure = (q["insecure"] == "1" || q["allowInsecure"] == "1"),
            rawUri = raw,
            subId = subId
        )
    }

    private fun parseQuery(query: String?): Map<String, String> {
        if (query.isNullOrBlank()) return emptyMap()
        return query.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) pair.substring(0, idx) to pair.substring(idx + 1) else null
        }.toMap()
    }

    private fun decodeUrl(v: String): String = try {
        URLDecoder.decode(v, "UTF-8")
    } catch (_: Exception) { v }

    fun decodeBase64Safe(input: String): String {
        val clean = input.trim().replace("-", "+").replace("_", "/")
        val padded = when (clean.length % 4) {
            2 -> clean + "=="
            3 -> clean + "="
            else -> clean
        }
        return String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
    }

    fun defaults(): List<ServerProfile> = listOf(
        ServerProfile(
            name = "FRANKFURT // REALITY-01",
            protocol = ProtocolType.VLESS,
            address = "de-fra.example.net",
            port = 443,
            uuidOrPass = "00000000-0000-0000-0000-000000000000",
            security = "reality",
            sni = "microsoft.com",
            fingerprint = "chrome",
            publicKey = "demo_public_key_placeholder",
            shortId = "a1b2",
flow = "xtls-rprx-vision",
pingMs = 34
)
)
}
