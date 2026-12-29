// JNI bridge between PodBox and whisper.cpp (ggml tiny.en, bundled in assets).
//
// Kept deliberately tiny: init once, then transcribe 16 kHz mono float chunks and hand the
// segments back as "startMs\tendMs\ttext" strings.

#include <jni.h>
#include <cstdlib>
#include <cstring>
#include <string>
#include <vector>

#include "whisper.h"

namespace {

struct WhisperHandle {
    struct whisper_context * ctx = nullptr;
    int threads = 4;
};

std::string jstring_to_std(JNIEnv * env, jstring value) {
    if (value == nullptr) return std::string();
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return std::string();
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_dwip_podbox_data_WhisperNative_nativeInit(JNIEnv * env, jclass, jstring modelPath, jint threads) {
    const std::string path = jstring_to_std(env, modelPath);
    if (path.empty()) return 0;

    whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    cparams.flash_attn = true;

    struct whisper_context * ctx = whisper_init_from_file_with_params(path.c_str(), cparams);
    if (ctx == nullptr) return 0;

    auto * handle = new WhisperHandle();
    handle->ctx = ctx;
    handle->threads = threads > 0 ? threads : 4;
    return reinterpret_cast<jlong>(handle);
}

extern "C" JNIEXPORT void JNICALL
Java_com_dwip_podbox_data_WhisperNative_nativeFree(JNIEnv *, jclass, jlong handlePtr) {
    if (handlePtr == 0) return;
    auto * handle = reinterpret_cast<WhisperHandle *>(handlePtr);
    if (handle->ctx != nullptr) {
        whisper_free(handle->ctx);
        handle->ctx = nullptr;
    }
    delete handle;
}

// Transcribes one mono 16 kHz float chunk. Returns one string per segment:
// "<startMs>\t<endMs>\t<text>". Segment times are relative to the start of this chunk.
extern "C" JNIEXPORT jobjectArray JNICALL
Java_com_dwip_podbox_data_WhisperNative_nativeTranscribe(
    JNIEnv * env,
    jclass,
    jlong handlePtr,
    jfloatArray pcmArray,
    jint languageId
) {
    if (handlePtr == 0) return nullptr;
    auto * handle = reinterpret_cast<WhisperHandle *>(handlePtr);
    if (handle->ctx == nullptr) return nullptr;

    if (pcmArray == nullptr) return nullptr;
    const jsize n = env->GetArrayLength(pcmArray);
    if (n <= 0) {
        jclass sc = env->FindClass("java/lang/String");
        if (sc == nullptr) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            return nullptr;
        }
        jobjectArray arr = env->NewObjectArray(0, sc, nullptr);
        env->DeleteLocalRef(sc);
        return arr;
    }
    std::vector<float> samples(static_cast<size_t>(n));
    env->GetFloatArrayRegion(pcmArray, 0, n, samples.data());

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.no_context = true;
    params.single_segment = false;
    params.token_timestamps = false;
    params.suppress_blank = true;
    params.n_threads = handle->threads;
    params.language = languageId == 1 ? "auto" : "en";
    params.detect_language = languageId == 1;

    const int rc = whisper_full(handle->ctx, params, samples.data(), static_cast<int>(samples.size()));
    if (rc != 0) {
        jclass sc = env->FindClass("java/lang/String");
        if (sc == nullptr) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            return nullptr;
        }
        jobjectArray arr = env->NewObjectArray(0, sc, nullptr);
        env->DeleteLocalRef(sc);
        return arr;
    }

    int segments = whisper_full_n_segments(handle->ctx);
    if (segments < 0) segments = 0;
    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return nullptr;
    }
    jobjectArray out = env->NewObjectArray(segments, stringClass, nullptr);
    env->DeleteLocalRef(stringClass);
    if (out == nullptr) return nullptr;
    for (int i = 0; i < segments; ++i) {
        const char * text = whisper_full_get_segment_text(handle->ctx, i);
        // whisper reports centiseconds (10 ms units)
        const long long startMs = static_cast<long long>(whisper_full_get_segment_t0(handle->ctx, i)) * 10;
        const long long endMs = static_cast<long long>(whisper_full_get_segment_t1(handle->ctx, i)) * 10;

        std::string line = std::to_string(startMs) + "\t" + std::to_string(endMs) + "\t" + (text != nullptr ? text : "");
        jstring js = env->NewStringUTF(line.c_str());
        if (js == nullptr) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            continue;
        }
        env->SetObjectArrayElement(out, i, js);
        env->DeleteLocalRef(js);
        if (env->ExceptionCheck()) env->ExceptionClear();
    }
    return out;
}
