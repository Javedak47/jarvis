package com.jarvis.assistant.security

import android.content.pm.ApplicationInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIntegrityGuardTest {
    @Test
    fun rejectsDebuggableReleaseBuild() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = ApplicationInfo.FLAG_DEBUGGABLE,
            isDebugBuild = false,
            signerCertificates = listOf(byteArrayOf(1, 2, 3))
        )

        assertFalse(result.valid)
        assertTrue(result.reason.contains("debuggable"))
    }

    @Test
    fun rejectsMissingSignerMetadata() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = 0,
            isDebugBuild = false,
            signerCertificates = null
        )

        assertFalse(result.valid)
        assertTrue(result.reason.contains("signer certificate missing"))
    }

    @Test
    fun rejectsEmptySignerList() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = 0,
            isDebugBuild = false,
            signerCertificates = emptyList()
        )

        assertFalse(result.valid)
    }

    @Test
    fun acceptsSignedNonDebuggableReleaseBuild() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = 0,
            isDebugBuild = false,
            signerCertificates = listOf(byteArrayOf(1, 2, 3))
        )

        assertTrue(result.valid)
        assertTrue(result.reason.contains("debuggable=false"))
    }

    @Test
    fun allowsDebugBuildWhenSignerMetadataIsUnavailable() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = ApplicationInfo.FLAG_DEBUGGABLE,
            isDebugBuild = true,
            signerCertificates = null
        )

        assertTrue(result.valid)
        assertTrue(result.reason.contains("Debug build"))
    }

    @Test
    fun allowsDebuggableDebugBuildWhenSignerMetadataExists() {
        val result = AppIntegrityGuard.validate(
            applicationFlags = ApplicationInfo.FLAG_DEBUGGABLE,
            isDebugBuild = true,
            signerCertificates = listOf(byteArrayOf(4, 5, 6))
        )

        assertTrue(result.valid)
        assertTrue(result.reason.contains("debuggable=true"))
    }
}
