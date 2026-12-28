package com.sonora.music.ui

import android.content.Context
import android.widget.Toast
import com.sonora.music.core.NetworkState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A disposed or superseded screen must not publish a result or show a failure toast. */
internal suspend inline fun <T> runUiCatching(block: () -> T): Result<T> {
    val result = try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }
    // Some clients finish with an IOException (or a cached value) after cancellation.
    currentCoroutineContext().ensureActive()
    return result
}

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
