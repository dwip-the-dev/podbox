package com.dwip.podbox.data

/**
 * Thin JNI surface over the bundled whisper.cpp build (see app/src/main/cpp/podbox_whisper.cpp).
 * Everything here runs on the CPU; call it from Dispatchers.IO / Default only.
 */
object WhisperNative {

    init {
        System.loadLibrary("podbox_whisper")
    }

    /** Loads the ggml model file and returns a handle, or 0 when the model could not be loaded. */
    external fun nativeInit(modelPath: String, threads: Int): Long

    external fun nativeFree(handle: Long)

    /**
     * Transcribes one mono 16 kHz float chunk. Each returned string is
     * "startMs\tendMs\ttext" relative to the start of the chunk.
     */
    external fun nativeTranscribe(handle: Long, pcm: FloatArray, languageId: Int): Array<String>?
}
