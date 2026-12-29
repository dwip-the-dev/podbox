package com.dwip.podbox.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class DownloadStatus { QUEUED, RUNNING, DONE, FAILED }

data class DownloadState(
    val episodeId: String,
    val progress: Float = 0f,
    val status: DownloadStatus = DownloadStatus.QUEUED,
)

/**
 * Offline downloads. One coroutine per episode, streamed straight to app-private storage so
 * playback keeps working on the underground with no network at all.
 * Progress and completion are surfaced as Android notifications.
 */
object Downloads {

    private const val CHANNEL_ID = "podbox_downloads"
    private const val CHANNEL_NAME = "Downloads"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _states = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadState>> = _states
    private val jobs = java.util.Collections.synchronizedMap(mutableMapOf<String, Job>())
    private var appContext: Context? = null
    private val initialized = AtomicBoolean(false)

    fun directory(context: Context): File {
        val dir = File(context.filesDir, "audio")
        if (initialized.compareAndSet(false, true)) {
            val app = context.applicationContext
            // After a process death, ongoing notifications and .part files from the old process
            // are orphaned: the user can't dismiss the notification and stale bytes break resume.
            clearStaleNotifications(app)
            dir.listFiles()?.forEach { if (it.name.endsWith(".part")) it.delete() }
        }
        return dir.apply { mkdirs() }
    }

    fun fileFor(context: Context, episodeId: String): File =
        File(directory(context), episodeId.hashCode().toString() + ".bin")

    fun isDownloaded(context: Context, episodeId: String): Boolean {
        val file = fileFor(context, episodeId)
        return file.exists() && file.length() > 1024
    }

    fun start(context: Context, episode: Episode, onDone: (Episode) -> Unit = {}) {
        val appContext = context.applicationContext
        this.appContext = appContext
        directory(appContext)
        synchronized(jobs) {
            if (jobs[episode.id]?.isActive == true) return
            if (isDownloaded(appContext, episode.id)) {
                update(episode.id) { it.copy(progress = 1f, status = DownloadStatus.DONE) }
                clearNotification(appContext, episode.id)
                onDone(episode)
                return
            }
            clearNotification(appContext, episode.id)
            update(episode.id) { DownloadState(episode.id, 0f, DownloadStatus.QUEUED) }
            notifyProgress(appContext, episode, 0f)
            if (jobs[episode.id]?.isActive == true) return
            jobs[episode.id] = scope.launch {
                val myJob = coroutineContext[Job]
                val target = fileFor(appContext, episode.id)
                var lastShown = -1
                try {
                    update(episode.id) { it.copy(status = DownloadStatus.RUNNING) }
                    val ok = Net.downloadToFile(episode.audioUrl, target) { progress ->
                        update(episode.id) { it.copy(progress = progress, status = DownloadStatus.RUNNING) }
                        val pct = (progress * 100).toInt()
                        if (pct - lastShown >= 5) {
                            lastShown = pct
                            notifyProgress(appContext, episode, progress)
                        }
                    }
                    if (myJob?.isActive != true) return@launch
                    if (ok) {
                        update(episode.id) { it.copy(progress = 1f, status = DownloadStatus.DONE) }
                        notifyDone(appContext, episode)
                        onDone(episode)
                    } else {
                        update(episode.id) { it.copy(status = DownloadStatus.FAILED) }
                        if (target.exists()) target.delete()
                        notifyFailed(appContext, episode)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    if (myJob?.isActive == true) {
                        update(episode.id) { it.copy(status = DownloadStatus.FAILED) }
                        if (target.exists()) target.delete()
                        notifyFailed(appContext, episode)
                    }
                } finally {
                    synchronized(jobs) {
                        if (jobs[episode.id] === myJob) jobs.remove(episode.id)
                    }
                }
            }
        }
    }

    fun cancel(episodeId: String) {
        synchronized(jobs) {
            jobs.remove(episodeId)?.cancel()
        }
        appContext?.let {
            File(it.filesDir, "audio/${episodeId.hashCode()}.bin.part").delete()
            clearNotification(it, episodeId)
        }
        val current = _states.value[episodeId]
        if (current?.status != DownloadStatus.DONE) {
            update(episodeId) { it.copy(status = DownloadStatus.FAILED, progress = 0f) }
        }
    }

    fun remove(context: Context, episodeId: String) {
        cancel(episodeId)
        val file = fileFor(context, episodeId)
        if (file.exists()) file.delete()
        File(file.parentFile, file.name + ".part").delete()
        clearNotification(context, episodeId)
        _states.value = _states.value - episodeId
    }

    private fun update(episodeId: String, transform: (DownloadState) -> DownloadState) {
        _states.update { current ->
            val state = current[episodeId] ?: DownloadState(episodeId)
            current + (episodeId to transform(state))
        }
    }

    /** Total bytes currently held on disk. */
    fun usedBytes(context: Context): Long {
        val dir = directory(context)
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    // ------------------------------------------------------------- notifications

    private fun manager(context: Context): NotificationManager? =
        context.getSystemService(NotificationManager::class.java)

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val m = manager(context) ?: return
        if (m.getNotificationChannel(CHANNEL_ID) == null) {
            m.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Episode download progress and completion"
                    setShowBadge(false)
                }
            )
        }
    }

    private fun notificationId(episodeId: String): Int =
        4000 + (episodeId.hashCode() and 0x0FFFFFFF)

    private fun notifyProgress(context: Context, episode: Episode, progress: Float) {
        ensureChannel(context)
        val pct = (progress * 100).coerceIn(0f, 100f).toInt()
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${episode.title}")
            .setContentText("$pct% · ${episode.podcastTitle}")
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .build()
        runCatching { manager(context)?.notify(notificationId(episode.id), n) }
    }

    private fun notifyDone(context: Context, episode: Episode) {
        ensureChannel(context)
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Downloaded")
            .setContentText("${episode.title} · Ready offline")
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        runCatching { manager(context)?.notify(notificationId(episode.id), n) }
    }

    private fun notifyFailed(context: Context, episode: Episode) {
        ensureChannel(context)
        val n = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Download failed")
            .setContentText(episode.title)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ERROR)
            .build()
        runCatching { manager(context)?.notify(notificationId(episode.id), n) }
    }

    private fun clearNotification(context: Context, episodeId: String) {
        runCatching { manager(context)?.cancel(notificationId(episodeId)) }
    }

    /** Removes leftover download notifications from a previous process (incl. stuck ongoing ones). */
    private fun clearStaleNotifications(context: Context) {
        runCatching {
            val m = manager(context) ?: return@runCatching
            val maxId = 4000 + 0x0FFFFFFF
            m.activeNotifications.forEach { status ->
                if (status.id in 4000..maxId) m.cancel(status.id)
            }
        }
    }
}
