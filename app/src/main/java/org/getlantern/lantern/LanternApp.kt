package org.getlantern.lantern

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager

/** Application shim for the engine glue files copied from getlantern/lantern. */
class LanternApp : Application() {
    companion object {
        lateinit var application: LanternApp
        val connectivity by lazy { application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager }
        val packageManager by lazy { application.packageManager }
        val wifiManager by lazy { application.getSystemService(Context.WIFI_SERVICE) as WifiManager }
    }
    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        application = this
    }
}
