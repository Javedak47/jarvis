package com.jarvis.assistant.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import com.jarvis.assistant.BuildConfig
import java.security.MessageDigest

/**
 * Lightweight offline release sanity check.
 *
 * This verifies that Android reports a signed package and that release builds are not
 * debuggable. It is not a substitute for a pinned signing-certificate allowlist or
 * Play Integrity; those require a release certificate fingerprint managed by the owner.
 */
object AppIntegrityGuard {
    data class Result(val valid: Boolean, val reason: String)

    fun verify(context: Context): Result {
        return try {
            val appInfo = context.applicationInfo
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
            }
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures
            }
            validate(
                applicationFlags = appInfo.flags,
                isDebugBuild = BuildConfig.DEBUG,
                signerCertificates = signatures?.map { it.toByteArray() }
            )
        } catch (e: Exception) {
            Result(false, "Unable to verify APK signing metadata: ${e.javaClass.simpleName}")
        }
    }

    internal fun validate(
        applicationFlags: Int,
        isDebugBuild: Boolean,
        signerCertificates: List<ByteArray>?
    ): Result {
        // Debug builds are routinely unsigned/unavailable to PackageManager in Robolectric.
        // This guard is a release sanity check; do not block debug UI/tests on debug signer metadata.
        if (isDebugBuild) {
            return Result(
                true,
                "Debug build; debuggable=${applicationFlags and ApplicationInfo.FLAG_DEBUGGABLE != 0}"
            )
        }
        if (applicationFlags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            return Result(false, "Release package is debuggable")
        }
        if (signerCertificates.isNullOrEmpty()) {
            return Result(false, "APK signer certificate missing")
        }

        val fingerprints = signerCertificates.map { certificate ->
            MessageDigest.getInstance("SHA-256").digest(certificate)
                .joinToString("") { "%02x".format(it) }
        }
        return if (fingerprints.any { it.length != 64 }) {
            Result(false, "Invalid signer certificate")
        } else {
            Result(
                true,
                "Signed APK; debuggable=${applicationFlags and ApplicationInfo.FLAG_DEBUGGABLE != 0}"
            )
        }
    }
}
