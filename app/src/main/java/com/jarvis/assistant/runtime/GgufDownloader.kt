package com.jarvis.assistant.runtime

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

/**
 * Downloads one large model file (a GGUF) safely: checks free storage first, resumes an interrupted download from
 * where it stopped, follows redirects only over HTTPS, and verifies the finished file (size, GGUF header and, when the
 * server publishes it, the SHA-256) before it is put in place. A file that is already complete is never downloaded again.
 * No Android classes, so it is unit-tested on the JVM. Call [download] from a background thread.
 */
class GgufDownloader(
    private val url: String,
    private val dest: File,
    /** Overrides what the server reports. */
    private val expectedSha256: String? = null,
    private val expectedSize: Long? = null,
    private val freeSpace: () -> Long = { (dest.absoluteFile.parentFile ?: File(".")).usableSpace },
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 30_000,
    private val maxAttempts: Int = 5,
    private val retryPauseMs: Long = 1500L,
) {
    sealed interface Result {
        data class Ok(val file: File, val alreadyPresent: Boolean) : Result
        data class Failed(val reason: String, val retryable: Boolean) : Result
        data object Cancelled : Result
    }

    private class Remote(val size: Long?, val sha256: String?)

    @Volatile private var cancelled = false
    private val connectionLock = Any()
    @Volatile private var activeConnection: HttpURLConnection? = null

    fun cancel() {
        cancelled = true
        synchronized(connectionLock) { activeConnection?.disconnect() }
    }

    private fun trackConnection(connection: HttpURLConnection) {
        synchronized(connectionLock) {
            if (cancelled) connection.disconnect() else activeConnection = connection
        }
    }

    private fun clearConnection(connection: HttpURLConnection) {
        synchronized(connectionLock) { if (activeConnection === connection) activeConnection = null }
    }

    private val part = File(dest.path + ".part")
    private val marker = File(dest.path + ".ok")

    /**
     * A size/header check alone cannot detect a same-length file replacement. Versioned markers
     * therefore retain the SHA-256 computed after the original download and re-hash the file
     * before treating it as already present. Legacy size-only markers are deliberately invalidated.
     */
    fun isComplete(): Boolean {
        return try {
        if (!dest.isFile || !marker.isFile || !hasGgufHeader(dest)) return false
        val fields = marker.readText().trim().split(':')
        if (fields.size != 3 || fields[0] != "v2") return false
        val size = fields[1].toLongOrNull() ?: return false
        val recordedSha = fields[2].lowercase()
        if (size != dest.length() || (expectedSize != null && size != expectedSize)) return false
        if (!recordedSha.matches(Regex("[0-9a-f]{64}"))) return false
        if (expectedSha256 != null && !recordedSha.equals(expectedSha256, ignoreCase = true)) return false
        sha256Of(dest).equals(recordedSha, ignoreCase = true)
        } catch (_: Exception) {
            false
        }
    }

    fun download(onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }, onPhase: (String) -> Unit = {}): Result {
        cancelled = false
        if (isComplete()) return Result.Ok(dest, alreadyPresent = true)
        dest.absoluteFile.parentFile?.mkdirs()

        onPhase("Checking the download")
        val remote = try { fetchRemote() } catch (e: IOException) { return Result.Failed("Can't reach the download server: ${e.message}", true) }
        val total = expectedSize ?: remote.size ?: return Result.Failed("The server did not say how big the file is.", true)
        if (total <= 0L) return Result.Failed("The server reported an invalid model size.", false)
        val shaValue = expectedSha256 ?: remote.sha256
        if (shaValue != null && !SHA256_PATTERN.matches(shaValue)) {
            return Result.Failed("The server or app supplied an invalid SHA-256 checksum.", false)
        }
        val sha = shaValue?.lowercase()

        val have = if (part.isFile) part.length() else 0L
        if (have > total && !part.delete()) return Result.Failed("Could not reset an oversized partial model file.", false)
        val remaining = total - (if (part.isFile) part.length() else 0L)
        val needed = if (remaining > Long.MAX_VALUE - SPACE_MARGIN) Long.MAX_VALUE else remaining + SPACE_MARGIN
        if (freeSpace() < needed) {
            return Result.Failed("Not enough storage: about ${needed / 1_000_000} MB free space is needed.", false)
        }

        var attempt = 0
        var lastError = "unknown error"
        while (attempt < maxAttempts) {
            if (cancelled) return Result.Cancelled
            attempt++
            onPhase("Downloading")
            try {
                if (!fetchInto(part, total, onProgress)) return Result.Cancelled
                break
            } catch (e: IOException) {
                lastError = e.message ?: e.javaClass.simpleName
                if (isStorageFailure(e)) {
                    return Result.Failed("Download stopped because device storage is full or insufficient ($lastError). Free space and retry.", false)
                }
                if (attempt >= maxAttempts) return Result.Failed("The download was interrupted ($lastError). It will resume from where it stopped.", true)
                onPhase("Connection lost, retrying")
                if (!pause(retryPauseMs * attempt)) return Result.Cancelled
            }
        }

        onPhase("Verifying")
        onProgress(total, total)
        if (part.length() != total) {
            part.delete()
            return Result.Failed("The downloaded file has the wrong size.", true)
        }
        if (!hasGgufHeader(part)) {
            part.delete()
            return Result.Failed("The downloaded file is not a model file.", true)
        }
        if (sha != null && sha256Of(part) != sha) {
            part.delete()
            return Result.Failed("The downloaded file is corrupted (checksum mismatch). Please try again.", true)
        }
        return installVerifiedFile()
    }

    // ---- network ----

    private fun open(target: String, method: String, rangeFrom: Long?): HttpURLConnection {
        var current = target
        repeat(MAX_REDIRECTS) {
            val u = URL(current)
            val local = u.host == "localhost" || u.host == "127.0.0.1"
            if (u.protocol != "https" && !local) throw IOException("Refusing a non-HTTPS download address")
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            c.requestMethod = method
            c.setRequestProperty("User-Agent", "JarvisAssistant")
            if (rangeFrom != null && rangeFrom > 0) c.setRequestProperty("Range", "bytes=$rangeFrom-")
            val code = c.responseCode
            if (code in intArrayOf(301, 302, 303, 307, 308)) {
                val next = c.getHeaderField("Location") ?: throw IOException("Redirect without a location")
                c.disconnect()
                current = URI(current).resolve(next).toString()
                return@repeat
            }
            return c
        }
        throw IOException("Too many redirects")
    }

    /** HEAD without following the first redirect: Hugging Face puts the file's size and SHA-256 on that response. */
    private fun fetchRemote(): Remote {
        var size: Long? = null
        var sha: String? = null
        val first = URL(url).openConnection() as HttpURLConnection
        try {
            val u = URL(url)
            if (u.protocol != "https" && u.host != "localhost" && u.host != "127.0.0.1") throw IOException("Refusing a non-HTTPS download address")
            first.instanceFollowRedirects = false
            first.connectTimeout = connectTimeoutMs
            first.readTimeout = readTimeoutMs
            first.requestMethod = "HEAD"
            first.setRequestProperty("User-Agent", "JarvisAssistant")
            first.responseCode
            val sizeHeader = first.getHeaderField("X-Linked-Size")
            size = sizeHeader?.toLongOrNull()
            if (sizeHeader != null && size == null) throw IOException("The server returned an invalid model size")
            sha = readSha256Header(first)
        } finally {
            first.disconnect()
        }
        if (size == null) {
            val c = open(url, "HEAD", null)
            try {
                if (c.responseCode !in 200..299) throw IOException("The server answered ${c.responseCode}")
                val lengthHeader = c.getHeaderField("Content-Length")
                size = lengthHeader?.toLongOrNull()
                if (lengthHeader != null && size == null) throw IOException("The server returned an invalid model size")
                if (sha == null) sha = readSha256Header(c)
            } finally {
                c.disconnect()
            }
        }
        return Remote(size, sha)
    }

    /** Returns false if cancelled. Throws IOException when the connection or range is invalid. */
    private fun fetchInto(target: File, total: Long, onProgress: (Long, Long) -> Unit): Boolean {
        var done = if (target.isFile) target.length() else 0L
        if (done == total) return true
        val requestedFrom = done
        val c = open(url, "GET", done)
        trackConnection(c)
        try {
            if (cancelled) return false
            val code = c.responseCode
            val responseBytes: Long
            if (code == 200) {
                if (done > 0) {
                    if (target.exists() && !target.delete()) throw IOException("Could not reset the partial model file")
                    done = 0
                }
                responseBytes = total
                val length = readContentLength(c)
                if (length != null && length != responseBytes) throw IOException("The server returned an unexpected Content-Length")
            } else if (code == 206) {
                if (requestedFrom <= 0) throw IOException("The server returned an unsolicited partial response")
                val range = c.getHeaderField("Content-Range")
                    ?: throw IOException("The server returned a partial response without Content-Range")
                val match = Regex("""^bytes (\d+)-(\d+)/(\d+)$""").matchEntire(range.trim())
                    ?: throw IOException("The server returned an invalid Content-Range")
                val start = match.groupValues[1].toLongOrNull()
                    ?: throw IOException("The server returned an overflowing Content-Range")
                val end = match.groupValues[2].toLongOrNull()
                    ?: throw IOException("The server returned an overflowing Content-Range")
                val remoteTotal = match.groupValues[3].toLongOrNull()
                    ?: throw IOException("The server returned an overflowing Content-Range")
                if (start != done || end < start || end >= remoteTotal || remoteTotal != total) {
                    throw IOException("The server resumed from an unexpected byte range")
                }
                responseBytes = end - start + 1
                val length = readContentLength(c)
                if (length != null && length != responseBytes) {
                    throw IOException("The response Content-Length does not match Content-Range")
                }
            } else {
                throw IOException("The server answered $code")
            }

            val responseStart = done
            var received = 0L
            RandomAccessFile(target, "rw").use { out ->
                out.seek(responseStart)
                c.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    var lastSpaceCheck = done
                    while (true) {
                        if (cancelled) return false
                        val n = input.read(buf)
                        if (n < 0) break
                        if (received > responseBytes - n) {
                            out.setLength(responseStart)
                            throw IOException("The server sent more bytes than its declared range")
                        }
                        out.write(buf, 0, n)
                        received += n
                        done += n
                        if (done - lastSpaceCheck >= SPACE_CHECK_INTERVAL || done == total) {
                            lastSpaceCheck = done
                            val remaining = (total - done).coerceAtLeast(0L)
                            val required = if (remaining > Long.MAX_VALUE - SPACE_MARGIN) Long.MAX_VALUE else remaining + SPACE_MARGIN
                            if (freeSpace() < required) throw IOException("Not enough storage remains to finish the model download")
                        }
                        if (done - lastReport >= 256 * 1024 || done == total) {
                            lastReport = done
                            onProgress(done, total)
                        }
                    }
                }
            }
            if (received != responseBytes) throw IOException("The response body length did not match its declared range")
        } finally {
            clearConnection(c)
            c.disconnect()
        }
        if (done < total) throw IOException("Connection closed before the full model was downloaded")
        if (done > total) throw IOException("The server sent more bytes than the model size")
        return true
    }

    private fun readContentLength(connection: HttpURLConnection): Long? {
        val raw = connection.getHeaderField("Content-Length") ?: return null
        val parsed = raw.toLongOrNull() ?: throw IOException("The server returned an invalid Content-Length")
        if (parsed < 0L) throw IOException("The server returned a negative Content-Length")
        return parsed
    }

    private fun readSha256Header(connection: HttpURLConnection): String? {
        val raw = connection.getHeaderField("X-Linked-ETag") ?: return null
        val value = raw.trim('"', ' ')
        if (!SHA256_PATTERN.matches(value)) throw IOException("The server returned an invalid SHA-256 checksum")
        return value.lowercase()
    }

    /** Preserve the previous verified model if installation or marker creation fails. */
    private fun installVerifiedFile(): Result {
        val backup = File(dest.path + ".bak")
        val markerBackup = File(marker.path + ".bak")
        val markerTemp = File(marker.path + ".tmp")
        backup.delete()
        markerBackup.delete()
        markerTemp.delete()

        val hadDest = dest.exists()
        if (hadDest && !dest.renameTo(backup)) return Result.Failed("Could not stage the previous model file.", false)
        val hadMarker = marker.exists()
        if (hadMarker && !marker.renameTo(markerBackup)) {
            if (hadDest) backup.renameTo(dest)
            return Result.Failed("Could not stage the previous model verification marker.", false)
        }
        if (!part.renameTo(dest)) {
            if (hadDest) backup.renameTo(dest)
            if (hadMarker) markerBackup.renameTo(marker)
            return Result.Failed("Could not install the verified model file; the previous model was restored.", false)
        }

        return try {
            val verifiedSha = sha256Of(dest)
            markerTemp.writeText("v2:${dest.length()}:$verifiedSha")
            if (!markerTemp.renameTo(marker)) throw IOException("Could not save the model verification marker")
            backup.delete()
            markerBackup.delete()
            Result.Ok(dest, alreadyPresent = false)
        } catch (e: Exception) {
            markerTemp.delete()
            dest.delete()
            marker.delete()
            val restoredDest = !hadDest || backup.renameTo(dest)
            val restoredMarker = !hadMarker || markerBackup.renameTo(marker)
            if (restoredDest && restoredMarker) {
                Result.Failed("Could not verify the new model file; the previous model was restored.", false)
            } else {
                Result.Failed("Model installation failed and the previous file could not be fully restored; backup files were retained.", false)
            }
        }
    }

    private fun pause(ms: Long): Boolean {
        var waited = 0L
        while (waited < ms) {
            if (cancelled) return false
            Thread.sleep(50)
            waited += 50
        }
        return true
    }

    companion object {
        private const val MAX_REDIRECTS = 6
        private const val SPACE_MARGIN = 64L * 1024 * 1024
        private const val SPACE_CHECK_INTERVAL = 256L * 1024
        private val SHA256_PATTERN = Regex("[0-9a-fA-F]{64}")

        internal fun isStorageFailure(error: IOException): Boolean {
            var current: Throwable? = error
            while (current != null) {
                val message = current.message.orEmpty().lowercase()
                if ("enospc" in message || "no space left" in message || "errno 28" in message ||
                    "not enough storage" in message || "insufficient storage" in message) return true
                current = current.cause
            }
            return false
        }

        fun hasGgufHeader(f: File): Boolean = try {
            f.inputStream().use { s -> val h = ByteArray(4); s.read(h) == 4 && String(h, Charsets.US_ASCII) == "GGUF" }
        } catch (_: IOException) {
            false
        }

        fun sha256Of(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s ->
                val buf = ByteArray(1 shl 20)
                while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
