package com.sonora.music.ui

import android.content.Context
import android.widget.Toast
import com.sonora.music.core.NetworkState

fun friendlyLoadMessage(error: Throwable, fallback: String, strings: SonoraStrings): String =
    if (NetworkState.isNetworkFailure(error)) {
        strings.noInternet
    } else {
        error.message?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: fallback
    }

/** True when the device has both Wi-Fi and mobile data off and the failure is network-related. */
fun isSilentNetworkFailure(context: Context, error: Throwable): Boolean =
    NetworkState.isNetworkFailure(error) && !NetworkState.isOnline(context)

/**
 * Shows a short connection error notification instead of a persistent banner. When Wi-Fi and
 * mobile data are both disabled manually, network failures are treated as expected and silent.
 */
fun showTransientLoadFailure(
    context: Context,
    error: Throwable,
    fallback: String,
    strings: SonoraStrings,
) {
    val intentionallyOffline = NetworkState.isNetworkFailure(error) && !NetworkState.isOnline(context)
    if (intentionallyOffline) return
    Toast.makeText(context, friendlyLoadMessage(error, fallback, strings), Toast.LENGTH_SHORT).show()
}
