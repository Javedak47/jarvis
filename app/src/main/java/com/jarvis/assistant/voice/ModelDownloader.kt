package com.jarvis.assistant.voice

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Downloads and unpacks the on-device voice models. */
object ModelDownloader {

    fun downloadWakeWord(context: Context, progress: (Int) -> Unit) {
        download(context, WakeModel.URL, WakeModel.dir(context), progress, ::openTarBz2)
        prune(WakeModel.dir(context), WakeModel.KEEP_FILES)
    }

    fun downloadSpeech(context: Context, progress: (Int) -> Unit) {
        download(context, SpeechModel.URL, SpeechModel.dir(context), progress, ::openTarBz2)
        prune(SpeechModel.dir(context), SpeechModel.KEEP_FILES)
    }

    fun downloadHindiSpeech(context: Context, progress: (Int) -> Unit) {
        val target = HindiSpeechModel.dir(context)
        val partial = File(context.cacheDir, target.name + ".download")
        downloadArchive(HindiSpeechModel.URL, partial, target, progress, ::openTarBz2, requiredFiles = HindiSpeechModel.KEEP_FILES)
        prune(target, HindiSpeechModel.KEEP_FILES)
        if (!HindiSpeechModel.isInstalled(context)) throw IOException("Hindi model files are incomplete")
    }

    internal fun prune(dir: File, keep: Set<String>) =
        dir.walkBottomUp().filter { it != dir && it.name !in keep }.forEach { it.delete() }

    fun downloadKokoro(context: Context, progress: (Int) -> Unit) =
        download(context, Kokoro.MODEL_URL, Kokoro.modelDir(context), progress, ::openTarBz2)

    private fun download(
        context: Context,
        url: String,
        target: File,
        progress: (Int) -> Unit,
        open: (InputStream) -> ArchiveInputStream<*>,
    ) {
        val partial = File(context.cacheDir, target.name + ".download")
        downloadArchive(url, partial, target, progress, open)
    }

    /**
     * Resumes a partial archive with HTTP Range. A server that ignores Range (HTTP 200) safely
     * restarts from byte zero. A 206 response must describe the exact requested byte interval
     * and a known complete archive length; malformed or inconsistent ranges are rejected before
     * any bytes are appended. expectedSha256 must come from a trusted, separately verified model
     * manifest; it is optional until upstream publishes stable checksums for these model archives.
     */
    internal fun downloadArchive(
        url: String,
        partial: File,
        target: File,
        progress: (Int) -> Unit,
        open: (InputStream) -> ArchiveInputStream<*>,
        client: OkHttpClient = OkHttpClient(),
        expectedSha256: String? = null,
        requiredFiles: Set<String> = emptySet(),
    ) {
        partial.parentFile?.mkdirs()
        val offset = partial.length()
        val request = Request.Builder().url(url).apply {
            if (offset > 0L) header("Range", "bytes=$offset-")
        }.build()

        client.newCall(request).execute().use { response ->
            val append = offset > 0L && response.code == 206
            if (response.code == 206 && offset == 0L) {
                throw IOException("Unexpected partial response without a Range request")
            }
            val body = response.body ?: throw IOException("Empty download")
            var expectedLength: Long? = null
            if (append) {
                val contentRange = response.header("Content-Range")
                    ?: throw IOException("Missing partial-download Content-Range")
                val match = CONTENT_RANGE.matchEntire(contentRange)
                    ?: throw IOException("Invalid partial-download Content-Range")
                val start = match.groupValues[1].toLongOrNull()
                    ?: throw IOException("Invalid partial-download range start")
                val end = match.groupValues[2].toLongOrNull()
                    ?: throw IOException("Invalid partial-download range end")
                val total = match.groupValues[3].toLongOrNull()
                    ?: throw IOException("Invalid partial-download total length")
                if (start != offset || end < start || total <= end) {
                    throw IOException("Partial-download Content-Range does not match the requested offset")
                }
                val rangeLength = end - start + 1L
                val bodyLength = body.contentLength()
                if (bodyLength >= 0L && bodyLength != rangeLength) {
                    throw IOException("Partial-download body length does not match Content-Range")
                }
                if (end != total - 1L) {
                    throw IOException("Partial-download response did not contain the complete remaining range")
                }
                expectedLength = total
            } else if (offset > 0L && response.code == 200) {
                // The server does not support ranges. Discard the partial file and restart cleanly.
                partial.delete()
            } else if (response.code == 416) {
                partial.delete()
                throw IOException("Server rejected resume range; retry the download")
            } else if (!response.isSuccessful) {
                throw IOException("Download failed: HTTP ${response.code}")
            } else if (response.code != 200 && response.code != 206) {
                throw IOException("Unexpected download response: HTTP ${response.code}")
            }

            val startLength = if (append) offset else 0L
            if (expectedLength == null) {
                expectedLength = body.contentLength().takeIf { it >= 0L }?.let { startLength + it }
            }
            body.byteStream().use { input ->
                FileOutputStream(partial, append).buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = startLength
                    var lastPercent = -1
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        written += count
                        val percent = expectedLength?.takeIf { it > 0L }
                            ?.let { (written * 90L / it).toInt().coerceIn(0, 90) } ?: 0
                        if (percent != lastPercent) {
                            lastPercent = percent
                            progress(percent)
                        }
                    }
                }
            }
            if (expectedLength != null && partial.length() != expectedLength) {
                throw IOException("Incomplete model download: expected $expectedLength bytes, received ${partial.length()}")
            }
        }

        if (!expectedSha256.isNullOrBlank()) {
            val actual = sha256(partial)
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                partial.delete()
                throw IOException("Model checksum mismatch; download discarded")
            }
        }

        try {
            unpack(partial, target, open, requiredFiles)
        } finally {
            partial.delete()
        }
        progress(100)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Unpacks [file] into [target], dropping the archive's top-level folder. */
    internal fun unpack(file: File, target: File, open: (InputStream) -> ArchiveInputStream<*>, requiredFiles: Set<String> = emptySet()) {
        val parent = target.parentFile ?: throw IOException("Model target has no parent directory")
        if (!parent.exists() && !parent.mkdirs()) throw IOException("Could not create model directory")
        val staging = File(parent, target.name + ".new").apply { deleteRecursively(); mkdirs() }
        val backup = File(parent, target.name + ".old")
        // Recover a previous install if the process died between the two directory renames.
        if (!target.exists() && backup.exists() && !backup.renameTo(target)) {
            throw IOException("Could not recover previous model installation")
        }
        val root = staging.canonicalPath + File.separator
        try {
            open(file.inputStream()).use { archive ->
                while (true) {
                    val entry = archive.nextEntry ?: break
                    val relative = entry.name.substringAfter('/', "")
                    if (relative.isEmpty()) continue
                    val output = File(staging, relative)
                    if (!output.canonicalPath.startsWith(root)) {
                        throw IOException("Bad archive entry ${entry.name}")
                    }
                    if (entry.isDirectory) output.mkdirs()
                    else {
                        output.parentFile?.mkdirs()
                        output.outputStream().use { archive.copyTo(it) }
                    }
                }
            }

            if (staging.listFiles().isNullOrEmpty()) throw IOException("Downloaded archive contains no model files")
            val missing = requiredFiles.filter { name -> !File(staging, name).let { it.isFile && it.length() > 0L } }
            if (missing.isNotEmpty()) throw IOException("Downloaded model is missing required files: ${missing.joinToString()}")
            // Keep the previous installation until the staged model has been completely unpacked.
            backup.deleteRecursively()
            val hadTarget = target.exists()
            if (hadTarget && !target.renameTo(backup)) throw IOException("Could not preserve existing model")
            if (!staging.renameTo(target)) {
                if (hadTarget) backup.renameTo(target)
                throw IOException("Could not install model")
            }
            backup.deleteRecursively()
        } finally {
            staging.deleteRecursively()
            // Recover the old model if an install error happened after moving it aside.
            if (!target.exists() && backup.exists()) backup.renameTo(target)
        }
    }

    internal fun openTarBz2(input: InputStream): ArchiveInputStream<*> =
        TarArchiveInputStream(BZip2CompressorInputStream(input.buffered()))

    private val CONTENT_RANGE = Regex("^bytes (\\d+)-(\\d+)/(\\d+)$")
}
