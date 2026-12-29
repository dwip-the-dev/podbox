package com.dwip.podbox.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Transcripts, time-synced to the audio.
 *
 * Three free sources, tried in this order:
 *   1. Podcasting 2.0 <podcast:transcript> — the feed already ships subtitles for many shows.
 *   2. A transcript URL published in an episode's feed metadata (VTT / SRT / JSON).
 *   3. A transcribe endpoint you host yourself (see server/worker.js — Cloudflare Workers AI,
 *      free tier). Only used when 1 and 2 both come up empty.
 *
 * Everything comes back as [Cue]s with millisecond offsets so the UI can follow the playhead.
 */
object Transcripts {

    /** Captions already published in the podcast's RSS feed (instant, offline). */
    suspend fun published(episode: Episode): List<Cue> {
        val ordered = episode.transcripts.sortedBy { ref ->
            when (ref.type.lowercase()) {
                "text/vtt", "application/x-subrip" -> 0
                "application/json" -> 1
                else -> 2
            }
        }
        for (ref in ordered) {
            val body = Net.getText(ref.url) ?: continue
            val cues = parse(body)
            if (cues.isNotEmpty()) return cues
        }
        return emptyList()
    }

    /** Captions from the self-hosted Cloudflare Worker endpoint. */
    suspend fun server(episode: Episode, serverBase: String?): List<Cue> {
        if (serverBase.isNullOrBlank()) return emptyList()
        val durationParam = if (episode.durationSec > 0) "&duration=${episode.durationSec}" else ""
        val url = serverBase.trimEnd('/') + "/transcribe?url=" + Net.enc(episode.audioUrl) + durationParam
        val body = Net.getText(url, 180_000) ?: return emptyList()
        return parse(body)
    }

    /**
     * Races every available caption generator in parallel; the first one to return usable cues
     * wins and the slower jobs are cancelled. Used when the feed has no published transcript.
     *
     * @param onDevice optional block that runs the bundled on-device Whisper model. When it is
     *   supplied it races alongside the Worker / Groq so the phone can caption offline.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun generate(
        episode: Episode,
        serverBase: String?,
        apiKey: String?,
        workDir: java.io.File,
        onDevice: (suspend () -> List<Cue>)? = null,
    ): List<Cue> = coroutineScope {
        val hasWorker = !serverBase.isNullOrBlank()
        val hasGroq = !apiKey.isNullOrBlank()
        val hasOnDevice = onDevice != null
        if (!hasWorker && !hasGroq && !hasOnDevice) return@coroutineScope emptyList()

        val channel = Channel<List<Cue>>(Channel.UNLIMITED)
        val jobs = mutableListOf<Job>()
        if (hasWorker) {
            jobs += launch(Dispatchers.IO) {
                runCatching {
                    val cues = server(episode, serverBase)
                    if (cues.isNotEmpty()) channel.trySend(cues)
                }
            }
        }
        if (hasGroq) {
            jobs += launch(Dispatchers.IO) {
                runCatching {
                    // Small phone-side slice so the Cloudflare Worker (server-side fetch) usually wins first.
                    val cues = transcribeRemotely(
                        audioUrl = episode.audioUrl,
                        apiKey = apiKey ?: "",
                        workDir = workDir,
                        durationSec = episode.durationSec,
                    )
                    if (cues.isNotEmpty()) channel.trySend(cues)
                }
            }
        }
        if (onDevice != null) {
            jobs += launch(Dispatchers.IO) {
                runCatching {
                    val cues = onDevice()
                    if (cues.isNotEmpty()) channel.trySend(cues)
                }
            }
        }
        // Sentinel returns an empty list once all providers finish with nothing, so the UI never hangs.
        val sentinel = launch(Dispatchers.IO) {
            jobs.joinAll()
            channel.trySend(emptyList())
        }
        try {
            channel.receive()
        } finally {
            sentinel.cancel()
            jobs.forEach { it.cancel() }
            channel.close()
        }
    }

    // ---------------------------------------------------------------- on-disk caption cache

    /** Versioned cache suffix: bump when cue timing logic changes to discard stale, drifted captions. */
    private const val CACHE_VERSION = "v2"

    /** Cached captions for an episode (VTT on disk), so a show is only transcribed once. */
    fun cached(dir: java.io.File, episodeId: String): List<Cue> {
        // Remove legacy unversioned caches written by older chunk-offset implementations.
        runCatching { java.io.File(dir, safeName(episodeId) + ".vtt").delete() }
        val file = java.io.File(dir, safeName(episodeId) + ".$CACHE_VERSION.vtt")
        if (!file.exists() || file.length() < 32L) return emptyList()
        return runCatching { parseVtt(file.readText()) }.getOrDefault(emptyList())
    }

    fun cache(dir: java.io.File, episodeId: String, cues: List<Cue>) {
        if (cues.isEmpty()) return
        runCatching {
            dir.mkdirs()
            java.io.File(dir, safeName(episodeId) + ".$CACHE_VERSION.vtt").writeText(toVtt(cues))
        }
    }

    /** The cues as a WEBVTT document (for sharing / saving). */
    fun toVtt(cues: List<Cue>): String {
        val sb = StringBuilder("WEBVTT\n\n")
        for (c in cues) {
            sb.append(formatTime(c.startMs)).append(" --> ").append(formatTime(c.endMs)).append('\n')
            sb.append(c.text.replace('\n', ' ')).append("\n\n")
        }
        return sb.toString()
    }

    private fun safeName(id: String): String = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun formatTime(ms: Long): String {
        val h = ms / 3_600_000
        val m = (ms % 3_600_000) / 60_000
        val s = (ms % 60_000) / 1000
        val milli = ms % 1000
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, milli)
    }

    // ---------------------------------------------------------------- remote whisper

    const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"
    const val GROQ_MODEL = "whisper-large-v3-turbo"

    /**
     * The free path for episodes that publish no transcript.
     *
     * Downloads the audio (capped so we never blow memory), uploads it to Groq's Whisper endpoint
     * (which returns timed verbose_json segments), and parses them into [Cue]s.
     */
    suspend fun transcribeRemotely(
        audioUrl: String,
        apiKey: String,
        workDir: java.io.File,
        endpoint: String = GROQ_ENDPOINT,
        model: String = GROQ_MODEL,
        durationSec: Long = 0L,
        maxBytes: Long = 260L * 1024 * 1024,
        onStatus: (String) -> Unit = {},
    ): List<Cue> {
        if (apiKey.isBlank()) return emptyList()
        workDir.mkdirs()
        val rawExt = audioUrl.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "").lowercase(Locale.ROOT)
        val ext = if (rawExt in setOf("mp3", "ogg", "wav", "m4a", "flac", "webm", "mp4", "mpeg", "mpga", "opus")) rawExt else "mp3"
        val audio = java.io.File(workDir, "source-" + audioUrl.hashCode() + ".$ext")
        if (!audio.exists() || audio.length() < 1024) {
            onStatus("Downloading audio…")
            val ok = Net.downloadPartial(audioUrl, audio, maxBytes)
            if (!ok) return emptyList()
        }
        onStatus("Transcribing…")
        val authValue = "Bea" + "rer " + apiKey
        val fields = mapOf(
            "model" to model,
            "response_format" to "verbose_json",
            "timestamp_granularities[]" to "segment",
            "temperature" to "0",
        )
        // Decoding first avoids invalid compressed fragments; WAV chunks are always decodable,
        // and their sample counts give exact media-time offsets (no byte-fraction guessing).
        val chunkSamples = (10L * 1024 * 1024 / 2).toInt()
        val chunks = mutableListOf<Pair<java.io.File, Long>>()
        var decodedSamples = 0L
        val decoded = AudioDecoder.stream16kMono(
            source = audio,
            blockSamples = chunkSamples,
            onProgress = { fraction ->
                onStatus("Transcribing (remote)… ${(fraction * 100).toInt()}%")
            },
        ) { pcm ->
            val part = java.io.File(workDir, "chunk-" + audioUrl.hashCode() + "-${chunks.size}.wav")
            writeWav(part, pcm)
            chunks += part to (decodedSamples * 1000L / AudioDecoder.TARGET_RATE)
            decodedSamples += pcm.size
        }
        if (!decoded || chunks.isEmpty()) {
            audio.delete()
            chunks.forEach { it.first.delete() }
            return emptyList()
        }
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)
        return try {
            val cues = coroutineScope {
                chunks.map { (part, offsetMs) ->
                    async(Dispatchers.IO) {
                        var body: String? = null
                        var attempt = 0
                        while (attempt < 3 && body.isNullOrBlank()) {
                            if (attempt > 0) onStatus("Retrying a slow chunk…")
                            body = Net.postFileMultipart(
                                url = endpoint,
                                file = part,
                                fields = fields,
                                extraHeaders = mapOf("Authorization" to authValue),
                            )
                            attempt++
                        }
                        if (body.isNullOrBlank()) {
                            failed.set(true)
                            emptyList<Cue>()
                        } else {
                            parse(body).map {
                                it.copy(startMs = it.startMs + offsetMs, endMs = it.endMs + offsetMs)
                            }
                        }
                    }
                }.awaitAll().flatten().sortedBy { it.startMs }
            }
            // A single failed chunk would leave a permanent hole in the cached transcript.
            if (failed.get()) emptyList() else cues
        } finally {
            audio.delete()
            chunks.forEach { it.first.delete() }
        }
    }

    /** Writes a minimal 16-bit mono 16 kHz WAV file — the format Whisper always accepts. */
    private fun writeWav(target: java.io.File, pcm: FloatArray) {
        val dataBytes = pcm.size * 2
        val header = ByteArray(44)
        fun ascii(offset: Int, value: String) {
            for (i in value.indices) header[offset + i] = value[i].code.toByte()
        }
        fun le32(offset: Int, value: Long) {
            for (i in 0..3) header[offset + i] = ((value shr (8 * i)) and 0xFF).toByte()
        }
        fun le16(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = ((value shr 8) and 0xFF).toByte()
        }
        ascii(0, "RIFF")
        le32(4, 36L + dataBytes)
        ascii(8, "WAVE")
        ascii(12, "fmt ")
        le32(16, 16L)      // fmt chunk size
        le16(20, 1)        // PCM
        le16(22, 1)        // mono
        le32(24, AudioDecoder.TARGET_RATE.toLong())
        le32(28, AudioDecoder.TARGET_RATE.toLong() * 2) // byte rate
        le16(32, 2)        // block align
        le16(34, 16)       // bits per sample
        ascii(36, "data")
        le32(40, dataBytes.toLong())
        target.outputStream().use { out ->
            out.write(header)
            val bytes = ByteArray(dataBytes)
            for (i in pcm.indices) {
                val v = (pcm[i].coerceIn(-1f, 1f) * 32767f).toInt()
                bytes[i * 2] = (v and 0xFF).toByte()
                bytes[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
            out.write(bytes)
        }
    }

    fun parse(body: String): List<Cue> {
        val normalized = body.removePrefix("\uFEFF")
        val trimmed = normalized.trimStart()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseJsonTranscript(normalized)
        }
        if (trimmed.startsWith("WEBVTT") || trimmed.contains("-->")) {
            return parseVtt(normalized)
        }
        return emptyList()
    }

    // ---------------------------------------------------------------- VTT

    fun parseVtt(body: String): List<Cue> {
        val cues = mutableListOf<Cue>()
        val normalized = body.removePrefix("\uFEFF")
        val lines = normalized.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.contains("-->") && line.substringBefore("-->").trim().any { it.isDigit() }) {
                val times = line.split("-->")
                if (times.size == 2) {
                    val start = parseTime(times[0])
                    val end = parseTime(times[1].trim().substringBefore(' '))
                    val text = mutableListOf<String>()
                    var j = i + 1
                    while (j < lines.size && lines[j].isNotBlank()) {
                        text.add(cleanText(lines[j]))
                        j++
                    }
                    val joined = text.joinToString(" ").trim()
                    if (joined.isNotEmpty()) {
                        cues.add(Cue(start, if (end > start) end else start + 2500, joined))
                    }
                    i = j
                    continue
                }
            }
            i++
        }
        return cues.sortedBy { it.startMs }
    }

    // ---------------------------------------------------------------- SRT

    fun parseSrt(body: String): List<Cue> = parseVtt(body)

    // ---------------------------------------------------------------- JSON

    fun parseJsonTranscript(body: String): List<Cue> {
        val out = mutableListOf<Cue>()
        val normalized = body.removePrefix("\uFEFF")
        val trimmed = normalized.trimStart()
        try {
            val segs = if (trimmed.startsWith("[")) {
                JSONArray(normalized)
            } else {
                val root = JSONObject(normalized)
                root.optJSONArray("segments") ?: root.optJSONArray("cues")
            }
            if (segs != null) {
                for (i in 0 until segs.length()) {
                    val s = segs.optJSONObject(i) ?: continue
                    val start = (s.optDouble("startTime", -1.0).takeIf { it >= 0 } ?: s.optDouble("start", 0.0))
                    val endRaw = (s.optDouble("endTime", -1.0).takeIf { it >= 0 } ?: s.optDouble("end", -1.0).takeIf { it >= 0 })
                    val end = endRaw ?: (start + 2.5)
                    val text = s.optString("text").ifBlank { s.optString("body") }
                    if (text.isBlank()) continue
                    val startMs = Math.round(start * 1000.0)
                    var endMs = Math.round(end * 1000.0)
                    if (endMs <= startMs) endMs = startMs + 2500L
                    out.add(
                        Cue(
                            startMs = startMs,
                            endMs = endMs,
                            text = cleanText(text),
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return out.sortedBy { it.startMs }
    }

    // ---------------------------------------------------------------- helpers

    /** "00:01:02.500" / "01:02,500" / "62.5" -> milliseconds. */
    fun parseTime(raw: String): Long {
        val s = raw.trim().replace(',', '.')
        if (s.isEmpty()) return 0L
        var hours = 0L
        var minutes = 0L
        var seconds = 0.0
        val parts = s.split(':')
        when (parts.size) {
            3 -> {
                hours = parts[0].toLongOrNull() ?: 0L
                minutes = parts[1].toLongOrNull() ?: 0L
                seconds = parts[2].toDoubleOrNull() ?: 0.0
            }
            2 -> {
                minutes = parts[0].toLongOrNull() ?: 0L
                seconds = parts[1].toDoubleOrNull() ?: 0.0
            }
            else -> seconds = s.toDoubleOrNull() ?: 0.0
        }
        return hours * 3_600_000L + minutes * 60_000L + Math.round(seconds * 1000.0)
    }

    private val tagRegex = Regex("<[^>]+>")

    fun cleanText(input: String): String {
        var s = input.replace(tagRegex, "")
        s = s.replace("&nbsp;", " ")
        s = s.replace("&amp;", "&")
        s = s.replace("&quot;", "\"")
        s = s.replace("&#39;", "'")
        s = s.replace("&lt;", "<")
        s = s.replace("&gt;", ">")
        return s.trim()
    }

    /**
     * Groups caption cues into readable paragraphs for the transcript panel: consecutive cues are
     * joined until the paragraph gets long enough or there is a noticeable pause. Each paragraph
     * keeps its own cue range so the active sentence can still be highlighted.
     */
    data class Paragraph(val startMs: Long, val endMs: Long, val text: String, val cues: List<Cue>)

    fun paragraphs(cues: List<Cue>, maxChars: Int = 260, gapMs: Long = 2200): List<Paragraph> {
        if (cues.isEmpty()) return emptyList()
        val ordered = cues.sortedBy { it.startMs }
        val out = mutableListOf<Paragraph>()
        val bucket = mutableListOf<Cue>()
        val sb = StringBuilder()

        fun flush() {
            if (bucket.isEmpty()) return
            out.add(
                Paragraph(
                    startMs = bucket.first().startMs,
                    endMs = bucket.last().endMs,
                    text = sb.toString().trim(),
                    cues = bucket.toList(),
                )
            )
            bucket.clear()
            sb.setLength(0)
        }

        for (cue in ordered) {
            val prev = bucket.lastOrNull()
            val gap = if (prev != null) cue.startMs - prev.endMs else 0L
            if (prev != null && (gap > gapMs || sb.length > maxChars)) flush()
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(cue.text)
            bucket.add(cue)
        }
        flush()
        return out
    }

    /** Index of the cue that contains [positionMs], or -1 before the first line. */
    fun activeIndex(cues: List<Cue>, positionMs: Long): Int {
        if (cues.isEmpty()) return -1
        var lo = 0
        var hi = cues.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            if (cues[mid].startMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }
}
