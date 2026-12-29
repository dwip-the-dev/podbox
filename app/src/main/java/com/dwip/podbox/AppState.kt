package com.dwip.podbox

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dwip.podbox.data.Cue
import com.dwip.podbox.data.Episode
import com.dwip.podbox.data.Itunes
import com.dwip.podbox.data.Podcast
import com.dwip.podbox.data.Rss
import com.dwip.podbox.data.Store
import com.dwip.podbox.data.Transcripts
import com.dwip.podbox.data.Whisper
import com.dwip.podbox.play.PlayerHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * App-wide state holder. Small on purpose: Compose state plus a coroutine scope, no DI framework,
 * so the whole data flow is readable in one file.
 */
class AppState(context: Context) {

    private val appContext: Context = context.applicationContext
    val store = Store(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val feedCache = mutableMapOf<String, Rss.Feed>()
    private val transcriptCache = mutableMapOf<String, List<Cue>>()

    // ------------------------------------------------------------- local profile

    var userName by mutableStateOf(store.userName ?: "Listener")
        private set

    var onboarded by mutableStateOf(store.onboarded)
        private set

    var interests by mutableStateOf(store.interests)
        private set

    /** Local profile photo path; bumped revision tells the player to refresh captions after settings changes. */
    var profileImagePath by mutableStateOf(store.profileImagePath)
        private set

    var settingsRevision by mutableStateOf(0)
        private set

    var history by mutableStateOf(store.history())
        private set

    /** Live captions over the artwork — toggled by the CC button in the player top bar. */
    var captionsEnabled by mutableStateOf(store.captionsEnabled)
        private set

    fun applyCaptionsEnabled(enabled: Boolean) {
        store.captionsEnabled = enabled
        captionsEnabled = enabled
        settingsRevision++
    }

    /** Re-reads everything from storage after a backup restore. */
    fun reloadFromStore() {
        userName = store.userName ?: "Listener"
        onboarded = store.onboarded
        interests = store.interests
        profileImagePath = store.profileImagePath
        history = store.history()
        subscriptions = store.subscriptions()
        queue = store.queue()
        favourites = store.favourites()
        downloads = store.downloads()
        played = store.played()
        captionsEnabled = store.captionsEnabled
        settingsRevision++
    }

    /** Sleep timer that pauses when the current episode finishes. */
    var stopAtEpisodeEnd by mutableStateOf(false)
        private set

    fun setSleepEndOfEpisode() {
        PlayerHub.cancelSleepTimer()
        store.sleepTimerMinutes = 0
        stopAtEpisodeEnd = true
    }

    fun clearSleepEndOfEpisode() {
        stopAtEpisodeEnd = false
    }

    fun allBookmarks(): List<Pair<Episode, Long>> = store.allBookmarks()

    fun bookmarksFor(episodeId: String): List<Long> = store.bookmarks(episodeId)

    fun removeBookmark(episodeId: String, positionMs: Long) {
        store.removeBookmark(episodeId, positionMs)
    }

    fun updateProfileImage(uri: android.net.Uri) {
        val target = java.io.File(appContext.filesDir, "profile.jpg")
        runCatching {
            val input = appContext.contentResolver.openInputStream(uri)
            if (input == null) {
                target.delete()
                store.profileImagePath = null
                profileImagePath = null
                return@runCatching
            }
            input.use { src ->
                target.outputStream().use { out -> src.copyTo(out) }
            }
            store.profileImagePath = if (target.length() > 0) target.absolutePath else null
            profileImagePath = store.profileImagePath
        }
    }

    fun clearProfileImage() {
        java.io.File(appContext.filesDir, "profile.jpg").delete()
        store.profileImagePath = null
        profileImagePath = null
    }

    fun notifySettingsChanged() {
        settingsRevision++
    }

    fun updateName(name: String) {
        store.userName = name
        userName = name
    }

    fun finishOnboarding(name: String, picked: List<String>) {
        store.userName = name
        store.interests = picked
        store.onboarded = true
        userName = name
        interests = picked
        onboarded = true
        loadDiscover(force = true)
    }

    // ------------------------------------------------------------- subscriptions

    var subscriptions by mutableStateOf(store.subscriptions())
        private set

    var latestEpisodes by mutableStateOf<List<Episode>>(emptyList())
        private set

    var feedLoading by mutableStateOf(false)
        private set

    // ------------------------------------------------------------- discover

    var discover by mutableStateOf<Map<String, List<Podcast>>>(emptyMap())
        private set

    var discoverLoading by mutableStateOf(false)
        private set

    var discoverExtra by mutableStateOf<List<Pair<String, List<Podcast>>>>(emptyList())
        private set

    var discoverMoreLoading by mutableStateOf(false)
        private set

    private val extraTopics = listOf(
        "Trending Podcasts", "Best Podcasts", "New Podcasts", "Podcast Interviews",
        "Storytelling", "Daily News", "Mindfulness", "Startups", "Books", "Film",
        "Music", "History", "Comedy", "True Crime Stories", "Science Explained",
        "Health & Wellness", "Culture", "Ideas", "Big Ideas", "Conversations",
    )
    private var extraTopicIndex = 0
    private val seenExtraFeeds = mutableSetOf<String>()

    // ------------------------------------------------------------- search

    var searchQuery by mutableStateOf("")
        private set

    var searchResults by mutableStateOf<List<Podcast>>(emptyList())
        private set

    var searching by mutableStateOf(false)
        private set

    // ------------------------------------------------------------- podcast detail

    var detailPodcast by mutableStateOf<Podcast?>(null)
        private set

    var detailEpisodes by mutableStateOf<List<Episode>>(emptyList())
        private set

    var detailLoading by mutableStateOf(false)
        private set

    // ------------------------------------------------------------- transcript

    var transcriptEpisode by mutableStateOf<Episode?>(null)
        private set

    var transcriptCues by mutableStateOf<List<Cue>>(emptyList())
        private set

    var transcriptParagraphs by mutableStateOf<List<Transcripts.Paragraph>>(emptyList())
        private set

    var transcriptLoading by mutableStateOf(false)
        private set

    var transcriptMessage by mutableStateOf<String?>(null)
        private set

    // ------------------------------------------------------------- queue / favourites

    var queue by mutableStateOf(store.queue())
        private set

    var favourites by mutableStateOf(store.favourites())
        private set

    var downloads by mutableStateOf(store.downloads())
        private set

    var played by mutableStateOf(store.played())
        private set

    var chapters by mutableStateOf<List<com.dwip.podbox.data.Chapter>>(emptyList())
        private set

    var chapterEpisodeId by mutableStateOf<String?>(null)
        private set

    var transcriptStatus by mutableStateOf<String?>(null)
        private set

    // ------------------------------------------------------------- actions

    fun start() {
        PlayerHub.init(appContext, store)
        PlayerHub.onPlayedChanged = { id, played ->
            this.played = store.setPlayed(id, played)
        }
        PlayerHub.onFinished = {
            if (stopAtEpisodeEnd) {
                stopAtEpisodeEnd = false
                PlayerHub.pause()
                PlayerHub.cancelSleepTimer()
            } else {
                playNextFromQueue()
            }
        }
        restoreLastPlayed()
        refreshSubscriptions()
        if (discover.isEmpty()) loadDiscover()
    }

    /** Brings the last episode back onto the mini player, paused where you left it. */
    private fun restoreLastPlayed() {
        val last = store.lastEpisode() ?: return
        PlayerHub.restore(last, store.progressFor(last.id))
    }

    fun togglePlayed(episode: Episode) {
        val isPlayed = played.contains(episode.id)
        played = store.setPlayed(episode.id, !isPlayed)
        if (!isPlayed) store.setProgress(episode.id, 0L)
    }

    private var refreshJob: kotlinx.coroutines.Job? = null

    fun refreshSubscriptions(force: Boolean = false) {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            feedLoading = true
            try {
                val subs = subscriptions
                if (force) subs.forEach { feedCache.remove(it.feedUrl) }
                val episodes = mutableListOf<Episode>()
                withContext(Dispatchers.IO) {
                    subs.forEach { podcast ->
                        val feed = feedCache[podcast.feedUrl] ?: run {
                            val xml = com.dwip.podbox.data.Net.getText(podcast.feedUrl)
                            val parsed = xml?.let { Rss.parse(it, podcast.feedUrl) }
                            if (parsed != null) feedCache[podcast.feedUrl] = parsed
                            parsed
                        }
                        if (feed != null) {
                            synchronized(episodes) { episodes.addAll(feed.episodes.take(4)) }
                        }
                    }
                }
                if (!isActive) return@launch
                val fresh = episodes.distinctBy { it.id }.sortedByDescending { it.pubDate }.take(60)
                latestEpisodes = fresh
                if (store.autoDownload) {
                    val cutoff = System.currentTimeMillis() - 7 * 86_400_000L
                    val already = downloads.map { it.id }.toSet()
                    fresh.filter { it.pubDate >= cutoff && it.id !in already && store.progressFor(it.id) == 0L }
                        .take(3)
                        .forEach { download(it) }
                }
            } finally {
                if (refreshJob === coroutineContext[kotlinx.coroutines.Job]) feedLoading = false
            }
        }
    }

    fun subscribe(podcast: Podcast) {
        subscriptions = store.subscribe(podcast)
        refreshSubscriptions()
    }

    fun unsubscribe(podcast: Podcast) {
        subscriptions = store.unsubscribe(podcast)
        refreshSubscriptions()
    }

    fun isSubscribed(feedUrl: String): Boolean = subscriptions.any { it.feedUrl == feedUrl }

    private var discoverJob: kotlinx.coroutines.Job? = null

    fun loadDiscover(force: Boolean = false) {
        if (!force && discoverLoading) return
        if (!force && discover.isNotEmpty()) return
        // A forced reload (e.g. finishing onboarding with picked interests) supersedes any
        // in-flight default load instead of being dropped.
        if (force) discoverJob?.cancel()
        discoverLoading = true
        discoverJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val map = mutableMapOf<String, List<Podcast>>()
                    val picks = if (interests.isNotEmpty()) interests.take(6)
                    else listOf("Technology", "True Crime", "Comedy", "News", "Science", "History")
                    picks.forEach { genre ->
                        val list = Itunes.popular(genre, 12)
                        if (list.isNotEmpty()) map[genre] = list
                    }
                    map
                }
                if (result.isNotEmpty()) discover = result
            } finally {
                if (discoverJob === coroutineContext[kotlinx.coroutines.Job]) discoverLoading = false
            }
        }
    }

    /** Lazily loads a Discover genre the user tapped (or retries it). */
    fun loadGenre(genre: String, force: Boolean = false) {
        if (!force && discover.containsKey(genre)) return
        if (discoverLoading) return
        discoverLoading = true
        scope.launch {
            try {
                val list = withContext(Dispatchers.IO) { Itunes.popular(genre, 20) }
                if (list.isNotEmpty()) discover = discover + (genre to list)
            } finally {
                discoverLoading = false
            }
        }
    }

    /** Loads another shelf of podcasts for the endless home feed. */
    fun loadMoreDiscover() {
        if (discoverMoreLoading) return
        if (extraTopicIndex >= extraTopics.size) return
        discoverMoreLoading = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val topic = extraTopics[extraTopicIndex]
                    val list = Itunes.search(topic, 24).filter { seenExtraFeeds.add(it.feedUrl) }
                    extraTopicIndex++
                    if (list.isNotEmpty()) topic to list else null
                }
                if (result != null) discoverExtra = discoverExtra + result
            } finally {
                discoverMoreLoading = false
            }
        }
    }

    private var searchJob: kotlinx.coroutines.Job? = null

    fun updateSearchQuery(query: String) {
        searchQuery = query
    }

    fun runSearch() {
        val q = searchQuery.trim()
        searchJob?.cancel()
        if (q.length < 2) {
            searchResults = emptyList()
            searching = false
            return
        }
        searchJob = scope.launch {
            searching = true
            try {
                val result = withContext(Dispatchers.IO) { Itunes.search(q, 40) }
                if (searchQuery.trim() == q) {
                    searchResults = result
                }
            } finally {
                if (searchQuery.trim() == q) searching = false
            }
        }
    }

    private var detailJob: kotlinx.coroutines.Job? = null

    fun openPodcast(podcast: Podcast, force: Boolean = false) {
        detailJob?.cancel()
        detailPodcast = podcast
        detailEpisodes = emptyList()
        detailLoading = true
        if (force) feedCache.remove(podcast.feedUrl)
        detailJob = scope.launch {
            try {
                val feed = withContext(Dispatchers.IO) { loadFeed(podcast.feedUrl, force) }
                if (detailPodcast?.feedUrl == podcast.feedUrl) {
                    detailEpisodes = feed?.episodes?.distinctBy { it.id } ?: emptyList()
                    detailLoading = false
                }
            } finally {
                if (detailJob === coroutineContext[kotlinx.coroutines.Job] && detailPodcast?.feedUrl == podcast.feedUrl) detailLoading = false
            }
        }
    }

    private suspend fun loadFeed(feedUrl: String, force: Boolean = false): Rss.Feed? {
        if (!force) feedCache[feedUrl]?.let { return it }
        val xml = com.dwip.podbox.data.Net.getText(feedUrl) ?: return null
        val parsed = Rss.parse(xml, feedUrl) ?: return null
        feedCache[feedUrl] = parsed
        return parsed
    }

    // ------------------------------------------------------------- transcript

    fun loadChapters(episode: Episode) {
        val url = episode.chaptersUrl
        if (url.isNullOrBlank()) {
            chapters = emptyList()
            return
        }
        if (chapterEpisodeId == episode.id && chapters.isNotEmpty()) return
        chapterEpisodeId = episode.id
        chapters = emptyList()
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { com.dwip.podbox.data.Chapters.load(url) }
            if (chapterEpisodeId == episode.id) chapters = loaded
        }
    }

    private var transcriptJob: kotlinx.coroutines.Job? = null

    fun loadTranscript(episode: Episode, force: Boolean = false) {
        if (!force && transcriptEpisode?.id == episode.id && transcriptCues.isNotEmpty()) return
        if (!force && transcriptEpisode?.id == episode.id && transcriptLoading) return
        transcriptJob?.cancel()
        transcriptEpisode = episode
        transcriptCues = emptyList()
        transcriptParagraphs = emptyList()
        transcriptMessage = null
        transcriptLoading = true

        transcriptJob = scope.launch {
            try {
            val captionDir = java.io.File(appContext.filesDir, "captions")
            val ramCache = transcriptCache[episode.id]
            val cached = ramCache?.takeIf { it.isNotEmpty() } ?: withContext(Dispatchers.IO) {
                Transcripts.cached(captionDir, episode.id)
            }.ifEmpty { null }
            val cues = if (cached != null) {
                transcriptCache[episode.id] = cached
                cached
            } else {
                val published = withContext(Dispatchers.IO) { Transcripts.published(episode) }
                val result = if (published.isNotEmpty()) {
                    published
                } else if (!store.captionsAutoGenerate) {
                    emptyList()
                } else {
                    // Primary route: the bundled on-device Whisper model (offline, no key).
                    var onDeviceCues = emptyList<Cue>()
                    if (store.onDeviceCaptions && Whisper.isBundled(appContext)) {
                        if (transcriptEpisode?.id == episode.id) transcriptStatus = "Transcribing on device…"
                        onDeviceCues = Whisper.transcribeUrl(
                            context = appContext,
                            audioUrl = episode.audioUrl,
                            onStatus = { msg ->
                                scope.launch(Dispatchers.Main) {
                                    if (transcriptEpisode?.id == episode.id) transcriptStatus = msg
                                }
                            },
                            onPartial = { partial ->
                                // Show captions as each 5-minute block finishes.
                                if (partial.isNotEmpty() && transcriptEpisode?.id == episode.id) {
                                    withContext(Dispatchers.Main) {
                                        if (transcriptEpisode?.id == episode.id) {
                                            transcriptCues = partial
                                            transcriptParagraphs = Transcripts.paragraphs(partial)
                                        }
                                    }
                                }
                            },
                        )
                    }
                    // Fallback: the Worker / Groq race, only when on-device produced nothing.
                    val remoteReady = onDeviceCues.isEmpty() &&
                        (!store.transcribeEndpoint.isNullOrBlank() || !store.transcribeKey.isNullOrBlank())
                    if (remoteReady && transcriptEpisode?.id == episode.id) {
                        transcriptStatus = "Generating synced captions with Cloudflare…"
                    }
                    val generated = if (onDeviceCues.isNotEmpty()) onDeviceCues else if (remoteReady) Transcripts.generate(
                        episode = episode,
                        serverBase = store.transcribeEndpoint,
                        apiKey = store.transcribeKey,
                        workDir = java.io.File(appContext.cacheDir, "transcribe"),
                    ) else emptyList()
                    transcriptStatus = null
                    generated
                }
                if (result.isNotEmpty()) {
                    transcriptCache[episode.id] = result
                    withContext(Dispatchers.IO) { Transcripts.cache(captionDir, episode.id, result) }
                }
                result
            }
            if (transcriptEpisode?.id == episode.id) {
                transcriptCues = cues
                transcriptParagraphs = Transcripts.paragraphs(cues)
                transcriptMessage = when {
                    cues.isNotEmpty() -> null
                    !store.captionsAutoGenerate ->
                        "Automatic caption generation is off. Turn it on in Settings to generate captions."
                    episode.transcripts.isEmpty() && store.onDeviceCaptions && !Whisper.isBundled(appContext) ->
                        "The on-device model is missing from this build. Turn on Cloudflare / Groq in Settings and try again."
                    episode.transcripts.isEmpty() ->
                        "Caption generation failed for this episode. Check your Worker endpoint or Groq key in Settings and try again."
                    else -> "The transcript link in this feed did not return any captions."
                }
                transcriptStatus = null
                transcriptLoading = false
            }
            } finally {
                if (transcriptJob === coroutineContext[kotlinx.coroutines.Job] && transcriptEpisode?.id == episode.id) {
                    transcriptLoading = false
                    transcriptStatus = null
                }
            }
        }
    }

    // ------------------------------------------------------------- playback helpers

    fun play(episode: Episode) {
        PlayerHub.play(episode)
        store.saveLastEpisode(episode)
        store.recordHistory(episode)
        history = store.history()
    }

    /** Jumps to a saved moment without accidentally toggling the current episode off. */
    fun playAt(episode: Episode, ms: Long) {
        if (PlayerHub.ui.value.episode?.id == episode.id) {
            PlayerHub.seekTo(ms)
            if (!PlayerHub.ui.value.isPlaying) PlayerHub.toggle()
        } else {
            play(episode)
            PlayerHub.seekTo(ms)
        }
    }

    fun download(episode: Episode) {
        com.dwip.podbox.data.Downloads.start(appContext, episode, onDone = { done ->
            scope.launch(Dispatchers.Main) {
                if (downloads.none { it.id == done.id }) {
                    downloads = downloads + done
                    store.saveDownloads(downloads)
                }
            }
        })
    }

    fun deleteDownload(episode: Episode) {
        com.dwip.podbox.data.Downloads.remove(appContext, episode.id)
        downloads = downloads.filterNot { it.id == episode.id }
        store.saveDownloads(downloads)
    }

    /** Downloads when missing/failed, cancels when running, removes only when the file truly exists. */
    fun toggleDownload(episode: Episode) {
        val state = com.dwip.podbox.data.Downloads.states.value[episode.id]
        when (state?.status) {
            com.dwip.podbox.data.DownloadStatus.QUEUED,
            com.dwip.podbox.data.DownloadStatus.RUNNING -> {
                com.dwip.podbox.data.Downloads.cancel(episode.id)
                return
            }
            com.dwip.podbox.data.DownloadStatus.FAILED -> {
                download(episode)
                return
            }
            else -> Unit
        }
        val saved = com.dwip.podbox.data.Downloads.isDownloaded(appContext, episode.id) ||
            downloads.any { it.id == episode.id }
        if (saved) deleteDownload(episode) else download(episode)
    }

    fun playNext(episode: Episode) {
        val updated = queue.filterNot { it.id == episode.id }
        queue = listOf(episode) + updated
        store.saveQueue(queue)
    }

    fun addToQueue(episode: Episode) {
        val updated = queue.toMutableList()
        if (updated.none { it.id == episode.id }) {
            updated.add(episode)
        }
        queue = updated
        store.saveQueue(updated)
    }

    fun removeFromQueue(episode: Episode) {
        val updated = queue.filterNot { it.id == episode.id }
        queue = updated
        store.saveQueue(updated)
    }

    fun playNextFromQueue() {
        val next = queue.firstOrNull()
        if (next != null) {
            removeFromQueue(next)
            play(next)
        }
    }

    /** Mini-player skip: play the queued episode, else the next fresh episode after the current one. */
    fun skipNext() {
        val next = queue.firstOrNull()
        if (next != null) {
            removeFromQueue(next)
            play(next)
            return
        }
        val current = PlayerHub.ui.value.episode
        val pool = latestEpisodes
        if (pool.size <= 1) return
        val idx = pool.indexOfFirst { it.id == current?.id }
        play(pool[(idx + 1).mod(pool.size)])
    }

    fun toggleFavourite(episode: Episode) {
        store.toggleFavourite(episode.id)
        favourites = store.favourites()
    }

    fun isFavourite(episodeId: String): Boolean = favourites.contains(episodeId)

    // ------------------------------------------------------------- memories

    var searchTarget: Episode? by mutableStateOf(null)

    /** Wipes preferences, downloaded audio and in-memory state, returning to onboarding. */
    fun clearAllData() {
        refreshJob?.cancel()
        searchJob?.cancel()
        detailJob?.cancel()
        transcriptJob?.cancel()
        PlayerHub.cancelSleepTimer()
        PlayerHub.stop()
        com.dwip.podbox.data.Downloads.directory(appContext).listFiles()?.forEach { it.delete() }
        java.io.File(appContext.filesDir, "captions").listFiles()?.forEach { it.delete() }
        java.io.File(appContext.filesDir, "captions").delete()
        java.io.File(appContext.filesDir, "profile.jpg").delete()
        store.clearAll()
        transcriptCache.clear()
        feedCache.clear()
        searchTarget = null
        transcriptCues = emptyList()
        transcriptParagraphs = emptyList()
        transcriptEpisode = null
        transcriptStatus = null
        transcriptMessage = null
        discover = emptyMap()
        detailEpisodes = emptyList()
        captionsEnabled = store.captionsEnabled
        subscriptions = emptyList()
        latestEpisodes = emptyList()
        queue = emptyList()
        favourites = emptySet()
        downloads = emptyList()
        played = emptySet()
        history = emptyList()
        interests = emptyList()
        profileImagePath = null
        stopAtEpisodeEnd = false
        onboarded = false
    }

    /** Called when opening the player straight from a transcript search hit. */
    fun rememberTranscriptEpisode(episode: Episode) {
        transcriptEpisode = episode
    }

}
