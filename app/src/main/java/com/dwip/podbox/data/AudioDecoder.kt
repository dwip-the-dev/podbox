package com.dwip.podbox.data

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor

/**
 * Streaming decoder: turns a local audio file (mp3, m4a/aac, ogg/opus, flac, wav) into blocks of
 * mono 16 kHz PCM — the only format whisper.cpp accepts — without ever holding the whole episode
 * in memory. Decoding and transcription are interleaved, so captions start appearing after the
 * first block instead of after the whole file is prepared.
 */
object AudioDecoder {

    const val TARGET_RATE = 16_000

    /** Duration of a local audio file in milliseconds, or 0 when it cannot be read. */
    fun durationMs(file: File): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    return runCatching { f.getLong(MediaFormat.KEY_DURATION) / 1000 }.getOrDefault(0L)
                }
            }
            0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes [source] and hands [onBlock] one block of mono 16 kHz float samples at a time.
     * [onProgress] reports 0..1 of the file's duration; [isCancelled] stops early.
     */
    fun stream16kMono(
        source: File,
        blockSamples: Int,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
        onBlock: (FloatArray) -> Unit,
    ): Boolean {
        if (blockSamples <= 0) return false
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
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
            val srcRateRaw = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44100)
            val srcRate = if (srcRateRaw in 4000..192000) srcRateRaw else 44100
            val channelsRaw = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(1)
            val channels = channelsRaw.coerceIn(1, 8)
            val durationUs = runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)

            extractor.selectTrack(trackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            val acc = Accumulator(blockSamples, onBlock)
            var mono = FloatArray(32_768)
            var monoLen = 0
            val step = srcRate.toDouble() / TARGET_RATE.toDouble()
            var pos = 0.0
            var base = 0L
            var carry = 0f
            var inputDone = false
            var outputDone = false
            var lastReport = -1_000_000L

            while (!outputDone) {
                if (isCancelled()) return false
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(0)
                    if (inIndex >= 0) {
                        val buffer = codec.getInputBuffer(inIndex)
                        if (buffer != null) {
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 0)
                if (outIndex >= 0) {
                    val buffer = codec.getOutputBuffer(outIndex)
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val shorts = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
                        val frames = shorts.remaining() / channels
                        if (frames > 0) {
                            if (monoLen + frames > mono.size) {
                                val grown = FloatArray(monoLen + frames)
                                System.arraycopy(mono, 0, grown, 0, monoLen)
                                mono = grown
                            }
                            val limit = frames
                            if (channels == 1) {
                                var i = 0
                                while (i < limit) {
                                    mono[monoLen + i] = shorts.get(i) / 32768f
                                    i++
                                }
                            } else {
                                var i = 0
                                while (i < limit) {
                                    var sum = 0f
                                    var c = 0
                                    val off = i * channels
                                    while (c < channels) {
                                        sum += shorts.get(off + c) / 32768f
                                        c++
                                    }
                                    mono[monoLen + i] = sum / channels
                                    i++
                                }
                            }
                            monoLen += limit

                            // Linear resampling into the accumulator, straight into the output block.
                            val count = monoLen
                            while (pos <= base + count - 1) {
                                val floorPos = floor(pos)
                                val i0 = (floorPos.toLong() - base).toInt()
                                val frac = (pos - floorPos).toFloat()
                                val a = if (i0 < 0) carry else mono[i0]
                                val b = if (i0 + 1 < count) mono[i0 + 1] else a
                                acc.push((a + (b - a) * frac).coerceIn(-1f, 1f))
                                pos += step
                            }
                            carry = mono[count - 1]
                            base += count
                            monoLen = 0
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    if (durationUs > 0 && info.presentationTimeUs - lastReport > 500_000L) {
                        lastReport = info.presentationTimeUs
                        onProgress((info.presentationTimeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            acc.flush()
            onProgress(1f)
            return true
        } catch (_: Throwable) {
            return false
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private class Accumulator(val block: Int, val onBlock: (FloatArray) -> Unit) {
        private var buf = FloatArray(block)
        private var len = 0

        fun push(value: Float) {
            buf[len++] = value
            if (len == block) {
                val full = buf
                buf = FloatArray(block)
                len = 0
                onBlock(full)
            }
        }

        fun flush() {
            if (len > 0) {
                onBlock(buf.copyOf(len))
                len = 0
            }
        }
    }
}
