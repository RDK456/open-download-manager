package com.downloadhub.app.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.downloadhub.core.SecondRoute
import java.net.URL
import java.net.URLConnection
import java.time.LocalDate

/**
 * Mobile data held up beside Wi-Fi, for the engine to fetch parts of a file over. It gives
 * connections only while the phone is really on Wi-Fi and the day's allowance is not used up.
 */
class MobileRoute(context: Context) : SecondRoute {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val used = context.getSharedPreferences("mobile_boost", Context.MODE_PRIVATE)

    /** Bytes of mobile data allowed in a day. */
    @Volatile
    var limitBytes = 0L

    @Volatile
    private var mobile: Network? = null
    private var holders = 0
    private var callback: ConnectivityManager.NetworkCallback? = null

    @Synchronized
    fun hold() {
        if (holders++ > 0) return
        val listener = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { mobile = network }
            override fun onLost(network: Network) { if (mobile == network) mobile = null }
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        // A phone with no SIM, or a maker that forbids it: the download just stays on Wi-Fi.
        if (runCatching { connectivity.requestNetwork(request, listener) }.isSuccess) callback = listener
    }

    /** The network takes a moment to come up, and a download's first connections last longest. */
    suspend fun await() {
        var waited = 0
        while (mobile == null && callback != null && onWifi() && waited++ < 20) kotlinx.coroutines.delay(100)
    }

    @Synchronized
    fun release() {
        if (--holders > 0) return
        callback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        callback = null
        mobile = null
    }

    private fun onWifi() = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    private fun today() = LocalDate.now().toEpochDay()

    private fun usedToday() = if (used.getLong("day", 0) == today()) used.getLong("bytes", 0) else 0L

    override fun open(url: URL): URLConnection? =
        mobile?.takeIf { onWifi() && usedToday() < limitBytes }?.openConnection(url)

    @Synchronized
    override fun used(bytes: Long): Boolean {
        val total = usedToday() + bytes
        used.edit().putLong("day", today()).putLong("bytes", total).apply()
        return total < limitBytes
    }
}
