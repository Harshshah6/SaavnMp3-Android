package com.harsh.shah.saavnmp3.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build

class NetworkChangeReceiver(private val listener: NetworkStatusListener) : BroadcastReceiver() {
    interface NetworkStatusListener {
        fun onNetworkConnected()
        fun onNetworkDisconnected()
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onReceive(context: Context, intent: Intent?) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (isConnected(cm)) {
            listener.onNetworkConnected()
        } else {
            listener.onNetworkDisconnected()
        }
    }

    private fun registerNetworkCallback(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            if (networkCallback == null) {
                networkCallback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        listener.onNetworkConnected()
                    }

                    override fun onLost(network: Network) {
                        listener.onNetworkDisconnected()
                    }
                }
                runCatching {
                    cm.registerDefaultNetworkCallback(networkCallback!!)
                }
            }
        }
    }

    private fun unregisterNetworkCallback(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && networkCallback != null) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            runCatching {
                cm?.unregisterNetworkCallback(networkCallback!!)
            }
            networkCallback = null
        }
    }

    companion object {
        fun isConnected(cm: ConnectivityManager): Boolean {
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        fun registerReceiver(context: Context, receiver: NetworkChangeReceiver?) {
            if (receiver == null) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                receiver.registerNetworkCallback(context)
            } else {
                @Suppress("DEPRECATION")
                val filter = IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION)
                context.registerReceiver(receiver, filter)
            }
        }

        fun unregisterReceiver(context: Context, receiver: NetworkChangeReceiver?) {
            if (receiver == null) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                receiver.unregisterNetworkCallback(context)
            } else {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }
}
