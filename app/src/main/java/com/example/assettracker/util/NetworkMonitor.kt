package com.example.assettracker.util
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
object NetworkMonitor {
    private fun manager(c:Context)=c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    fun getNetworkType(context:Context):String {
        val cm=manager(context); val caps=cm.getNetworkCapabilities(cm.activeNetwork) ?: return "DISCONNECTED"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)->"WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)->"MOBILE_DATA"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)->"ETHERNET"
            else->"CONNECTED_OTHER"
        }
    }
    // Local Wi-Fi may legitimately reach the LAN server without Internet validation.
    fun isOnline(context:Context)=manager(context).activeNetwork!=null
    fun observeNetworkStatus(context:Context)=callbackFlow {
        val cm=manager(context)
        val cb=object:ConnectivityManager.NetworkCallback() {
            override fun onAvailable(n:Network) { trySend(getNetworkType(context)) }
            override fun onLost(n:Network) { trySend(getNetworkType(context)) }
            override fun onCapabilitiesChanged(n:Network,c:NetworkCapabilities) { trySend(getNetworkType(context)) }
        }
        cm.registerDefaultNetworkCallback(cb); trySend(getNetworkType(context))
        awaitClose { cm.unregisterNetworkCallback(cb) }
    }
}
