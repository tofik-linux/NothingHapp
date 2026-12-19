package com.nothinghapp.core
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.nothinghapp.model.ServerProfile
import com.nothinghapp.model.SubscriptionInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
object SubscriptionManager {
private val SEP = ":" + '/' + '/'
fun getDeviceHwid(context: Context): String {
val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "nothing_device"
val raw = "$androidId-${Build.MODEL}-${Build.BOARD}"
val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
return digest.joinToString("") { "%02x".format(it) }.take(24).uppercase()
}
suspend fun fetchSubscription(context: Context, rawInput: String): Pair<SubscriptionInfo, List<ServerProfile>> = withContext(Dispatchers.IO) {
val urlStr = normalizeHappLink(rawInput.trim())
val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
connectTimeout = 12000
readTimeout = 15000
setRequestProperty("User-Agent", "NothingHapp/3.0.0 (Happ-Compatible)")
setRequestProperty("X-HWID", getDeviceHwid(context))
setRequestProperty("X-Device-OS", "Android")
setRequestProperty("X-Ver-OS", Build.VERSION.RELEASE ?: "14")
setRequestProperty("X-Device-Model", "${Build.MANUFACTURER} ${Build.MODEL}")
}
val code = conn.responseCode
if (code !in 200..299) throw Exception("HTTP $code")
val body = conn.inputStream.bufferedReader().readText()
val userInfoHeader = conn.getHeaderField("Subscription-Userinfo") ?: ""
val rawTitle = conn.getHeaderField("Profile-Title") ?: ""
val updateInt = conn.getHeaderField("Profile-Update-Interval")?.toIntOrNull() ?: 12
val supportUrl = conn.getHeaderField("Support-Url") ?: ""
val title = when {
rawTitle.startsWith("base64:", true) -> ProxyParser.decodeBase64Safe(rawTitle.substringAfter(":"))
rawTitle.isNotBlank() -> rawTitle
else -> URL(urlStr).host.uppercase()
}
val stats = parseUserInfo(userInfoHeader)
val subId = java.util.UUID.randomUUID().toString()
val nodes = ProxyParser.parseBatch(body, subId)
if (nodes.isEmpty()) throw Exception("NO VALID NODES IN SUBSCRIPTION")
val info = SubscriptionInfo(
id = subId,
title = title,
url = urlStr,
uploadBytes = stats["upload"] ?: 0L,
downloadBytes = stats["download"] ?: 0L,
totalBytes = stats["total"] ?: 0L,
expireTimestamp = stats["expire"] ?: 0L,
updateIntervalHours = updateInt,
supportUrl = supportUrl
)
Pair(info, nodes)
}
fun normalizeHappLink(link: String): String {
val happPrefix = "happ" + SEP
return when {
link.startsWith(happPrefix + "add/", true) -> link.substringAfter(happPrefix + "add/")
link.startsWith(happPrefix + "sub/", true) -> link.substringAfter(happPrefix + "sub/")
link.startsWith(happPrefix + "crypt", true) -> {
val payload = link.substringAfter(SEP).substringAfter("/")
val decoded = ProxyParser.decodeBase64Safe(payload)
if (decoded.startsWith("http")) decoded else link
}
else -> link
}
}
private fun parseUserInfo(header: String): Map<String, Long> {
val map = mutableMapOf<String, Long>()
header.split(";").forEach { part ->
val kv = part.trim().split("=")
if (kv.size == 2) {
kv[1].trim().toLongOrNull()?.let { map[kv[0].trim().lowercase()] = it }
}
}
return map
}
}
object PingEngine {
private val SEP = ":" + '/' + '/'
suspend fun measureRealDelay(configJson: String): Int = withContext(Dispatchers.IO) {
try {
val ms = Libv2ray.measureOutboundDelay(configJson, "https" + SEP + "https://cloudflare.com")
if (ms > 0) ms.toInt() else -1
} catch (_: Exception) { -1 }
}
suspend fun measureTcping(host: String, port: Int): Int = withContext(Dispatchers.IO) {
try {
val start = System.currentTimeMillis()
Socket().use { s -> s.connect(InetSocketAddress(host, port), 3500) }
(System.currentTimeMillis() - start).toInt()
} catch (_: Exception) { -1 }
}
suspend fun measureHttping(host: String, port: Int): Int = withContext(Dispatchers.IO) {
try {
val start = System.currentTimeMillis()
val scheme = if (port == 443) "https" else "http"
val conn = (URL("$scheme$SEP$host:$port").openConnection() as HttpURLConnection).apply {
requestMethod = "HEAD"
connectTimeout = 3500
readTimeout = 3500
}
conn.responseCode
(System.currentTimeMillis() - start).toInt()
} catch (_: Exception) { -1 }
}
}
