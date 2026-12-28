package com.sonora.music.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Small connectivity helpers shared by download caching and UI error handling.
 * Manual Wi-Fi/mobile-data shutdown leaves no active internet-capable network; screens use
 * [isOnline] to distinguish that intended offline state from an unexpected connection failure.
 */
object NetworkState {
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isMetered(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return cm.isActiveNetworkMetered
    }

    fun isNetworkFailure(error: Throwable): Boolean {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 8) {
            if (current is UnknownHostException ||
                current is ConnectException ||
                current is SocketTimeoutException ||
                current is NoRouteToHostException
            ) {
                return true
            }
            val message = current.message.orEmpty().lowercase()
            if ("android_getaddrinfo failed" in message ||
                "unable to resolve host" in message ||
                "failed to connect" in message ||
                "network is unreachable" in message ||
                "no address associated with hostname" in message ||
                "timed out" in message ||
                "timeout" in message ||
                "connection reset" in message ||
                "connection refused" in message ||
                "software caused connection abort" in message ||
                "broken pipe" in message
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }
}
