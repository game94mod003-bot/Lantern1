package com.abulix.lixnet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.IpPrefix
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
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
import org.getlantern.lantern.service.DefaultNetworkListener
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
        private const val MAX_RETRIES = 3
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val engine = Mutex()
    private val sockets = PendingSocketProtection()
    private var session: Job? = null
    private var tun: ParcelFileDescriptor? = null
    private var since = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            scope.launch { shutdown("") }
            return START_NOT_STICKY
        }
        if (session?.isActive == true) return START_STICKY
        VpnState.state = VpnState.CONNECTING
        VpnState.error = ""
        VpnState.rx = 0; VpnState.tx = 0; VpnState.rxSpeed = 0; VpnState.txSpeed = 0
        createChannel()
        startForeground(ID, notification())
        session = scope.launch { runSession() }
        return START_STICKY
    }

    private suspend fun runSession() {
        try {
            if (prepare(this) != null) throw IllegalStateException("permission")
            connect()
            since = System.currentTimeMillis()
            var base = usage()
            var last = base
            var lastMs = SystemClock.elapsedRealtime()
            var retries = 0
            VpnState.state = VpnState.CONNECTED
            while (currentCoroutineContext().isActive) {
                notifyNow()
                delay(3000)
                if (!Mobile.isVPNConnected()) {
                    if (++retries > MAX_RETRIES) throw IOException("lost")
                    VpnState.state = VpnState.CONNECTING
                    notifyNow()
                    delay(2000L * retries)
                    try { connect(); VpnState.state = VpnState.CONNECTED }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { }
                    continue
                }
                retries = 0
                VpnState.state = VpnState.CONNECTED
                val now = usage() ?: continue
                val start = base ?: now.also { base = it }
                val prev = last ?: now
                val ms = SystemClock.elapsedRealtime()
                val dt = maxOf(1L, ms - lastMs)
                VpnState.rx = maxOf(0L, now.first - start.first)
                VpnState.tx = maxOf(0L, now.second - start.second)
                VpnState.rxSpeed = maxOf(0L, now.first - prev.first) * 1000 / dt
                VpnState.txSpeed = maxOf(0L, now.second - prev.second) * 1000 / dt
                last = now; lastMs = ms
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.e("LixNet", "VPN session failed", e)
            shutdown("اتصال برقرار نشد یا قطع شد. اینترنت را بررسی کنید و دوباره تلاش کنید.")
        }
    }

    /** Starts the engine, then requires a real HTTPS answer through the tunnel. */
    private suspend fun connect() = engine.withLock {
        val options = opts()
        if (!Mobile.isRadianceConnected()) {
            Mobile.startAndroidIPCServer(this, options)
            Mobile.setupRadiance(options, object : FlutterEventEmitter {
                override fun sendEvent(event: FlutterEvent?) { }
            })
        }
        DefaultNetworkMonitor.start(::updateUnderlying)
        Mobile.startVPN()
        var ok = false
        for (i in 1..5) {
            if (Mobile.isVPNConnected() && probe()) { ok = true; break }
            delay(2000)
        }
        if (!ok) throw IOException("probe failed")
    }

    private fun probe(): Boolean {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val vpn = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        } ?: return false
        return try {
            val c = vpn.openConnection(URL("https://www.google.com/generate_204")) as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            try { c.responseCode == 204 } finally { c.disconnect() }
        } catch (_: IOException) { false }
    }

    /** Bytes (down, up) carried by the engine's proxy paths. Direct traffic is excluded. */
    private fun usage(): Pair<Long, Long>? = try {
        val total = JSONObject(Mobile.getUsageStats()).getJSONObject("lifetime")
        var down = 0L
        var up = 0L
        for (path in listOf("proxyless", "lantern", "personal", "private")) {
            val o = total.optJSONObject(path) ?: continue
            down += o.optLong("down"); up += o.optLong("up")
        }
        down to up
    } catch (e: Exception) { null }

    private suspend fun shutdown(message: String) {
        VpnState.state = VpnState.STOPPING
        val current = currentCoroutineContext()[Job]
        session?.let { if (it != current) it.cancelAndJoin() }
        withContext(NonCancellable) {
            engine.withLock {
                closeTun()
                runCatching { if (Mobile.isRadianceConnected()) Mobile.stopVPN() }
                runCatching { DefaultNetworkMonitor.stop() }
            }
            VpnState.rxSpeed = 0; VpnState.txSpeed = 0
            VpnState.error = message
            VpnState.state = VpnState.OFF
            stopForeground(STOP_FOREGROUND_REMOVE)
            if (message.isNotEmpty()) {
                createChannel()
                getSystemService(NotificationManager::class.java).notify(ID + 1,
                    builder().setContentTitle("LixNet قطع شد").setContentText(message).setAutoCancel(true).build())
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

    // ---- engine callbacks ----
    override fun autoDetectInterfaceControl(fd: Int) {
        sockets.protectOrBind(fd, ::protect) { socket ->
            val network = DefaultNetworkListener.physicalDefaultNetwork()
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
        setUnderlyingNetworks(network?.let { arrayOf(it) })
    }

    private fun prefix(p: RoutePrefix) = IpPrefix(InetAddress.getByName(p.address()), p.prefix())

    private fun builderFor(o: TunOptions): Builder {
        val b = Builder().setSession("LixNet").setMtu(o.mtu).setMetered(false)
        for (it in listOf(o.inet4Address, o.inet6Address)) {
            while (it.hasNext()) { val a = it.next(); b.addAddress(a.address(), a.prefix()) }
        }
        if (!o.autoRoute) return b
        if (o.dnsMode.value != Libbox.DNSModeDisabled) {
            val dns = o.dnsServerAddress
            while (dns.hasNext()) b.addDnsServer(dns.next())
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val r4 = o.inet4RouteAddress
            if (r4.hasNext()) while (r4.hasNext()) b.addRoute(prefix(r4.next()))
            else if (o.inet4Address.hasNext()) b.addRoute("0.0.0.0", 0)
            val r6 = o.inet6RouteAddress
            if (r6.hasNext()) while (r6.hasNext()) b.addRoute(prefix(r6.next()))
            else if (o.inet6Address.hasNext()) b.addRoute("::", 0)
            for (x in listOf(o.inet4RouteExcludeAddress, o.inet6RouteExcludeAddress)) {
                while (x.hasNext()) b.excludeRoute(prefix(x.next()))
            }
        } else {
            for (r in listOf(o.inet4RouteRange, o.inet6RouteRange)) {
                while (r.hasNext()) { val a = r.next(); b.addRoute(a.address(), a.prefix()) }
            }
        }
        return b
    }

    private fun opts(): Opts {
        val data = File(dataDir, ".lantern")
        val logs = File(data, "logs").apply { mkdirs() }
        return Opts().also {
            it.dataDir = data.absolutePath
            it.logDir = logs.absolutePath
            it.logLevel = ""
            it.deviceid = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)
            it.appVersion = BuildConfig.VERSION_NAME
            it.locale = "fa_IR"
            it.timeZone = java.util.TimeZone.getDefault().id
            it.env = "prod"
        }
    }

    // ---- notification ----
    private fun createChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "اتصال VPN", NotificationManager.IMPORTANCE_LOW))
    }

    private fun builder(): Notification.Builder {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentIntent(open)
    }

    private fun notification(): Notification {
        val connected = VpnState.state == VpnState.CONNECTED
        val text = "↓ ${TrafficFormatter.bytes(VpnState.rx)}  ↑ ${TrafficFormatter.bytes(VpnState.tx)}"
        val speeds = "سرعت: ↓ ${TrafficFormatter.speed(VpnState.rxSpeed)}  ↑ ${TrafficFormatter.speed(VpnState.txSpeed)}"
        val stop = PendingIntent.getService(this, 2, Intent(this, LixVpnService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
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
