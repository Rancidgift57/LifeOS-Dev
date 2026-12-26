package com.lifeos.dev.core.networking

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged

enum class ConnectivityState(val label: String) {
    CHECKING("Checking network…"),
    OFFLINE("Offline"),
    NETWORK_AVAILABLE("Connected to a network without internet"),
    INTERNET_AVAILABLE("Internet available"),
    LIMITED_CONNECTIVITY("Limited connection (no internet, or sign-in needed)"),
    UNKNOWN("Network status unavailable: permission missing")
}

fun classify(internet: Boolean, validated: Boolean, captivePortal: Boolean) = when {
    captivePortal -> ConnectivityState.LIMITED_CONNECTIVITY
    !internet -> ConnectivityState.NETWORK_AVAILABLE
    validated -> ConnectivityState.INTERNET_AVAILABLE
    else -> ConnectivityState.LIMITED_CONNECTIVITY
}

private fun NetworkCapabilities.state() = classify(
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
)

/** Relies on Android's own internet validation, so the app sends no requests. */
class ConnectivityObserver(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    fun observe(): Flow<ConnectivityState> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.state())
            }

            override fun onLost(network: Network) {
                trySend(ConnectivityState.OFFLINE)
            }
        }
        // No callback arrives when there is no network, so send the starting state
        trySend(current())
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.catch {
        if (it is SecurityException) emit(ConnectivityState.UNKNOWN) else throw it
    }.distinctUntilChanged()

    /** Throws SecurityException if ACCESS_NETWORK_STATE is missing from the manifest. */
    fun current(): ConnectivityState =
        manager.getNetworkCapabilities(manager.activeNetwork)?.state() ?: ConnectivityState.OFFLINE
}
