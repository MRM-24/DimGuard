package com.dimguard.firewall.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.dimguard.firewall.model.ActiveNetworkType
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

object NetworkMonitor {

    fun getCurrentNetworkType(context: Context): ActiveNetworkType {
        val cm = context.getSystemService(ConnectivityManager::class.java)
            ?: return ActiveNetworkType.NONE
        val activeNetwork = cm.activeNetwork ?: return ActiveNetworkType.NONE
        val capabilities = cm.getNetworkCapabilities(activeNetwork)
            ?: return ActiveNetworkType.NONE
        return resolveCapabilities(capabilities)
    }

    fun observeActiveNetwork(context: Context): Flow<ActiveNetworkType> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            trySend(ActiveNetworkType.NONE)
            close()
            return@callbackFlow
        }

        trySend(getCurrentNetworkType(context))

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(getCurrentNetworkType(context))
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(resolveCapabilities(networkCapabilities))
            }

            override fun onLost(network: Network) {
                trySend(getCurrentNetworkType(context))
            }

            override fun onUnavailable() {
                trySend(ActiveNetworkType.NONE)
            }
        }

        runCatching {
            cm.registerDefaultNetworkCallback(callback)
        }.onFailure {
            trySend(ActiveNetworkType.NONE)
        }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    private fun resolveCapabilities(capabilities: NetworkCapabilities): ActiveNetworkType {
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ActiveNetworkType.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> ActiveNetworkType.MOBILE
            else -> ActiveNetworkType.NONE
        }
    }
}
