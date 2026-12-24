package com.dwip.podbox.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Tiny HTTP helper built on HttpURLConnection so the app pulls in no network library. */
object Net {

    private const val UA = "PodBox/1.0 (Android; +https://github.com/dwip-the-dev/podbox)"

    suspend fun getText(url: String, timeoutMs: Int = 25_000): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "*/*")
            }
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.bufferedReader().use(BufferedReader::readText)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun getBytes(url: String, timeoutMs: Int = 25_000): ByteArray? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.use { it.readBytes() }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Streams a URL into a local file, reporting progress 0..1. Returns the file when complete.
     * Used by the download manager so episodes can be played offline.
     */
    suspend fun downloadToFile(
        url: String,
        target: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 25_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", UA)
            }
            if (conn.responseCode !in 200..299) return@withContext false
            val total = conn.contentLengthLong
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".part")
            var written = 0L
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total > 0) onProgress((written.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            if (tmp.length() <= 0L) {
                tmp.delete()
                return@withContext false
            }
            if (target.exists()) target.delete()
            tmp.renameTo(target)
            onProgress(1f)
            true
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
        val boundary = "----PodBox" + System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            conn.outputStream.use { out ->
                val writer = out.writer()
                fields.forEach { (key, value) ->
                    writer.write("--$boundary\r\n")
                    writer.write("Content-Disposition: form-data; name=\"$key\"\r\n\r\n")
                    writer.write(value)
                    writer.write("\r\n")
                }
                writer.write("--$boundary\r\n")
                writer.write("Content-Disposition: form-data; name=\"$fileField\"; filename=\"audio\"\r\n")
                writer.write("Content-Type: application/octet-stream\r\n\r\n")
                writer.flush()
                file.inputStream().use { input -> input.copyTo(out) }
                out.write("\r\n--$boundary--\r\n".toByteArray())
                out.flush()
            }
            if (conn.responseCode !in 200..299) return@withContext null
            conn.inputStream.bufferedReader().use(BufferedReader::readText)
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun enc(s: String): String = try {
        URLEncoder.encode(s, "UTF-8")
    } catch (_: Throwable) {
        s
    }
}
