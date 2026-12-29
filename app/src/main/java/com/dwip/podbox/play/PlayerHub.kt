package com.dwip.podbox.play

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import android.net.Uri
import android.os.Bundle
import com.dwip.podbox.data.Downloads
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Everything the UI needs to draw the player and the synced transcript. */
data class PlayerUi(
    val episode: Episode? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val sleepEndsAtMs: Long = 0L,
    val error: String? = null,
    val audioInfo: String = "",
)

/**
 * Single place that owns the media connection. The UI only ever talks to this object, so the
 * player keeps running while screens come and go.
 */
object PlayerHub {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    private var controller: MediaController? = null
    private var pendingPlay: Episode? = null
    private var store: Store? = null
    private var appContext: Context? = null
    private var ticker: Job? = null
    private var sleepJob: Job? = null

    /** Optional hook so the app can react when the queue finishes an episode. */
    var onFinished: (() -> Unit)? = null

    /** Notifies the UI layer when an episode's played flag changes naturally. */
    var onPlayedChanged: ((String, Boolean) -> Unit)? = null

    fun init(context: Context, store: Store) {
        this.store = store
        if (controller != null || appContext != null) return

        val appContext = context.applicationContext
        this.appContext = appContext
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                try {
                    controller = future.get().also { c ->
                        c.addListener(object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_ENDED) {
                                    // Mark the outgoing episode before onFinished swaps in the next one.
                                    onEpisodeEnded()
                                    onFinished?.invoke()
                                }
                                push()
                            }

                            override fun onIsPlayingChanged(isPlaying: Boolean) {
                                if (!isPlaying) saveProgress()
                                push()
                            }

                            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                                push()
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                _ui.value = _ui.value.copy(
                                    isPlaying = false,
                                    isBuffering = false,
                                    error = error.localizedMessage ?: "Couldn't play this episode",
                                )
                                saveProgress()
                                push()
                            }
                        })
                        val savedSpeed = this.store?.playbackSpeed ?: 1f
                        c.setPlaybackSpeed(savedSpeed)
                        if (this.store?.skipSilence == true) {
                            sendSkipSilence(true)
                        }
                        _ui.value = _ui.value.copy(speed = savedSpeed)
                        pendingPlay?.let { ep ->
                            pendingPlay = null
                            play(ep)
                        }
                    }
                } catch (_: Throwable) {
                }
                if (controller != null) startTicker()
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun startTicker() {
        if (ticker == null) {
            ticker = scope.launch {
                while (true) {
                    push()
                    delay(150)
                }
            }
        }
    }

    private fun push() {
        val c = controller ?: return
        val current = _ui.value
        val duration = c.duration.takeIf { it > 0 && it != androidx.media3.common.C.TIME_UNSET }
            ?: current.episode?.durationSec?.times(1000)
            ?: 0L
        val format = c.currentTracks.groups
            .firstOrNull { it.isSelected && it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO }
            ?.let { it.getTrackFormat(0) }
        val audioInfo = buildString {
            format?.sampleRate?.takeIf { it > 0 }?.let { append("${it / 1000} kHz · ") }
            format?.channelCount?.takeIf { it > 0 }?.let { ch ->
                append(if (ch >= 2) "Stereo · " else "Mono · ")
            }
            format?.bitrate?.takeIf { it > 0 }?.let { append("${it / 1000} kbps · ") }
            (format?.sampleMimeType ?: format?.codecs)?.substringAfter('/')?.uppercase()?.let { append(it) }
        }.trimEnd(' ', '·').ifEmpty { "Audio output" }
        val next = current.copy(
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = resolvePosition(c.currentPosition.coerceAtLeast(0L)),
            durationMs = duration,
            error = if (c.playerError != null) current.error else null,
            audioInfo = audioInfo,
        )
        if (next != current) _ui.value = next

        // Mark the episode completed once it reaches the last 2 minutes, so a stray tail
        // (credits, a skipped outro) never leaves it sitting in "in progress".
        val ep = current.episode
        if (ep != null && ep.id != endedEpisodeId && duration > 240_000L && next.positionMs >= duration - 120_000L) {
            if (nearEndMarkedId != ep.id) {
                nearEndMarkedId = ep.id
                store?.setPlayed(ep.id, true)
                onPlayedChanged?.invoke(ep.id, true)
            }
        }

        // Keep the saved position fresh (every 7 s) so the app always resumes where it stopped.
        val now = System.currentTimeMillis()
        if (ep != null && ep.id != endedEpisodeId && next.positionMs > 0 && now - lastPeriodicSave > 7_000L) {
            lastPeriodicSave = now
            store?.setProgress(ep.id, next.positionMs)
        }
    }

    /** Keeps a just-seeked position on screen until the player reports it back. */
    private fun resolvePosition(actual: Long): Long {
        if (seekPendingTarget < 0L) return actual
        val near = kotlin.math.abs(actual - seekPendingTarget) < 1500L
        val timedOut = System.currentTimeMillis() - seekPendingSince > 8_000L
        if (near || timedOut) {
            seekPendingTarget = -1L
            return actual
        }
        return seekPendingTarget
    }

    private var nearEndMarkedId: String? = null
    private var endedEpisodeId: String? = null
    private var lastPeriodicSave: Long = 0L

    private fun clearPendingSeek() {
        seekPendingTarget = -1L
        seekPendingSince = 0L
    }

    // ------------------------------------------------------------- transport

    /** Puts an episode back on the mini player without starting playback. */
    fun restore(episode: Episode, positionMs: Long) {
        // A play requested while the controller was connecting already claimed the player.
        if (_ui.value.episode != null || pendingPlay != null) return
        clearPendingSeek()
        endedEpisodeId = null
        nearEndMarkedId = null
        lastPeriodicSave = 0L
        _ui.value = _ui.value.copy(
            episode = episode,
            positionMs = positionMs.coerceIn(0L, if (episode.durationSec > 0L) episode.durationSec * 1000L else Long.MAX_VALUE),
            durationMs = episode.durationSec * 1000,
            isPlaying = false,
        )
    }

    fun play(episode: Episode) {
        val c = controller ?: run {
            // MediaController still connecting after cold start: remember it and play once ready.
            pendingPlay = episode
            _ui.value = _ui.value.copy(
                episode = episode,
                positionMs = 0L,
                durationMs = episode.durationSec * 1000,
                isBuffering = true,
            )
            return
        }
        val previous = _ui.value.episode
        if (previous?.id == episode.id && c.mediaItemCount > 0 && endedEpisodeId != episode.id) {
            toggle()
            return
        }
        saveProgress()
        clearPendingSeek()
        endedEpisodeId = null
        nearEndMarkedId = null
        lastPeriodicSave = 0L
        _ui.value = _ui.value.copy(
            episode = episode,
            positionMs = 0L,
            durationMs = episode.durationSec * 1000,
            isBuffering = true,
            error = null,
        )
        val local = appContext?.let { ctx ->
            Downloads.fileFor(ctx, episode.id).takeIf { it.exists() && it.length() > 1024 }
        }
        val mediaUri = if (local != null) Uri.fromFile(local) else Uri.parse(episode.audioUrl)
        c.setMediaItem(MediaItem.fromUri(mediaUri))
        c.prepare()
        val maxResume = if (episode.durationSec > 0L) episode.durationSec * 1000L else Long.MAX_VALUE
        val resumeAt = (store?.progressFor(episode.id) ?: 0L).coerceIn(0L, maxResume)
        if (resumeAt > 5_000) {
            c.seekTo(resumeAt)
            pendingSeek(resumeAt)
        }
        c.play()
        store?.saveLastEpisode(episode)
        push()
    }

    fun retry() {
        val c = controller ?: return
        val ep = _ui.value.episode ?: return
        clearPendingSeek()
        endedEpisodeId = null
        nearEndMarkedId = null
        lastPeriodicSave = 0L
        _ui.value = _ui.value.copy(error = null, isBuffering = true)
        val local = appContext?.let { ctx ->
            Downloads.fileFor(ctx, ep.id).takeIf { it.exists() && it.length() > 1024 }
        }
        val mediaUri = if (local != null) Uri.fromFile(local) else Uri.parse(ep.audioUrl)
        c.setMediaItem(MediaItem.fromUri(mediaUri))
        c.prepare()
        val maxResumeEp = if (ep.durationSec > 0L) ep.durationSec * 1000L else Long.MAX_VALUE
        val resumeAt = (store?.progressFor(ep.id) ?: 0L).coerceIn(0L, maxResumeEp)
        if (resumeAt > 5_000) {
            c.seekTo(resumeAt)
            pendingSeek(resumeAt)
        }
        c.play()
        push()
    }

    fun toggle() {
        val c = controller ?: return
        val ep = _ui.value.episode
        if (c.mediaItemCount == 0 && ep != null) {
            // Save where we were before wiping the loaded episode from the UI.
            saveProgress()
            clearPendingSeek()
            endedEpisodeId = null
            nearEndMarkedId = null
            lastPeriodicSave = 0L
            _ui.value = _ui.value.copy(episode = null)
            play(ep)
            return
        }
        if (c.isPlaying) c.pause() else c.play()
        push()
    }

    fun pause() {
        controller?.pause()
        push()
        saveProgress()
    }

    private var seekPendingSince: Long = 0L
    private var seekPendingTarget: Long = -1L

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val duration = _ui.value.durationMs
        val target = ms.coerceAtLeast(0L).let { if (duration > 0) it.coerceAtMost(duration) else it }
        // Compare against the position we are actually showing, which may be a pending seek that
        // ExoPlayer has not reported back yet.
        val base = if (seekPendingTarget >= 0L) seekPendingTarget else c.currentPosition
        // A near-duplicate seek (double tap, recomposition) would restart the audio pipeline for
        // nothing, which knocks captions out of sync — skip it.
        if (kotlin.math.abs(target - base) < 400L) return
        c.seekTo(target)
        pendingSeek(target)
    }

    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        val base = if (seekPendingTarget >= 0L) seekPendingTarget else c.currentPosition
        val duration = _ui.value.durationMs
        val target = (base + deltaMs).coerceAtLeast(0L).let { if (duration > 0) it.coerceAtMost(duration) else it }
        c.seekTo(target)
        pendingSeek(target)
    }

    /**
     * Shows [target] right away and keeps it pinned there until ExoPlayer's own position catches
     * up (or eight seconds pass), so captions never flick back to the pre-seek position while a
     * stream buffers.
     */
    private fun pendingSeek(target: Long) {
        seekPendingTarget = target
        seekPendingSince = System.currentTimeMillis()
        _ui.value = _ui.value.copy(positionMs = target)
    }

    fun setSkipSilence(enabled: Boolean) {
        store?.skipSilence = enabled
        sendSkipSilence(enabled)
    }

    /** The flag lives on the ExoPlayer inside the service, so we nudge it with a custom command. */
    private fun sendSkipSilence(enabled: Boolean) {
        val c = controller ?: return
        try {
            val args = Bundle().apply { putBoolean(PlaybackService.KEY_ENABLED, enabled) }
            c.sendCustomCommand(
                SessionCommand(PlaybackService.ACTION_SKIP_SILENCE, Bundle.EMPTY),
                args,
            )
        } catch (_: Throwable) {
        }
    }

    fun applySkipSilencePreference() {
        sendSkipSilence(store?.skipSilence ?: false)
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        store?.playbackSpeed = speed
        _ui.value = _ui.value.copy(speed = speed)
    }

    /** Player volume for the Audio output sheet (0..1). */
    fun volume(): Float = (controller?.volume ?: 1f).coerceIn(0f, 1f)

    fun setVolume(volume: Float) {
        runCatching { controller?.volume = volume.coerceIn(0f, 1f) }
    }

    /** Saved bookmarks (milliseconds) for the episode currently loaded. */
    fun bookmarks(): List<Long> {
        val ep = _ui.value.episode ?: return emptyList()
        return store?.bookmarks(ep.id) ?: emptyList()
    }

    fun addBookmark() {
        val ep = _ui.value.episode ?: return
        store?.addBookmark(ep.id, _ui.value.positionMs, ep)
    }

    fun removeBookmark(positionMs: Long) {
        val ep = _ui.value.episode ?: return
        store?.removeBookmark(ep.id, positionMs)
    }

    fun stop() {
        pendingPlay = null
        controller?.stop()
        saveProgress()
        clearPendingSeek()
        endedEpisodeId = null
        nearEndMarkedId = null
        lastPeriodicSave = 0L
        controller?.clearMediaItems()
        _ui.value = _ui.value.copy(episode = null, isPlaying = false, positionMs = 0L, durationMs = 0L)
    }

    fun saveProgress() {
        val ep = _ui.value.episode ?: return
        val pos = _ui.value.positionMs
        val duration = _ui.value.durationMs
        // A finished episode starts from the top next time; everything else resumes in place.
        if (ep.id == endedEpisodeId || (duration > 240_000L && pos >= duration - 120_000L)) {
            store?.setProgress(ep.id, 0L)
            return
        }
        if (pos > 0) store?.setProgress(ep.id, pos)
    }

    private fun onEpisodeEnded() {
        val ep = _ui.value.episode ?: return
        endedEpisodeId = ep.id
        clearPendingSeek()
        store?.setProgress(ep.id, 0L)
        store?.setPlayed(ep.id, true)
        onPlayedChanged?.invoke(ep.id, true)
    }

    // ------------------------------------------------------------- sleep timer

    private var volumeBeforeSleep = 1f
    private var fadingForSleep = false

    fun startSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        // Never sample the volume while a fade is in progress — that would treat the faded value
        // as the user's volume and leave the player quiet forever after the timer ends.
        if (fadingForSleep) {
            fadingForSleep = false
            runCatching { controller?.volume = volumeBeforeSleep }
        } else {
            volumeBeforeSleep = controller?.volume ?: 1f
        }
        if (minutes <= 0) {
            sleepJob = null
            _ui.value = _ui.value.copy(sleepEndsAtMs = 0L)
            return
        }
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _ui.value = _ui.value.copy(sleepEndsAtMs = endsAt)
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            fadeOutAndPause()
            _ui.value = _ui.value.copy(sleepEndsAtMs = 0L)
            sleepJob = null
        }
    }

    private suspend fun fadeOutAndPause() {
        val c = controller ?: return
        if (!c.isPlaying) return
        fadingForSleep = true
        // Gentle fade before pausing so it does not jolt the listener awake.
        val steps = 20
        for (step in steps downTo 1) {
            runCatching { c.volume = (volumeBeforeSleep * (step / steps.toFloat())).coerceIn(0f, 1f) }
            delay(150)
        }
        c.pause()
        runCatching { c.volume = volumeBeforeSleep }
        fadingForSleep = false
        saveProgress()
    }

    fun cancelSleepTimer() {
        val wasFading = fadingForSleep
        sleepJob?.cancel()
        sleepJob = null
        fadingForSleep = false
        if (wasFading) runCatching { controller?.volume = volumeBeforeSleep }
        _ui.value = _ui.value.copy(sleepEndsAtMs = 0L)
    }

    fun sleepRemainingMs(): Long {
        val ends = _ui.value.sleepEndsAtMs
        return if (ends <= 0L) 0L else (ends - System.currentTimeMillis()).coerceAtLeast(0L)
    }
}
