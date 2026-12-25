package com.abulix.lixnet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.IpPrefix
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import lantern.io.libbox.Libbox
import lantern.io.libbox.RoutePrefix
import lantern.io.libbox.TunOptions
import lantern.io.mobile.Mobile
import lantern.io.utils.FlutterEvent
import lantern.io.utils.FlutterEventEmitter
import lantern.io.utils.Opts
import org.getlantern.lantern.service.DefaultNetworkMonitor
import org.getlantern.lantern.service.PendingSocketProtection
import org.getlantern.lantern.service.PlatformInterfaceWrapper
import org.json.JSONObject

class LixVpnService : VpnService(), PlatformInterfaceWrapper {
    companion object {
        const val START = "com.abulix.lixnet.START"
        const val STOP = "com.abulix.lixnet.STOP"
        private const val CHANNEL = "lixnet_vpn"
        private const val ID = 77
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val engine = Mutex()
    private val sockets = PendingSocketProtection()
    private val stopping = AtomicBoolean(false)
    private var session: Job? = null
    private var tun: ParcelFileDescriptor? = null
    private var since = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            scope.launch { shutdown("") }
            return START_NOT_STICKY
        }
        if (session?.isActive == true) return START_STICKY
        stopping.set(false)
        VpnState.state = VpnState.CONNECTING
        VpnState.error = ""
        VpnState.server = ""
        VpnState.rx = 0; VpnState.tx = 0; VpnState.rxSpeed = 0; VpnState.txSpeed = 0
        try {
            createChannel()
            promote()
        } catch (e: Exception) {
            android.util.Log.e("LixNet", "foreground start failed", e)
            VpnState.state = VpnState.OFF
            VpnState.error = "سیستم اجازهٔ اجرای اتصال را نداد. دوباره تلاش کنید."
            stopSelf()
            return START_NOT_STICKY
        }
        session = scope.launch { runSession() }
        return START_STICKY
    }

    private suspend fun runSession() {
        try {
            if (prepare(this) != null) throw IllegalStateException("VPN permission missing")
            bringUp(fresh = true)
            since = System.currentTimeMillis()
            var base = usage()
            var last = base
            var lastMs = SystemClock.elapsedRealtime()
            var downSince = 0L
            var restarts = 0
            var tick = 0
            VpnState.state = VpnState.CONNECTED
            while (currentCoroutineContext().isActive) {
                val up = runCatching { Mobile.isVPNConnected() }.getOrDefault(false)
                if (!up) {
                    if (downSince == 0L) downSince = SystemClock.elapsedRealtime()
                    VpnState.state = VpnState.CONNECTING
                    if (SystemClock.elapsedRealtime() - downSince > 15_000) {
                        if (++restarts > 2) throw IOException("tunnel dropped")
                        downSince = 0L
                        bringUp(fresh = false)
                        since = System.currentTimeMillis()
                        base = usage()
                        last = base
                        lastMs = SystemClock.elapsedRealtime()
                        VpnState.state = VpnState.CONNECTED
                    }
                } else {
                    downSince = 0L
                    restarts = 0
                    VpnState.state = VpnState.CONNECTED
                    if (tick % 5 == 0) {
                        VpnState.server = runCatching { Mobile.getSelectedServer().orEmpty() }.getOrDefault("")
                    }
                    val now = usage()
                    if (now != null) {
                        val start = base ?: now.also { base = it }
                        val prev = last ?: now
                        val ms = SystemClock.elapsedRealtime()
                        val dt = maxOf(1L, ms - lastMs)
                        VpnState.rx = maxOf(0L, now.first - start.first)
                        VpnState.tx = maxOf(0L, now.second - start.second)
                        VpnState.rxSpeed = maxOf(0L, now.first - prev.first) * 1000 / dt
                        VpnState.txSpeed = maxOf(0L, now.second - prev.second) * 1000 / dt
                        last = now
                        lastMs = ms
                    }
                }
                if (tick % 3 == 0) notifyNow()
                tick++
                delay(1000)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.e("LixNet", "VPN session failed", e)
            shutdown(failText(e))
        }
    }

    /**
     * Same order as Lantern's LanternVpnService: IPC, setupRadiance, underlying
     * network, then Mobile.startVPN(). startVPN already waits (up to 60s) and
     * throws if the tunnel does not come up. An extra HTTPS probe is not used:
     * it closed tunnels that the official client keeps.
     */
    private suspend fun bringUp(fresh: Boolean) = engine.withLock {
        VpnState.state = VpnState.CONNECTING
        if (!fresh) {
            closeTun()
            runCatching { if (Mobile.isRadianceConnected()) Mobile.stopVPN() }
            runCatching { DefaultNetworkMonitor.stop() }
            delay(400)
        }
        if (prepare(this) != null) throw IllegalStateException("VPN permission missing")
        val options = opts()
        if (!Mobile.isRadianceConnected()) {
            Mobile.startAndroidIPCServer(this, options)
            Mobile.setupRadiance(options, object : FlutterEventEmitter {
                override fun sendEvent(event: FlutterEvent?) { }
            })
        }
        DefaultNetworkMonitor.start(::updateUnderlying)
        Mobile.startVPN()
        VpnState.server = runCatching { Mobile.getSelectedServer().orEmpty() }.getOrDefault("")
        android.util.Log.i("LixNet", "startVPN returned connected=${runCatching { Mobile.isVPNConnected() }.getOrNull()} server=${VpnState.server}")
    }

    private fun failText(e: Throwable): String {
        val raw = (e.message ?: "").trim()
        if (raw.contains("permission", ignoreCase = true)) {
            return "اجازهٔ VPN داده نشد. بدون آن اتصال ممکن نیست."
        }
        if (raw.contains("tunnel dropped", ignoreCase = true)) {
            return "تونل قطع شد. اینترنت را بررسی کنید و دوباره وصل شوید."
        }
        val line = raw.lineSequence().firstOrNull { it.isNotBlank() }?.take(140).orEmpty()
        return if (line.isEmpty()) "اتصال برقرار نشد. اینترنت را بررسی کنید و دوباره تلاش کنید."
        else "اتصال برقرار نشد.\n$line"
    }

    private fun usage(): Pair<Long, Long>? = try {
        val root = JSONObject(Mobile.getUsageStats())
        val total = root.optJSONObject("lifetime") ?: root
        var down = total.optLong("down")
        var up = total.optLong("up")
        val keys = total.keys()
        while (keys.hasNext()) {
            val child = total.optJSONObject(keys.next()) ?: continue
            down += child.optLong("down")
            up += child.optLong("up")
        }
        down to up
    } catch (_: Exception) { null }

    private suspend fun shutdown(message: String) {
        if (!stopping.compareAndSet(false, true)) return
        VpnState.state = VpnState.STOPPING
        val current = currentCoroutineContext()[Job]
        session?.let { if (it != current) it.cancelAndJoin() }
        withContext(NonCancellable) {
            engine.withLock {
                closeTun()
                runCatching { if (Mobile.isRadianceConnected()) Mobile.stopVPN() }
                runCatching { DefaultNetworkMonitor.stop() }
            }
            VpnState.rxSpeed = 0
            VpnState.txSpeed = 0
            VpnState.server = ""
            VpnState.error = message
            VpnState.state = VpnState.OFF
            stopForeground(STOP_FOREGROUND_REMOVE)
            if (message.isNotEmpty()) {
                createChannel()
                getSystemService(NotificationManager::class.java).notify(
                    ID + 1,
                    builder().setContentTitle("LixNet قطع شد").setContentText(message).setAutoCancel(true).build()
                )
            }
            stopSelf()
        }
    }

    override fun onRevoke() { scope.launch { shutdown("دسترسی VPN توسط سیستم لغو شد.") } }

    override fun onDestroy() {
        closeTun()
        if (VpnState.state != VpnState.OFF) {
            VpnState.state = VpnState.OFF
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { Mobile.stopVPN() }
                runCatching { DefaultNetworkMonitor.stop() }
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun autoDetectInterfaceControl(fd: Int) {
        sockets.protectOrBind(fd, ::protect) { socket ->
            val network = org.getlantern.lantern.service.DefaultNetworkListener.physicalDefaultNetwork()
                ?: throw IOException("No physical network")
            network.bindSocket(socket)
        }
    }

    override fun openTun(tunOptions: TunOptions): Int {
        val b = builderFor(tunOptions)
        val pfd = sockets.withProtectedSockets(::protect) {
            closeTun()
            b.establish() ?: error("VPN permission missing")
        }
        tun = pfd
        return pfd.fd
    }

    override fun postServiceClose() { closeTun() }

    override fun restartService(): Boolean = runBlocking(Dispatchers.IO) {
        if (VpnState.state != VpnState.CONNECTED) false else engine.withLock {
            closeTun()
            Mobile.stopVPN()
            Mobile.startVPN()
            true
        }
    }

    override fun sendNotification(notification: lantern.io.libbox.Notification?) { }
    override fun cancelNotification(identifier: String?, typeID: Int) { }

    @Synchronized
    private fun closeTun() {
        runCatching { tun?.close() }
        tun = null
    }

    private fun updateUnderlying(network: Network?) {
        if (network != null) setUnderlyingNetworks(arrayOf(network))
        else setUnderlyingNetworks(null)
    }

    private fun prefix(p: RoutePrefix) = IpPrefix(InetAddress.getByName(p.address()), p.prefix())

    private fun builderFor(o: TunOptions): Builder {
        val b = Builder().setSession("LixNet").setMtu(o.mtu)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) b.setMetered(false)
        val inet4 = o.inet4Address
        while (inet4.hasNext()) {
            val a = inet4.next()
            b.addAddress(a.address(), a.prefix())
        }
        val inet6 = o.inet6Address
        while (inet6.hasNext()) {
            val a = inet6.next()
            b.addAddress(a.address(), a.prefix())
        }
        if (!o.autoRoute) return b
        if (o.dnsMode.value != Libbox.DNSModeDisabled) {
            val dns = o.dnsServerAddress
            while (dns.hasNext()) b.addDnsServer(dns.next())
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val r4 = o.inet4RouteAddress
            if (r4.hasNext()) {
                while (r4.hasNext()) b.addRoute(prefix(r4.next()))
            } else if (o.inet4Address.hasNext()) {
                b.addRoute("0.0.0.0", 0)
            }
            val r6 = o.inet6RouteAddress
            if (r6.hasNext()) {
                while (r6.hasNext()) b.addRoute(prefix(r6.next()))
            } else if (o.inet6Address.hasNext()) {
                b.addRoute("::", 0)
            }
            val x4 = o.inet4RouteExcludeAddress
            while (x4.hasNext()) b.excludeRoute(prefix(x4.next()))
            val x6 = o.inet6RouteExcludeAddress
            while (x6.hasNext()) b.excludeRoute(prefix(x6.next()))
        } else {
            val r4 = o.inet4RouteRange
            if (r4.hasNext()) {
                while (r4.hasNext()) {
                    val a = r4.next()
                    b.addRoute(a.address(), a.prefix())
                }
            }
            val r6 = o.inet6RouteRange
            if (r6.hasNext()) {
                while (r6.hasNext()) {
                    val a = r6.next()
                    b.addRoute(a.address(), a.prefix())
                }
            }
        }
        return b
    }

    private fun opts(): Opts {
        val data = File(dataDir, ".lantern")
        val logs = File(data, "logs")
        if (!logs.exists() && !logs.mkdirs()) throw IOException("config dir")
        val locale = resources.configuration.locales[0]
        return Opts().also {
            it.dataDir = data.absolutePath
            it.logDir = logs.absolutePath
            it.logLevel = if (BuildConfig.DEBUG) "debug" else ""
            it.deviceid = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: ""
            it.appVersion = BuildConfig.VERSION_NAME
            it.locale = locale.language + "_" + locale.country
            it.timeZone = java.util.TimeZone.getDefault().id
            it.env = "prod"
        }
    }

    private fun promote() {
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } catch (first: Exception) {
                android.util.Log.w("LixNet", "systemExempted rejected, using specialUse", first)
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else {
            startForeground(ID, n)
        }
    }

    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "اتصال VPN", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun builder(): Notification.Builder {
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(open)
    }

    private fun notification(): Notification {
        val connected = VpnState.state == VpnState.CONNECTED
        val text = "↓ ${TrafficFormatter.bytes(VpnState.rx)}  ↑ ${TrafficFormatter.bytes(VpnState.tx)}"
        val speeds = "سرعت: ↓ ${TrafficFormatter.speed(VpnState.rxSpeed)}  ↑ ${TrafficFormatter.speed(VpnState.txSpeed)}"
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, LixVpnService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        return builder()
            .setContentTitle(if (connected) "LixNet متصل است" else "در حال اتصال…")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText("$text\n$speeds"))
            .setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(if (connected) since else System.currentTimeMillis()).setUsesChronometer(connected)
            .addAction(Notification.Action.Builder(null, "قطع اتصال", stop).build())
            .build()
    }

    private fun notifyNow() {
        getSystemService(NotificationManager::class.java).notify(ID, notification())
    }
}
