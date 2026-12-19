package com.nothinghapp
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nothinghapp.core.*
import com.nothinghapp.model.*
import com.nothinghapp.ui.theme.*
import com.nothinghapp.vpn.HappVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
class MainActivity : ComponentActivity() {
private var incomingUri by mutableStateOf<String?>(null)
override fun onCreate(savedInstanceState: Bundle?) {
super.onCreate(savedInstanceState)
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            android.util.Log.e("NothingHappCrash", "FATAL", throwable)
        }
incomingUri = intent?.dataString
setContent {
var isDark by remember { mutableStateOf(true) }
val colors = if (isDark) DarkNothingColors else LightNothingColors
CompositionLocalProvider(LocalNothingColors provides colors) {
NothingHappRoot(
isDark = isDark,
onToggleTheme = { isDark = !isDark },
incomingUri = incomingUri,
onConsumeUri = { incomingUri = null }
)
}
}
}
override fun onNewIntent(intent: Intent) {
super.onNewIntent(intent)
incomingUri = intent.dataString
}
}
enum class MainTab(val title: String) {
NODES("NODES"),
SUBS("SUBS"),
ROUTING("ROUTING"),
APPS("APPS")
}
@Composable
fun NothingHappRoot(
isDark: Boolean,
onToggleTheme: () -> Unit,
incomingUri: String?,
onConsumeUri: () -> Unit
) {
val colors = LocalNothingColors.current
val context = LocalContext.current
val clipboard = LocalClipboardManager.current
val scope = rememberCoroutineScope()
val isConnected by HappVpnService.isConnected.collectAsState()
val trafficStats by HappVpnService.trafficStats.collectAsState()
val lastError by HappVpnService.lastError.collectAsState()
var currentTab by remember { mutableStateOf(MainTab.NODES) }
var profiles by remember { mutableStateOf(AppStorage.loadProfiles(context)) }
var subscriptions by remember { mutableStateOf(AppStorage.loadSubscriptions(context)) }
var settings by remember { mutableStateOf(AppStorage.loadSettings(context)) }
var selectedProfile by remember { mutableStateOf(profiles.first()) }
var inlineStatus by remember { mutableStateOf("[READY // XRAY-CORE v26]") }
var isTestingPing by remember { mutableStateOf(false) }
LaunchedEffect(lastError) {
if (!lastError.isNullOrBlank()) {
inlineStatus = "[ERROR: ${lastError!!.uppercase()}]"
}
}
fun importFromText(raw: String) {
val text = raw.trim()
val sep = ":" + '/' + '/'
if (text.isEmpty()) {
inlineStatus = "[ERROR: CLIPBOARD IS EMPTY]"
return
}
if (text.startsWith("http" + sep, true) || text.startsWith("https" + sep, true) || text.startsWith("happ" + sep, true)) {
inlineStatus = "[FETCHING SUBSCRIPTION...]"
scope.launch {
try {
val (subInfo, newNodes) = SubscriptionManager.fetchSubscription(context, text)
subscriptions = listOf(subInfo) + subscriptions
profiles = newNodes + profiles
selectedProfile = newNodes.first()
AppStorage.saveSubscriptions(context, subscriptions)
AppStorage.saveProfiles(context, profiles)
inlineStatus = "[SUB ADDED: ${newNodes.size} NODES]"
} catch (e: Exception) {
inlineStatus = "[ERROR: ${e.message?.uppercase() ?: "SUB FAILED"}]"
}
}
} else {
val parsed = ProxyParser.parseBatch(text)
if (parsed.isNotEmpty()) {
profiles = parsed + profiles
selectedProfile = parsed.first()
AppStorage.saveProfiles(context, profiles)
inlineStatus = "[IMPORTED ${parsed.size} NODE(S)]"
} else {
inlineStatus = "[ERROR: UNSUPPORTED URI]"
}
}
}
LaunchedEffect(incomingUri) {
if (!incomingUri.isNullOrBlank()) {
importFromText(incomingUri)
onConsumeUri()
}
}
val vpnPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
if (res.resultCode == -1) {
val cfg = XrayConfigBuilder.build(selectedProfile, settings)
context.startForegroundService(Intent(context, HappVpnService::class.java).apply {
action = HappVpnService.ACTION_START
putExtra(HappVpnService.EXTRA_CONFIG_JSON, cfg)
})
inlineStatus = "[TUNNEL ENGAGED]"
} else {
inlineStatus = "[ERROR: VPN PERMISSION DENIED]"
}
}
fun toggleVpn() {
if (isConnected) {
context.startService(Intent(context, HappVpnService::class.java).apply { action = HappVpnService.ACTION_STOP })
inlineStatus = "[TUNNEL TERMINATED]"
} else {
val prep = VpnService.prepare(context)
if (prep != null) {
vpnPermissionLauncher.launch(prep)
} else {
val cfg = XrayConfigBuilder.build(selectedProfile, settings)
context.startForegroundService(Intent(context, HappVpnService::class.java).apply {
action = HappVpnService.ACTION_START
putExtra(HappVpnService.EXTRA_CONFIG_JSON, cfg)
})
inlineStatus = "[TUNNEL ENGAGED]"
}
}
}
fun pingAllNodes() {
if (isTestingPing) return
isTestingPing = true
inlineStatus = "[TESTING LATENCY (${settings.pingMode.label})...]"
scope.launch {
val updated = profiles.map { node ->
val ms = when (settings.pingMode) {
PingMode.REAL -> PingEngine.measureRealDelay(XrayConfigBuilder.build(node, settings))
PingMode.TCP -> PingEngine.measureTcping(node.address, node.port)
PingMode.HTTP -> PingEngine.measureHttping(node.address, node.port)
}
node.copy(pingMs = ms)
}
profiles = updated
selectedProfile = updated.find { it.id == selectedProfile.id } ?: updated.first()
AppStorage.saveProfiles(context, updated)
isTestingPing = false
inlineStatus = "[LATENCY CHECK COMPLETE]"
}
}
Column(
modifier = Modifier
.fillMaxSize()
.background(colors.background)
.padding(horizontal = 20.dp, vertical = 16.dp)
) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
Image(
                    painter = painterResource(id = if (isDark) R.drawable.avatar_dark else R.drawable.avatar_light),
                    contentDescription = "NothingHapp Avatar",
                    modifier = Modifier
                        .size(44.dp)
                        .border(1.dp, colors.border, RoundedCornerShape(4.dp))
                )
                Column {
Text(text = "NOTHINGHAPP // 3.0", style = NothingType.LabelMono, color = colors.textDisplay)
Text(text = "HWID: ${SubscriptionManager.getDeviceHwid(context).take(12)}", style = NothingType.LabelMono, color = colors.textDisabled)
}
}
Text(
text = if (isDark) "[MODE: DARK]" else "[MODE: LIGHT]",
style = NothingType.LabelMono,
color = colors.textPrimary,
modifier = Modifier
.border(1.dp, colors.border, RoundedCornerShape(4.dp))
.clickable { onToggleTheme() }
.padding(horizontal = 8.dp, vertical = 6.dp)
)
}
Spacer(modifier = Modifier.height(NothingSpacing.Wide))
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.Bottom
) {
Column {
Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
Box(
modifier = Modifier
.size(12.dp)
.clip(CircleShape)
.background(if (isConnected) colors.accentRed else colors.textDisabled)
)
Text(
text = if (isConnected) "ACTIVE" else "OFFLINE",
style = NothingType.DisplayHero,
color = colors.textDisplay
)
}
Spacer(modifier = Modifier.height(4.dp))
Text(
text = "${selectedProfile.name} (${selectedProfile.protocol})",
style = NothingType.BodyPrimary,
color = colors.textPrimary
)
}
if (isConnected) {
Column(horizontalAlignment = Alignment.End) {
Text(text = "↓ ${formatRate(trafficStats.speedRx)}", style = NothingType.LabelMono, color = colors.statusGreen)
Text(text = "↑ ${formatRate(trafficStats.speedTx)}", style = NothingType.LabelMono, color = colors.textSecondary)
Text(text = "TOT ${formatBytes(trafficStats.totalRx + trafficStats.totalTx)}", style = NothingType.LabelMono, color = colors.textDisabled)
}
}
}
Spacer(modifier = Modifier.height(NothingSpacing.Medium))
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
Box(
modifier = Modifier
.weight(1f)
.height(46.dp)
.clip(CircleShape)
.background(if (isConnected) colors.accentRed else colors.textDisplay)
.clickable { toggleVpn() },
contentAlignment = Alignment.Center
) {
Text(
text = if (isConnected) "TERMINATE" else "ENGAGE TUNNEL",
style = NothingType.LabelMono,
color = if (isConnected) colors.textDisplay else colors.background
)
}
Box(
modifier = Modifier
.height(46.dp)
.clip(RoundedCornerShape(6.dp))
.border(1.dp, colors.border, RoundedCornerShape(6.dp))
.clickable { importFromText(clipboard.getText()?.text.orEmpty()) }
.padding(horizontal = 14.dp),
contentAlignment = Alignment.Center
) {
Text(text = "+ CLIPBOARD", style = NothingType.LabelMono, color = colors.textPrimary)
}
}
Spacer(modifier = Modifier.height(10.dp))
Text(
text = inlineStatus,
style = NothingType.LabelMono,
color = if (inlineStatus.startsWith("[ERROR")) colors.accentRed else colors.statusGreen
)
Spacer(modifier = Modifier.height(NothingSpacing.Medium))
Row(
modifier = Modifier
.fillMaxWidth()
.border(1.dp, colors.border, RoundedCornerShape(6.dp))
) {
MainTab.entries.forEach { tab ->
val active = tab == currentTab
Box(
modifier = Modifier
.weight(1f)
.background(if (active) colors.textDisplay else colors.background)
.clickable { currentTab = tab }
.padding(vertical = 10.dp),
contentAlignment = Alignment.Center
) {
Text(
text = tab.title,
style = NothingType.LabelMono,
color = if (active) colors.background else colors.textSecondary
)
}
}
}
Spacer(modifier = Modifier.height(NothingSpacing.Medium))
Box(modifier = Modifier.weight(1f)) {
when (currentTab) {
MainTab.NODES -> NodesTab(
profiles = profiles,
selectedId = selectedProfile.id,
onSelect = {
selectedProfile = it
inlineStatus = "[SELECTED: ${it.address}]"
},
onDelete = { target ->
if (profiles.size > 1) {
profiles = profiles.filterNot { it.id == target.id }
if (selectedProfile.id == target.id) selectedProfile = profiles.first()
AppStorage.saveProfiles(context, profiles)
}
},
onPingAll = { pingAllNodes() }
)
MainTab.SUBS -> SubscriptionsTab(
subscriptions = subscriptions,
onUpdateSub = { sub -> importFromText(sub.url) },
onDeleteSub = { sub ->
subscriptions = subscriptions.filterNot { it.id == sub.id }
AppStorage.saveSubscriptions(context, subscriptions)
}
)
MainTab.ROUTING -> RoutingTab(
settings = settings,
onUpdateSettings = { updated ->
settings = updated
AppStorage.saveSettings(context, updated)
inlineStatus = "[CONFIG UPDATED]"
}
)
MainTab.APPS -> AppsTab(
settings = settings,
onUpdateSettings = { updated ->
settings = updated
AppStorage.saveSettings(context, updated)
}
)
}
}
}
}
@Composable
fun NodesTab(
profiles: List<ServerProfile>,
selectedId: String,
onSelect: (ServerProfile) -> Unit,
onDelete: (ServerProfile) -> Unit,
onPingAll: () -> Unit
) {
val colors = LocalNothingColors.current
Column(modifier = Modifier.fillMaxSize()) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text(text = "ENDPOINTS (${profiles.size})", style = NothingType.LabelMono, color = colors.textSecondary)
Text(
text = "[PING ALL]",
style = NothingType.LabelMono,
color = colors.textPrimary,
modifier = Modifier.clickable { onPingAll() }
)
}
Spacer(modifier = Modifier.height(8.dp))
HorizontalDivider(thickness = 1.dp, color = colors.border)
LazyColumn(modifier = Modifier.fillMaxSize()) {
items(profiles, key = { it.id }) { node ->
val isSel = node.id == selectedId
Row(
modifier = Modifier
.fillMaxWidth()
.clickable { onSelect(node) }
.padding(vertical = 12.dp),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
Text(
text = if (isSel) "● ${node.name}" else node.name,
style = NothingType.BodyPrimary,
color = if (isSel) colors.textDisplay else colors.textPrimary
)
Text(
text = "${node.protocol} · ${node.network.uppercase()} · ${node.security.uppercase()}",
style = NothingType.LabelMono,
color = colors.textSecondary
)
}
Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
val pingLabel = when {
node.pingMs > 0 -> "${node.pingMs}MS"
node.pingMs == -1 -> "--"
else -> "TIMEOUT"
}
val pingColor = when {
node.pingMs in 1..120 -> colors.statusGreen
node.pingMs > 120 -> colors.statusAmber
else -> colors.textDisabled
}
Text(text = pingLabel, style = NothingType.LabelMono, color = pingColor)
Text(
text = "[×]",
style = NothingType.LabelMono,
color = colors.textDisabled,
modifier = Modifier.clickable { onDelete(node) }
)
}
}
HorizontalDivider(thickness = 1.dp, color = colors.border)
}
}
}
}
@Composable
fun SubscriptionsTab(
subscriptions: List<SubscriptionInfo>,
onUpdateSub: (SubscriptionInfo) -> Unit,
onDeleteSub: (SubscriptionInfo) -> Unit
) {
val colors = LocalNothingColors.current
if (subscriptions.isEmpty()) {
Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
Text(
text = "[NO SUBSCRIPTIONS — COPY LINK AND TAP + CLIPBOARD]",
style = NothingType.LabelMono,
color = colors.textSecondary
)
}
return
}
LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
items(subscriptions, key = { it.id }) { sub ->
val used = sub.uploadBytes + sub.downloadBytes
val totalStr = if (sub.totalBytes > 0) formatBytes(sub.totalBytes) else "UNLIMITED"
val expStr = if (sub.expireTimestamp > 0) {
SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(sub.expireTimestamp * 1000))
} else "NO EXPIRY"
Column(
modifier = Modifier
.fillMaxWidth()
.border(1.dp, colors.border, RoundedCornerShape(8.dp))
.padding(14.dp),
verticalArrangement = Arrangement.spacedBy(6.dp)
) {
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
Text(text = sub.title, style = NothingType.BodyPrimary, color = colors.textDisplay)
Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
Text(text = "[SYNC]", style = NothingType.LabelMono, color = colors.statusGreen, modifier = Modifier.clickable { onUpdateSub(sub) })
Text(text = "[DEL]", style = NothingType.LabelMono, color = colors.accentRed, modifier = Modifier.clickable { onDeleteSub(sub) })
}
}
Text(text = "TRAFFIC: ${formatBytes(used)} / $totalStr", style = NothingType.LabelMono, color = colors.textPrimary)
Text(text = "EXPIRE: $expStr", style = NothingType.LabelMono, color = colors.textSecondary)
}
}
}
}
@Composable
fun RoutingTab(settings: AppSettings, onUpdateSettings: (AppSettings) -> Unit) {
val colors = LocalNothingColors.current
LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
item {
Text(text = "ROUTING POLICY (GEOIP / GEOSITE)", style = NothingType.LabelMono, color = colors.textSecondary)
Spacer(modifier = Modifier.height(6.dp))
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
RoutingMode.entries.forEach { mode ->
val sel = settings.routingMode == mode
Box(
modifier = Modifier
.weight(1f)
.border(1.dp, if (sel) colors.textDisplay else colors.border, RoundedCornerShape(4.dp))
.background(if (sel) colors.textDisplay else colors.background)
.clickable { onUpdateSettings(settings.copy(routingMode = mode)) }
.padding(vertical = 10.dp, horizontal = 4.dp),
contentAlignment = Alignment.Center
) {
Text(
text = mode.label,
style = NothingType.LabelMono,
color = if (sel) colors.background else colors.textPrimary
)
}
}
}
}
item {
Text(text = "PING ENGINE MODE", style = NothingType.LabelMono, color = colors.textSecondary)
Spacer(modifier = Modifier.height(6.dp))
Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
PingMode.entries.forEach { pm ->
val sel = settings.pingMode == pm
Box(
modifier = Modifier
.weight(1f)
.border(1.dp, if (sel) colors.textDisplay else colors.border, RoundedCornerShape(4.dp))
.background(if (sel) colors.textDisplay else colors.background)
.clickable { onUpdateSettings(settings.copy(pingMode = pm)) }
.padding(vertical = 8.dp),
contentAlignment = Alignment.Center
) {
Text(
text = pm.label,
style = NothingType.LabelMono,
color = if (sel) colors.background else colors.textPrimary
)
}
}
}
}
item {
SettingToggleRow("BLOCK ADS (GEOSITE:CATEGORY-ADS)", settings.blockAds) {
onUpdateSettings(settings.copy(blockAds = it))
}
SettingToggleRow("FAKEDNS + SNIFFING", settings.enableFakeDns) {
onUpdateSettings(settings.copy(enableFakeDns = it, enableSniffing = it))
}
SettingToggleRow("DPI TLS FRAGMENTATION (10-20)", settings.enableFragment) {
onUpdateSettings(settings.copy(enableFragment = it))
}
SettingToggleRow("DPI UDP NOISES", settings.enableUdpNoise) {
onUpdateSettings(settings.copy(enableUdpNoise = it))
}
SettingToggleRow("MUX MULTIPLEXING (CONCURRENCY 8)", settings.enableMux) {
onUpdateSettings(settings.copy(enableMux = it))
}
SettingToggleRow("ALLOW LAN (SOCKS :${settings.socksPort} / HTTP :${settings.httpPort})", settings.allowLan) {
onUpdateSettings(settings.copy(allowLan = it))
}
}
}
}
@Composable
fun SettingToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
val colors = LocalNothingColors.current
Row(
modifier = Modifier
.fillMaxWidth()
.clickable { onToggle(!checked) }
.padding(vertical = 12.dp),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text(text = label, style = NothingType.LabelMono, color = colors.textPrimary, modifier = Modifier.weight(1f))
Text(
text = if (checked) "[ON]" else "[OFF]",
style = NothingType.LabelMono,
color = if (checked) colors.statusGreen else colors.textDisabled
)
}
HorizontalDivider(thickness = 1.dp, color = colors.border)
}
@Composable
fun AppsTab(settings: AppSettings, onUpdateSettings: (AppSettings) -> Unit) {
val colors = LocalNothingColors.current
val context = LocalContext.current
var appsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
LaunchedEffect(Unit) {
appsList = withContext(Dispatchers.IO) {
val pm = context.packageManager
pm.getInstalledApplications(0)
.filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 && it.packageName != context.packageName }
.map { it.packageName to pm.getApplicationLabel(it).toString() }
.sortedBy { it.second.lowercase() }
}
}
Column(modifier = Modifier.fillMaxSize()) {
Row(
modifier = Modifier.fillMaxWidth(),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Text(
text = if (settings.bypassAppsMode) "MODE: BYPASS SELECTED APPS" else "MODE: ONLY SELECTED APPS",
style = NothingType.LabelMono,
color = colors.textPrimary,
modifier = Modifier.clickable { onUpdateSettings(settings.copy(bypassAppsMode = !settings.bypassAppsMode)) }
)
Text(
text = "[CLEAR (${settings.selectedPackages.size})]",
style = NothingType.LabelMono,
color = colors.accentRed,
modifier = Modifier.clickable { onUpdateSettings(settings.copy(selectedPackages = emptySet())) }
)
}
Spacer(modifier = Modifier.height(8.dp))
HorizontalDivider(thickness = 1.dp, color = colors.border)
LazyColumn(modifier = Modifier.fillMaxSize()) {
items(appsList, key = { it.first }) { (pkg, appName) ->
val isSelected = pkg in settings.selectedPackages
Row(
modifier = Modifier
.fillMaxWidth()
.clickable {
val next = if (isSelected) settings.selectedPackages - pkg else settings.selectedPackages + pkg
onUpdateSettings(settings.copy(selectedPackages = next))
}
.padding(vertical = 10.dp),
horizontalArrangement = Arrangement.SpaceBetween,
verticalAlignment = Alignment.CenterVertically
) {
Column(modifier = Modifier.weight(1f)) {
Text(text = appName, style = NothingType.BodyPrimary, color = colors.textPrimary)
Text(text = pkg, style = NothingType.LabelMono, color = colors.textDisabled)
}
Text(
text = if (isSelected) "[SELECTED]" else "[—]",
style = NothingType.LabelMono,
color = if (isSelected) colors.accentRed else colors.textDisabled
)
}
HorizontalDivider(thickness = 1.dp, color = colors.border)
}
}
}
}
fun formatBytes(bytes: Long): String {
if (bytes < 1024) return "${bytes}B"
val kb = bytes / 1024.0
if (kb < 1024) return "%.1fKB".format(kb)
val mb = kb / 1024.0
if (mb < 1024) return "%.1fMB".format(mb)
return "%.2fGB".format(mb / 1024.0)
}
fun formatRate(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/S"
