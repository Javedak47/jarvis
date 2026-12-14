package com.jarvis.assistant.voice

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun tarBz2(vararg entries: Pair<String, String?>): File {
        val f = tmp.newFile("model.tar.bz2")
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { tar ->
            for ((name, content) in entries) {
                val bytes = content?.toByteArray() ?: ByteArray(0)
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = bytes.size.toLong() })
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
        return f
    }

    @Test
    fun unpacksKokoroLayoutWithoutTopFolder() {
        val archive = tarBz2(
            "kokoro-int8-en-v0_19/" to null,
            "kokoro-int8-en-v0_19/voices.bin" to "v",
            "kokoro-int8-en-v0_19/model.int8.onnx" to "m",
            "kokoro-int8-en-v0_19/espeak-ng-data/" to null,
            "kokoro-int8-en-v0_19/espeak-ng-data/en_dict" to "d",
        )
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("old.txt").writeText("stale") }
        ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2)
        assertEquals("v", target.resolve("voices.bin").readText())
        assertEquals("d", target.resolve("espeak-ng-data/en_dict").readText())
        assertFalse("old install replaced", target.resolve("old.txt").exists())
        assertFalse("staging cleaned up", File(tmp.root, "kokoro.new").exists())
        assertFalse("backup cleaned up", File(tmp.root, "kokoro.old").exists())
    }

    @Test
    fun rejectsPathTraversalAndPreservesExistingInstall() {
        val archive = tarBz2("top/../../evil.txt" to "x")
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("keep.txt").writeText("keep") }
        val failed = runCatching { ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2) }.isFailure
        assertTrue(failed)
        assertFalse(File(tmp.root.parentFile, "evil.txt").exists())
        assertEquals("keep", target.resolve("keep.txt").readText())
    }

    @Test
    fun resumesPartialArchiveUsingRangeAndInstallsIt() {
        val archive = tarBz2("top/" to null, "top/encoder.onnx" to "model-data")
        val bytes = archive.readBytes()
        val offset = bytes.size / 2
        val partial = File(tmp.root, "model.download").apply { writeBytes(bytes.copyOfRange(0, offset)) }
        val target = File(tmp.root, "installed-model")
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes $offset-${bytes.lastIndex}/${bytes.size}")
                .setBody(Buffer().write(bytes.copyOfRange(offset, bytes.size))),
        )
        server.start()
        try {
            ModelDownloader.downloadArchive(
                server.url("/model.tar.bz2").toString(),
                partial,
                target,
                {},
                ModelDownloader::openTarBz2,
            )
            val request = server.takeRequest()
            assertEquals("bytes=$offset-", request.getHeader("Range"))
            assertEquals("model-data", target.resolve("encoder.onnx").readText())
            assertFalse(partial.exists())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun rejectsMalformedOrIncompleteContentRangeBeforeAppendingBytes() {
        val archive = tarBz2("top/" to null, "top/encoder.onnx" to "model-data")
        val bytes = archive.readBytes()
        val offset = bytes.size / 2
        val partialBytes = bytes.copyOfRange(0, offset)
        val partial = File(tmp.root, "model.download").apply { writeBytes(partialBytes) }
        val target = File(tmp.root, "installed-model")
        val server = MockWebServer()
        // The end byte is deliberately short of the advertised total. A 206 must contain
        // the entire remaining interval; accepting a prefix could install a truncated archive.
        server.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Range", "bytes $offset-${bytes.lastIndex - 1}/${bytes.size}")
                .setBody(Buffer().write(bytes.copyOfRange(offset, bytes.size))),
        )
        server.start()
        try {
            val failed = runCatching {
                ModelDownloader.downloadArchive(
                    server.url("/model.tar.bz2").toString(),
                    partial,
                    target,
                    {},
                    ModelDownloader::openTarBz2,
                )
            }.isFailure
            assertTrue(failed)
            assertEquals(partialBytes.toList(), partial.readBytes().toList())
            assertFalse(target.exists())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun requiredModelFilesAreValidatedBeforeReplacingExistingInstall() {
        val archive = tarBz2("top/encoder.onnx" to "new-encoder")
        val target = File(tmp.root, "hindi").apply { mkdirs(); resolve("keep.txt").writeText("old") }
        val failed = runCatching {
            ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2, requiredFiles = setOf("encoder.onnx", "decoder.onnx"))
        }.isFailure
        assertTrue(failed)
        assertEquals("old", target.resolve("keep.txt").readText())
    }

    @Test
    fun checksumMismatchDiscardsDownloadAndKeepsOldModel() {
        val archive = tarBz2("top/" to null, "top/model.bin" to "new")
        val partial = File(tmp.root, "model.download")
        val target = File(tmp.root, "installed").apply { mkdirs(); resolve("old.bin").writeText("old") }
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(archive.readBytes().let { Buffer().write(it) }))
        server.start()
        try {
            val failed = runCatching {
                ModelDownloader.downloadArchive(
                    server.url("/model.tar.bz2").toString(),
                    partial,
                    target,
                    {},
                    ModelDownloader::openTarBz2,
                    expectedSha256 = "0000000000000000000000000000000000000000000000000000000000000000",
                )
            }.isFailure
            assertTrue(failed)
            assertEquals("old", target.resolve("old.bin").readText())
            assertFalse(partial.exists())
        } finally {
            server.shutdown()
        }
    }
}
