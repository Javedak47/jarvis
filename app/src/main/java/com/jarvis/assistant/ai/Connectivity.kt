package com.jarvis.assistant.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object Connectivity {
    const val NETWORK_RECHECK_DELAY_MS = 1_000L
    internal fun shouldRetryCloudCall(isLocal: Boolean, cancelled: Boolean, validatedInternet: Boolean, attempts: Int): Boolean =
        !isLocal && !cancelled && validatedInternet && attempts == 0

    /** Unknown connectivity must never authorize cloud routing. */
    internal fun isValidatedInternet(managerAvailable: Boolean, capabilities: NetworkCapabilities?): Boolean =
        isValidatedInternet(
            managerAvailable = managerAvailable,
            hasInternetCapability = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            isValidated = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
        )

    /** Pure capability check so unit tests do not depend on platform-only NetworkCapabilities builders. */
    internal fun isValidatedInternet(
        managerAvailable: Boolean,
        hasInternetCapability: Boolean,
        isValidated: Boolean,
    ): Boolean = managerAvailable && hasInternetCapability && isValidated

    /** True on a metered connection (mobile data, or Wi-Fi marked as metered). */
    fun isMetered(context: Context): Boolean = try {
        context.applicationContext.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    } catch (_: SecurityException) {
        false
    }

    /** True if the phone has a working internet connection. If that cannot be determined, fails closed to offline/local-only routing. */
    fun isOnline(context: Context): Boolean = try {
        val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
        val network = cm?.activeNetwork
        val caps = if (cm != null && network != null) cm.getNetworkCapabilities(network) else null
        isValidatedInternet(cm != null, caps)
    } catch (_: SecurityException) {
        false
    } catch (_: RuntimeException) {
        false
    }
}
