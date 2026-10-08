package org.schabi.newpipe

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.Inet4Address

/**
 * What tells one network from another for what the app keeps: the network the device is on, whether
 * it is a VPN, and its IPv4 addresses. The IPv6 ones are left out because the device changes them
 * by itself from time to time, which is not a change of network.
 */
internal data class NetworkSnapshot(val handle: Long?, val vpn: Boolean, val addresses: Set<String>) {
    companion object {
        /** No network at all. */
        val NONE = NetworkSnapshot(null, false, emptySet())
    }
}

/**
 * Whether what was kept for the [previous] network is not right for the [current] one. Coming back
 * online counts, going offline does not, as there is nothing to do without a network.
 */
internal fun shouldReact(previous: NetworkSnapshot, current: NetworkSnapshot): Boolean = current.handle != null && current != previous

/**
 * Tells when the device changes network: from Wi-Fi to mobile data, a VPN switched on or off or
 * moved to another server. What the app kept from the old network is not right for the new one:
 * the connections that are pooled would hang until they time out, and the links of the streams only
 * work from the address that asked for them.
 *
 * The callbacks only start a check, a second later so that the several which one change makes are
 * one, and the check compares what the device is on with what it was on.
 */
class NetworkChangeWatcher(context: Context, private val onChange: () -> Unit) {
    private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    /** Only used on the main thread. */
    private var last = NetworkSnapshot.NONE

    private val check = Runnable {
        val current = snapshot()
        val previous = last
        last = current
        if (shouldReact(previous, current)) {
            Log.i(TAG, "The network changed")
            onChange()
        }
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = schedule()
        override fun onLost(network: Network) = schedule()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = schedule()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = schedule()
    }

    /** Call it on the main thread, once. */
    fun start() {
        last = snapshot()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                manager.registerDefaultNetworkCallback(callback)
            } else {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                manager.registerNetworkCallback(request, callback)
            }
        } catch (e: RuntimeException) {
            // The permission, or too many callbacks registered: the app works, only slower to
            // recover from a change of network
            Log.w(TAG, "Could not watch the network", e)
        }
    }

    private fun schedule() {
        handler.removeCallbacks(check)
        handler.postDelayed(check, DEBOUNCE_MS)
    }

    private fun snapshot(): NetworkSnapshot = try {
        val network = manager.activeNetwork
        if (network == null) {
            NetworkSnapshot.NONE
        } else {
            val vpn = manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            val addresses = manager.getLinkProperties(network)?.linkAddresses.orEmpty()
                .map { it.address }
                .filterIsInstance<Inet4Address>()
                .mapNotNull { it.hostAddress }
                .toSet()
            NetworkSnapshot(network.networkHandle, vpn, addresses)
        }
    } catch (e: SecurityException) {
        NetworkSnapshot.NONE
    }

    private companion object {
        const val TAG = "NetworkChangeWatcher"
        const val DEBOUNCE_MS = 1_000L
    }
}
