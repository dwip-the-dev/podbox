package com.dwip.podbox.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

/** Tiny HTTP helper built on HttpURLConnection so the app pulls in no network library. */
object Net {

    private const val UA = "PodBox/1.0 (Android; +https://github.com/dwip-the-dev/podbox)"

    suspend fun getText(url: String, timeoutMs: Int = 25_000): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            currentCoroutineContext().ensureActive()
            conn = openFollowing(url, timeoutMs) ?: return@withContext null
            conn.inputStream.bufferedReader(charsetFrom(conn.contentType)).use(BufferedReader::readText)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun getBytes(url: String, timeoutMs: Int = 25_000): ByteArray? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            currentCoroutineContext().ensureActive()
            conn = openFollowing(url, timeoutMs) ?: return@withContext null
            conn.inputStream.use { it.readBytes() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Opens a connection and follows redirects manually so cross-protocol hops
     * (http -> https, common in podcast feeds) work on Android.
     */
    private fun openFollowing(url: String, timeoutMs: Int): HttpURLConnection? {
        var current = url
        if (runCatching { java.net.URL(current).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return null
        var hops = 0
        while (hops <= 12) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, audio/*, */*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) return null
                current = URL(URL(current), location).toString()
                if (runCatching { java.net.URL(current).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return null
                hops++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                return null
            }
            return conn
        }
        return null
    }

    /**
     * Streams a URL into a local file, reporting progress 0..1. Returns the file when complete.
     * Used by the download manager so episodes can be played offline.
     */
    /**
     * Streams a URL into a local file with resume-on-interrupt and integrity checks so large
     * (1+ hour) episodes finish reliably instead of silently truncating.
     */
    suspend fun downloadToFile(
        url: String,
        target: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        if (runCatching { java.net.URL(url).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext false
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".part")
        var ignoreRange = false
        for (attempt in 0 until 5) {
            currentCoroutineContext().ensureActive()
            var conn: HttpURLConnection? = null
            try {
                var existing = tmp.length().coerceAtLeast(0L)
                // Resolve redirects first so the Range header can be applied on the final host.
                var current = url
                var hops = 0
                while (hops <= 12) {
                    conn = (URL(current).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 30_000
                        readTimeout = 180_000
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("User-Agent", UA)
                        setRequestProperty("Accept", "audio/*, application/octet-stream, */*")
                        if (existing > 0 && !ignoreRange) setRequestProperty("Range", "bytes=$existing-")
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")
                        conn.disconnect()
                        conn = null
                        if (location.isNullOrBlank()) return@withContext false
                        current = URL(URL(current), location).toString()
                        if (runCatching { java.net.URL(current).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext false
                        hops++
                        continue
                    }
                    break
                }
                val c = conn ?: return@withContext false
                if (c.responseCode == 416) {
                    // The partial file no longer matches the resource; restart without Range.
                    tmp.delete()
                    existing = 0L
                    ignoreRange = true
                    continue
                }
                if (c.responseCode !in 200..299) return@withContext false
                val contentRange = c.getHeaderField("Content-Range")
                val rangeStart = contentRange?.substringAfter("bytes ")?.substringBefore('-')?.toLongOrNull()
                // Appending bytes from a different offset would silently corrupt the audio file.
                var appending = c.responseCode == 206 && existing > 0 &&
                    (rangeStart == null || rangeStart == existing)
                if (!appending) {
                    if (rangeStart != null && rangeStart != existing) ignoreRange = true
                    tmp.delete()
                    existing = 0L
                }
                val rangeTotal = contentRange?.substringAfter('/')?.toLongOrNull() ?: -1L
                val total = if (rangeTotal > 0) rangeTotal
                else (existing + c.contentLengthLong).takeIf { it > 0 } ?: -1L

                c.inputStream.use { input ->
                    java.io.FileOutputStream(tmp, appending).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var written = existing
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                        }
                        output.flush()
                    }
                }
                currentCoroutineContext().ensureActive()
                if (tmp.length() <= 0L) return@withContext false
                if (total > 0 && tmp.length() != total) {
                    // Truncated stream — keep the partial file for resume on the next attempt.
                    continue
                }
                if (target.exists() && !target.delete()) return@withContext false
                if (!tmp.renameTo(target)) return@withContext false
                onProgress(1f)
                return@withContext true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Retry with resume from whatever was written.
            } finally {
                conn?.disconnect()
            }
        }
        false
    }

    /** Streams at most [maxBytes] of a URL (using a Range request when supported). */
    suspend fun downloadPartial(
        url: String,
        target: File,
        maxBytes: Long,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        if (runCatching { java.net.URL(url).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext false
        var conn: HttpURLConnection? = null
        try {
            var current = url
            var hops = 0
            while (hops <= 12) {
                currentCoroutineContext().ensureActive()
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 25_000
                    readTimeout = 60_000
                    instanceFollowRedirects = false
                    useCaches = false
                    setRequestProperty("User-Agent", UA)
                    setRequestProperty("Accept", "audio/*, application/octet-stream, */*")
                    if (maxBytes > 0) setRequestProperty("Range", "bytes=0-${maxBytes - 1}")
                }
                val active = conn ?: return@withContext false
                val code = active.responseCode
                if (code in 300..399) {
                    val location = active.getHeaderField("Location")
                    active.disconnect()
                    conn = null
                    if (location.isNullOrBlank()) return@withContext false
                    current = URL(URL(current), location).toString()
                    if (runCatching { java.net.URL(current).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext false
                    hops++
                    continue
                }
                break
            }
            val c = conn ?: return@withContext false
            if (c.responseCode !in 200..299) return@withContext false
            val total = minOf(c.contentLengthLong.takeIf { it > 0 } ?: maxBytes, maxBytes)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".part")
            var written = 0L
            c.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (written < maxBytes) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        val take = minOf(read.toLong(), maxBytes - written).toInt()
                        output.write(buffer, 0, take)
                        written += take
                        if (total > 0) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (tmp.length() <= 0L) {
                tmp.delete()
                return@withContext false
            }
            if (target.exists() && !target.delete()) return@withContext false
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return@withContext false
            }
            onProgress(1f)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Uploads a local file as multipart/form-data and returns the response body.
     * Used by the free Whisper endpoints (Groq / OpenAI-compatible) that answer in VTT.
     */
    suspend fun postFileMultipart(
        url: String,
        file: File,
        fileField: String = "file",
        fields: Map<String, String> = emptyMap(),
        extraHeaders: Map<String, String> = emptyMap(),
        timeoutMs: Int = 300_000,
    ): String? = withContext(Dispatchers.IO) {
        if (runCatching { java.net.URL(url).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext null
        val boundary = "----PodBox" + System.currentTimeMillis()
        val originalHost = runCatching { URL(url).host }.getOrNull()
        val ext = when {
            file.name.endsWith(".mp3", true) -> "mp3"
            file.name.endsWith(".ogg", true) -> "ogg"
            file.name.endsWith(".wav", true) -> "wav"
            file.name.endsWith(".m4a", true) -> "m4a"
            file.name.endsWith(".flac", true) -> "flac"
            file.name.endsWith(".webm", true) -> "webm"
            else -> "mp3"
        }
        val mime = when (ext) {
            "ogg" -> "audio/ogg"
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "flac" -> "audio/flac"
            "webm" -> "audio/webm"
            else -> "audio/mpeg"
        }
        var current = url
        var hops = 0
        var conn: HttpURLConnection? = null
        while (hops <= 12) {
            currentCoroutineContext().ensureActive()
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    useCaches = false
                    connectTimeout = 30_000
                    readTimeout = timeoutMs
                    doOutput = true
                    setRequestProperty("User-Agent", UA)
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                    // Never forward credentials (e.g. an API key) to a different host on redirect.
                    if (runCatching { URL(current).host }.getOrNull().equals(originalHost, ignoreCase = true)) {
                        extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
                    }
                }
                conn.outputStream.use { out ->
                    val writer = out.writer(Charsets.UTF_8)
                    fields.forEach { (key, value) ->
                        writer.write("--$boundary\r\n")
                        writer.write("Content-Disposition: form-data; name=\"$key\"\r\n\r\n")
                        writer.write(value)
                        writer.write("\r\n")
                    }
                    writer.write("--$boundary\r\n")
                    writer.write("Content-Disposition: form-data; name=\"$fileField\"; filename=\"audio.$ext\"\r\n")
                    writer.write("Content-Type: $mime\r\n\r\n")
                    writer.flush()
                    file.inputStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                    out.write("\r\n--$boundary--\r\n".toByteArray())
                    out.flush()
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    conn = null
                    if (location.isNullOrBlank()) return@withContext null
                    current = URL(URL(current), location).toString()
                    if (runCatching { java.net.URL(current).protocol }.getOrNull()?.lowercase() !in setOf("http", "https")) return@withContext null
                    hops++
                    continue
                }
                if (code !in 200..299) return@withContext null
                return@withContext conn.inputStream.bufferedReader(Charsets.UTF_8).use(BufferedReader::readText)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return@withContext null
            } finally {
                conn?.disconnect()
            }
        }
        null
    }

    fun enc(s: String): String = try {
        URLEncoder.encode(s, Charsets.UTF_8.name())
    } catch (_: Throwable) {
        s
    }

    private fun charsetFrom(contentType: String?): Charset {
        if (contentType.isNullOrBlank()) return Charsets.UTF_8
        val idx = contentType.indexOf("charset=", ignoreCase = true)
        if (idx < 0) return Charsets.UTF_8
        val name = contentType
            .substring(idx + "charset=".length)
            .substringBefore(';')
            .trim()
            .removeSurrounding("\"")
        return runCatching { Charset.forName(name) }.getOrNull() ?: Charsets.UTF_8
    }
}
