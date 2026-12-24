package com.dwip.podbox.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class DownloadStatus { QUEUED, RUNNING, DONE, FAILED }

data class DownloadState(
    val episodeId: String,
    val progress: Float = 0f,
    val status: DownloadStatus = DownloadStatus.QUEUED,
)

/**
 * Offline downloads. One coroutine per episode, streamed straight to app-private storage so
 * playback keeps working on the underground with no network at all.
 */
object Downloads {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states
    private val jobs = mutableMapOf<String, Job>()

    fun directory(context: Context): File = File(context.filesDir, "audio").apply { mkdirs() }

    fun fileFor(context: Context, episodeId: String): File =
        File(directory(context), episodeId.hashCode().toString() + ".bin")

    fun isDownloaded(context: Context, episodeId: String): Boolean {
        val file = fileFor(context, episodeId)
        return file.exists() && file.length() > 1024
    }

    fun start(context: Context, episode: Episode, onDone: (Episode) -> Unit = {}) {
        val appContext = context.applicationContext
        if (jobs[episode.id]?.isActive == true) return
        if (isDownloaded(appContext, episode.id)) {
            update(episode.id) { it.copy(progress = 1f, status = DownloadStatus.DONE) }
            onDone(episode)
            return
        }
        update(episode.id) { DownloadState(episode.id, 0f, DownloadStatus.QUEUED) }

        jobs[episode.id] = scope.launch {
            update(episode.id) { it.copy(status = DownloadStatus.RUNNING) }
            val target = fileFor(appContext, episode.id)
            val ok = Net.downloadToFile(episode.audioUrl, target) { progress ->
                update(episode.id) { it.copy(progress = progress, status = DownloadStatus.RUNNING) }
            }
            if (ok) {
                update(episode.id) { it.copy(progress = 1f, status = DownloadStatus.DONE) }
                onDone(episode)
            } else {
                update(episode.id) { it.copy(status = DownloadStatus.FAILED) }
                if (target.exists()) target.delete()
            }
        }
    }

    fun cancel(episodeId: String) {
        jobs[episodeId]?.cancel()
        jobs.remove(episodeId)
        update(episodeId) { it.copy(status = DownloadStatus.FAILED, progress = 0f) }
    }

    fun remove(context: Context, episodeId: String) {
        cancel(episodeId)
        val file = fileFor(context, episodeId)
        if (file.exists()) file.delete()
        _states.value = _states.value - episodeId
    }

    private fun update(episodeId: String, transform: (DownloadState) -> DownloadState) {
        val current = _states.value[episodeId] ?: DownloadState(episodeId)
        _states.value = _states.value + (episodeId to transform(current))
    }

    /** Total bytes currently held on disk. */
    fun usedBytes(context: Context): Long {
        val dir = directory(context)
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }
}
