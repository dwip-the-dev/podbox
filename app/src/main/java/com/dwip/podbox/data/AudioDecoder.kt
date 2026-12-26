package com.dwip.podbox.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Decodes the first audio track of a local file (mp3, m4a/aac, ogg/opus, flac, wav) with
 * MediaCodec and writes 16 kHz mono 16-bit PCM — the only format whisper.cpp accepts.
 */
object AudioDecoder {

    const val TARGET_RATE = 16_000

    /** Decodes [source] into [out] (raw s16le @ 16 kHz mono). Returns false on failure. */
    fun decodeTo16kMono(source: File, out: File, onProgress: (Float) -> Unit = {}): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var raf: RandomAccessFile? = null
        try {
            extractor.setDataSource(source.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return false
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return false
            val srcRate = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44100)
            val channels = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(1)
                .coerceAtLeast(1)
            val durationUs = runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            out.parentFile?.mkdirs()
            if (out.exists()) out.delete()
            raf = RandomAccessFile(out, "rw")

            val resampler = LinearResampler(srcRate, TARGET_RATE)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val mono = FloatArray(16_384)
            var monoLen = 0
            var lastReport = 0L

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)
                        if (buffer != null) {
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outIndex)
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = toShorts(buffer)
                        val frames = shorts.size / channels
                        if (frames > 0) {
                            if (monoLen + frames > mono.size) monoLen = 0
                            var i = 0
                            while (i < frames && monoLen < mono.size) {
                                var sum = 0f
                                var c = 0
                                while (c < channels) {
                                    sum += shorts[i * channels + c] / 32768f
                                    c++
                                }
                                mono[monoLen++] = sum / channels
                                i++
                            }
                            val resampled = resampler.process(mono, monoLen)
                            if (resampled.isNotEmpty()) writeShorts(raf, resampled)
                            monoLen = 0
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    if (durationUs > 0 && info.presentationTimeUs - lastReport > 1_000_000L) {
                        lastReport = info.presentationTimeUs
                        onProgress((info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                    }
                } else if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    // Format change is fine; we already read the sample rate from the track format.
                }
            }
            // Flush whatever the resampler still holds.
            val tail = resampler.flush()
            if (tail.isNotEmpty()) writeShorts(raf, tail)
            onProgress(1f)
            return raf.length() > 0
        } catch (_: Throwable) {
            return false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { raf?.close() }
        }
    }

    private fun toShorts(buffer: ByteBuffer): ShortArray {
        val dup = buffer.duplicate().order(ByteOrder.nativeOrder())
        val shorts = dup.asShortBuffer()
        val out = ShortArray(shorts.remaining())
        shorts.get(out)
        return out
    }

    private var littleEndian = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN

    private fun writeShorts(raf: RandomAccessFile, samples: ShortArray) {
        val bytes = ByteArray(samples.size * 2)
        var bi = 0
        for (s in samples) {
            if (littleEndian) {
                bytes[bi++] = (s.toInt() and 0xFF).toByte()
                bytes[bi++] = ((s.toInt() shr 8) and 0xFF).toByte()
            } else {
                bytes[bi++] = ((s.toInt() shr 8) and 0xFF).toByte()
                bytes[bi++] = (s.toInt() and 0xFF).toByte()
            }
        }
        raf.write(bytes)
    }

    /** Reads up to [maxSamples] mono float samples from a 16 kHz s16le file at [startSample]. */
    fun readPcmChunk(pcmFile: File, startSample: Long, maxSamples: Int): FloatArray {
        val raf = RandomAccessFile(pcmFile, "r")
        try {
            raf.seek(startSample * 2)
            val bytes = ByteArray(maxSamples * 2)
            var read = 0
            while (read < bytes.size) {
                val n = raf.read(bytes, read, bytes.size - read)
                if (n <= 0) break
                read += n
            }
            val samples = read / 2
            if (samples <= 0) return FloatArray(0)
            val bb = ByteBuffer.wrap(bytes, 0, read).order(ByteOrder.LITTLE_ENDIAN)
            val shorts = ShortArray(samples)
            bb.asShortBuffer().get(shorts)
            return FloatArray(samples) { shorts[it] / 32768f }
        } finally {
            runCatching { raf.close() }
        }
    }

    /** Streaming linear-interpolation resampler (works across decoder buffer boundaries). */
    private class LinearResampler(private val inRate: Int, private val outRate: Int) {
        private val step = if (outRate > 0) inRate.toDouble() / outRate.toDouble() else 1.0
        private var pos = 0.0
        private var base = 0L
        private var carry = 0f
        private var pending = ShortArray(0)
        private var pendingLen = 0

        fun process(input: FloatArray, count: Int): ShortArray {
            if (count <= 0) return ShortArray(0)
            val cap = ceil(count / step).toInt() + 4
            if (pending.size < pendingLen + cap) {
                val grown = ShortArray(maxOf(pending.size * 2, pendingLen + cap + 512))
                System.arraycopy(pending, 0, grown, 0, pendingLen)
                pending = grown
            }
            while (pos <= base + count - 1) {
                val i0 = floor(pos).toLong() - base
                val frac = (pos - floor(pos)).toFloat()
                val a = if (i0 < 0) carry else input[i0.toInt()]
                val b = if (i0 + 1 < count) input[(i0 + 1).toInt()] else a
                val value = (a + (b - a) * frac).coerceIn(-1f, 1f)
                pending[pendingLen++] = (value * 32767f).roundToInt().toShort()
                pos += step
            }
            carry = input[count - 1]
            base += count
            if (pendingLen >= cap) {
                val out = ShortArray(pendingLen)
                System.arraycopy(pending, 0, out, 0, pendingLen)
                pendingLen = 0
                return out
            }
            return ShortArray(0)
        }

        fun flush(): ShortArray {
            if (pendingLen == 0) return ShortArray(0)
            val out = ShortArray(pendingLen)
            System.arraycopy(pending, 0, out, 0, pendingLen)
            pendingLen = 0
            return out
        }
    }
}
