package com.dwip.podbox.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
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
     * Audio is transcribed in 5-minute blocks. whisper.cpp still uses its 30 s internal windows;
     * the block size only decides how often finished captions are handed back to the UI so long
     * episodes start showing subtitles straight away.
     */
    private const val CHUNK_SECONDS = 300
    private const val MAX_AUDIO_BYTES = 220L * 1024 * 1024

    private var handle: Long = 0L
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
            if (tmp.length() <= 1_000_000L) {
                tmp.delete()
                return null
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) return null
            target
        }.getOrNull()
    }

    private fun openHandle(context: Context): Long {
        if (handle != 0L) return handle
        val model = ensureModel(context) ?: return 0L
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        handle = WhisperNative.nativeInit(model.absolutePath, threads)
        return handle
    }

    fun release() {
        if (handle != 0L) {
            runCatching { WhisperNative.nativeFree(handle) }
            handle = 0L
        }
    }

    /**
     * Transcribes an episode entirely on device.
     *
     * @param audioFile a downloaded copy of the episode audio
     * @param onStatus human readable progress for the transcript panel
     */
    suspend fun transcribe(
        context: Context,
        audioFile: File,
        onStatus: (String) -> Unit = {},
        onPartial: (suspend (List<Cue>) -> Unit)? = null,
    ): List<Cue> = withContext(Dispatchers.IO) {
        if (!busy.compareAndSet(false, true)) return@withContext emptyList()
        val pcmFile = File(context.cacheDir, "whisper-${audioFile.nameWithoutExtension}.pcm")
        try {
            val h = openHandle(context)
            if (h == 0L) {
                onStatus("On-device model could not be loaded")
                return@withContext emptyList()
            }

            onStatus("Preparing audio for on-device captions…")
            var decoded = pcmFile.exists() && pcmFile.length() > 32_000L
            if (!decoded) {
                decoded = AudioDecoder.decodeTo16kMono(audioFile, pcmFile) { progress ->
                    onStatus("Preparing audio… ${(progress * 100).toInt()}%")
                }
            }
            if (!decoded) {
                onStatus("Could not decode this episode's audio")
                return@withContext emptyList()
            }

            val totalSamples = pcmFile.length() / 2
            val chunkSamples = CHUNK_SECONDS * AudioDecoder.TARGET_RATE
            val cues = mutableListOf<Cue>()
            var start = 0L
            while (start < totalSamples) {
                val offsetMs = start * 1000L / AudioDecoder.TARGET_RATE
                val pcm = AudioDecoder.readPcmChunk(pcmFile, start, chunkSamples)
                if (pcm.isEmpty()) break
                val segments = WhisperNative.nativeTranscribe(h, pcm, 0)
                if (segments != null) {
                    for (line in segments) {
                        val parts = line.split('\t', limit = 3)
                        if (parts.size < 3) continue
                        val s = (parts[0].toLongOrNull() ?: continue) + offsetMs
                        val e = (parts[1].toLongOrNull() ?: s) + offsetMs
                        val text = Transcripts.cleanText(parts[2])
                        if (text.isBlank()) continue
                        cues.add(Cue(s, if (e > s) e else s + 1500, text))
                    }
                }
                start += pcm.size
                val pct = ((start.toFloat() / totalSamples.toFloat()) * 100).toInt().coerceIn(0, 100)
                onStatus("Transcribing on device… $pct%")
                if (onPartial != null) {
                    onPartial(cues.sortedBy { it.startMs })
                }
            }
            onStatus("On-device captions ready")
            return@withContext cues
                .filter { it.text.isNotBlank() }
                .sortedBy { it.startMs }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            pcmFile.delete()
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
