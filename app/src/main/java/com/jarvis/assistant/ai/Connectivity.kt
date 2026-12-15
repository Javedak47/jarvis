package com.jarvis.assistant.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

object Connectivity {
    const val NETWORK_RECHECK_DELAY_MS = 1_000L
    internal fun shouldRetryCloudCall(isLocal: Boolean, cancelled: Boolean, validatedInternet: Boolean, attempts: Int): Boolean =
        !isLocal && !cancelled && validatedInternet && attempts == 0

    /**
     * Cloud routing follows Android's INTERNET capability, not VALIDATED. Mobile carriers can
     * temporarily withhold VALIDATED on an otherwise active 4G/5G data network; the provider
     * request itself is the authoritative reachability check. OFFLINE remains an unconditional
     * no-cloud gate.
     */
    internal fun hasInternetForCloudRouting(mode: AiMode, managerAvailable: Boolean, hasInternetCapability: Boolean): Boolean =
        mode != AiMode.OFFLINE && managerAvailable && hasInternetCapability

    @Suppress("UNUSED_PARAMETER")
    fun canUseCloud(context: Context, mode: AiMode, recheckSoftFallback: Boolean = true): Boolean {
        return hasInternetForCloudRouting(
            mode = mode,
            managerAvailable = hasInternetCapability(context, requireManager = true),
            hasInternetCapability = hasInternetCapability(context),
        )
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
