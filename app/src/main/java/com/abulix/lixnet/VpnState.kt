package com.abulix.lixnet

/** Shared between the service and the UI (same process). */
object VpnState {
    const val OFF = 0
    const val CONNECTING = 1
    const val CONNECTED = 2
    const val STOPPING = 3
    @Volatile @JvmField var state = OFF
    @Volatile @JvmField var error = ""
    @Volatile @JvmField var server = ""
    @Volatile @JvmField var rx = 0L
    @Volatile @JvmField var tx = 0L
    @Volatile @JvmField var rxSpeed = 0L
    @Volatile @JvmField var txSpeed = 0L
}
