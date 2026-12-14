package com.jarvis.assistant.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object Connectivity {
    const val NETWORK_RECHECK_DELAY_MS = 1_000L
    internal fun shouldRetryCloudCall(isLocal: Boolean, cancelled: Boolean, validatedInternet: Boolean, attempts: Int): Boolean =
        !isLocal && !cancelled && validatedInternet && attempts == 0

    internal fun shouldUseAutoSoftFallback(mode: AiMode, hasInternet: Boolean, validated: Boolean): Boolean =
        mode == AiMode.AUTO && hasInternet && !validated

    fun canUseCloud(context: Context, mode: AiMode, recheckSoftFallback: Boolean = true): Boolean {
        if (mode == AiMode.OFFLINE) return false
        if (isOnline(context)) return true
        if (!shouldUseAutoSoftFallback(mode, hasInternetCapability(context), validated = false)) return false
        if (!recheckSoftFallback) return hasInternetCapability(context)
        try { Thread.sleep(NETWORK_RECHECK_DELAY_MS) } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return false
        }
        return hasInternetCapability(context)
    }

    private fun hasInternetCapability(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)
            val network = cm?.activeNetwork
            val caps = if (cm != null && network != null) cm.getNetworkCapabilities(network) else null
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        } catch (_: SecurityException) { false } catch (_: RuntimeException) { false }
    }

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
