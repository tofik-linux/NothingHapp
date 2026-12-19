package com.nothinghapp.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.nothinghapp.MainActivity
import com.nothinghapp.R
import com.nothinghapp.core.AppStorage
import hev.htproxy.TProxyService
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File

class HappVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var statsJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            return START_NOT_STICKY
        }
        val configJson = intent?.getStringExtra(EXTRA_CONFIG_JSON)
        if (!configJson.isNullOrBlank()) {
            startForegroundNotification()
            startTunnel(configJson)
        }
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val channelId = "nothinghapp_vpn"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val chan = NotificationChannel(channelId, "NothingHapp Tunnel", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(chan)
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle("NOTHINGHAPP // ACTIVE")
            .setContentText("XRAY-CORE TUNNEL ENGAGED")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
        startForeground(101, notif)
    }

    private fun startTunnel(configJson: String) {
        if (vpnInterface != null) return
        val settings = AppStorage.loadSettings(this)

        serviceScope.launch {
            try {
                val assetDir = filesDir.absolutePath
                copyAssetIfMissing("geoip.dat")
                copyAssetIfMissing("geosite.dat")
                Libv2ray.initCoreEnv(assetDir, "")

                val controller = Libv2ray.newCoreController(object : CoreCallbackHandler {
                    override fun onEmitStatus(p0: Long, p1: String?): Long = 0L
                    override fun shutdown(): Long = 0L
                    override fun startup(): Long = 0L
                })
                controller.startLoop(configJson, 0)
                coreController = controller

                val builder = Builder()
                    .setSession("NothingHapp")
                    .setMtu(1500)
                    .addAddress("10.0.0.2", 32)
                    .addDnsServer("1.1.1.1")
                    .addRoute("0.0.0.0", 0)

                try { builder.addDisallowedApplication(packageName) } catch (_: Exception) {}

                settings.selectedPackages.forEach { pkg ->
                    if (pkg != packageName) {
                        try {
                            if (settings.bypassAppsMode) {
                                builder.addDisallowedApplication(pkg)
                            } else {
                                builder.addAllowedApplication(pkg)
                            }
                        } catch (_: Exception) {}
                    }
                }

                val pfd = builder.establish() ?: throw Exception("TUN establish failed")
                vpnInterface = pfd

                val tproxyConf = File(filesDir, "tproxy.yml")
                tproxyConf.writeText(
                    listOf(
                        "tunnel:",
                        "  mtu: 1500",
                        "socks5:",
                        "  port: ${settings.socksPort}",
                        "  address: 127.0.0.1",
                        "  udp: 'udp'",
                        "misc:",
                        "  task-stack-size: 81920",
                        "  log-level: warn"
                    ).joinToString(System.lineSeparator())
                )

                TProxyService.TProxyStartService(tproxyConf.absolutePath, pfd.fd)
                _isConnected.value = true
                _lastError.value = null
                startStatsLoop()
            } catch (e: Exception) {
                _lastError.value = e.message ?: "CORE ERROR"
                stopTunnel()
            }
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var prevTx = 0L
            var prevRx = 0L
            while (isActive && _isConnected.value) {
                delay(1000)
                try {
                    val stats = TProxyService.TProxyGetStats()
                    if (stats != null && stats.size >= 4) {
                        val txBytes = stats[1]
                        val rxBytes = stats[3]
                        val txSpeed = (txBytes - prevTx).coerceAtLeast(0L)
                        val rxSpeed = (rxBytes - prevRx).coerceAtLeast(0L)
                        prevTx = txBytes
                        prevRx = rxBytes
                        _trafficStats.value = TrafficStats(txBytes, rxBytes, txSpeed, rxSpeed)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun copyAssetIfMissing(name: String) {
        val outFile = File(filesDir, name)
        if (!outFile.exists()) {
            assets.open(name).use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun stopTunnel() {
        statsJob?.cancel()
        try { TProxyService.TProxyStopService() } catch (_: Exception) {}
        try { coreController?.stopLoop() } catch (_: Exception) {}
        coreController = null
        try { vpnInterface?.close() } catch (_: Exception) {}
        vpnInterface = null
        _isConnected.value = false
        _trafficStats.value = TrafficStats()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopTunnel()
        serviceScope.cancel()
        super.onDestroy()
    }

    data class TrafficStats(
        val totalTx: Long = 0L,
        val totalRx: Long = 0L,
        val speedTx: Long = 0L,
        val speedRx: Long = 0L
    )

    companion object {
        const val ACTION_START = "com.nothinghapp.START"
        const val ACTION_STOP = "com.nothinghapp.STOP"
        const val EXTRA_CONFIG_JSON = "config_json"

        private val _isConnected = MutableStateFlow(false)
        val isConnected = _isConnected.asStateFlow()

        private val _trafficStats = MutableStateFlow(TrafficStats())
        val trafficStats = _trafficStats.asStateFlow()

        private val _lastError = MutableStateFlow<String?>(null)
        val lastError = _lastError.asStateFlow()
    }
}
