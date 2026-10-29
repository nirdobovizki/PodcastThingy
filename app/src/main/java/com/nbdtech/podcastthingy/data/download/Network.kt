package com.nbdtech.podcastthingy.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** True on Wi-Fi (or a wired connection), where Download now doesn't need to warn about mobile data. */
fun isOnWifi(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
    return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}
