package com.dwip.podbox.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device caption generation: Whisper tiny.en (75 MB ggml model, bundled in assets) running
 * fully offline on the phone's CPU via whisper.cpp. No key, no server, no network after the
 * episode audio has been fetched.
 */
object Whisper {

    const val ASSET_PATH = "whisper/ggml-tiny.en.bin"
    private const val MODEL_NAME = "ggml-tiny.en.bin"

    /**
     * Audio is decoded and transcribed in 1-minute blocks: whisper.cpp still works through its
     * 30 s windows internally, while the block size decides how often progress and finished
     * captions reach the UI.
     */
    private const val CHUNK_SECONDS = 60
    private const val MAX_AUDIO_BYTES = 220L * 1024 * 1024

    @Volatile private var handle: Long = 0L
    private val busy = AtomicBoolean(false)

    /** True when the model is packaged in the APK (it always is in release builds). */
    fun isBundled(context: Context): Boolean = runCatching {
        context.assets.open(ASSET_PATH).use { it.read() >= 0 }
    }.getOrDefault(false)

    /** Copies the asset model into filesDir once, then reuses it. */
    fun ensureModel(context: Context): File? {
        val target = File(context.filesDir, MODEL_NAME)
        val expectedSize = runCatching {
            context.assets.openFd(ASSET_PATH).use { it.length }
        }.getOrDefault(-1L)
        if (target.exists() && target.length() > 1_000_000L && (expectedSize <= 0 || target.length() == expectedSize)) {
            return target
        }
        return runCatching {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$MODEL_NAME.part")
            context.assets.open(ASSET_PATH).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, 256 * 1024) }
            }
            if (tmp.length() <= 1_000_000L || (expectedSize > 0 && tmp.length() != expectedSize)) {
                tmp.delete()
                return null
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) return null
            target
        }.getOrNull()
    }

    @Synchronized
    private fun openHandle(context: Context): Long {
        if (handle != 0L) return handle
        val model = ensureModel(context) ?: return 0L
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        handle = WhisperNative.nativeInit(model.absolutePath, threads)
        return handle
    }

    @Synchronized
    fun release() {
        if (busy.get()) return
        if (handle != 0L) {
            runCatching { WhisperNative.nativeFree(handle) }
            handle = 0L
        }
    }

    /**
     * Transcribes an episode entirely on device: audio is decoded straight from the file in
     * 1-minute blocks and each block is transcribed as soon as it is ready, so captions start
     * appearing quickly and progress moves continuously.
     *
     * @param audioFile a downloaded copy of the episode audio
     * @param onStatus human readable progress for the transcript panel
     * @param onPartial called with everything transcribed so far after each block
     */
    suspend fun transcribe(
        context: Context,
        audioFile: File,
        onStatus: (String) -> Unit = {},
        onPartial: (suspend (List<Cue>) -> Unit)? = null,
    ): List<Cue> = withContext(Dispatchers.IO) {
        // If another episode is still being transcribed, wait briefly instead of silently
        // returning an empty transcript that looks like a failure.
        val waitUntil = System.currentTimeMillis() + 10_000L
        while (busy.get() && currentCoroutineContext().isActive && System.currentTimeMillis() < waitUntil) {
            kotlinx.coroutines.delay(100)
        }
        if (!busy.compareAndSet(false, true)) return@withContext emptyList()
        try {
            val h = openHandle(context)
            if (h == 0L) {
                onStatus("On-device model could not be loaded")
                return@withContext emptyList()
            }

            val cues = mutableListOf<Cue>()
            var offsetMs = 0L
            val ctx = currentCoroutineContext()
            onStatus("Transcribing on device… 0%")

            val decoded = AudioDecoder.stream16kMono(
                source = audioFile,
                blockSamples = CHUNK_SECONDS * AudioDecoder.TARGET_RATE,
                onProgress = { fraction ->
                    val pct = (fraction * 100).toInt().coerceIn(0, 99)
                    val doneMin = offsetMs / 60_000L
                    onStatus(
                        if (fraction > 0f) "Transcribing on device… $pct%"
                        else "Transcribing on device… ${doneMin}min done"
                    )
                },
                isCancelled = { !ctx.isActive },
                onBlock = { pcm ->
                    val segments = WhisperNative.nativeTranscribe(h, pcm, 0)
                    if (segments != null) {
                        for (line in segments) {
                            val parts = line.split('\t', limit = 3)
                            if (parts.size < 3) continue
                            val rawStart = parts[0].toLongOrNull() ?: continue
                            val rawEnd = parts[1].toLongOrNull() ?: rawStart
                            val s = rawStart + offsetMs
                            val e = (if (rawEnd >= rawStart) rawEnd else rawStart) + offsetMs
                            val text = Transcripts.cleanText(parts[2])
                            if (text.isBlank()) continue
                            cues.add(Cue(s, if (e > s) e else s + 1500, text))
                        }
                    }
                    offsetMs += pcm.size * 1000L / AudioDecoder.TARGET_RATE
                    if (onPartial != null) {
                        runBlocking { onPartial(cues.sortedBy { it.startMs }) }
                    }
                },
            )
            if (!decoded) {
                // A partial decode must never be cached as a complete transcript.
                onStatus("Audio decode stopped early — no captions saved")
                return@withContext emptyList()
            }
            onStatus("On-device captions ready")
            return@withContext cues
                .filter { it.text.isNotBlank() }
                .sortedBy { it.startMs }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        } finally {
            busy.set(false)
        }
    }

    /** Downloads the episode audio to a cache file, then transcribes it on device. */
    suspend fun transcribeUrl(
        context: Context,
        audioUrl: String,
        onStatus: (String) -> Unit = {},
        onPartial: (suspend (List<Cue>) -> Unit)? = null,
    ): List<Cue> {
        val workDir = File(context.cacheDir, "whisper")
        workDir.mkdirs()
        val rawExt = audioUrl.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "").lowercase()
        val ext = if (rawExt in setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "mp4", "webm")) rawExt else "mp3"
        val audio = File(workDir, "ep-${audioUrl.hashCode()}.$ext")
        if (!audio.exists() || audio.length() < 64_000L) {
            onStatus("Downloading audio for on-device captions…")
            val ok = Net.downloadPartial(audioUrl, audio, MAX_AUDIO_BYTES) { p ->
                onStatus("Downloading audio… ${(p * 100).toInt()}%")
            }
            if (!ok) return emptyList()
        }
        return transcribe(context, audio, onStatus, onPartial)
    }
}
