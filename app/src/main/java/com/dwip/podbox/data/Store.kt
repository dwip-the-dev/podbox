package com.dwip.podbox.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the app remembers between launches: subscriptions, playback progress, favourites,
 * the last played episode and the optional self-hosted transcribe endpoint.
 */
class Store(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("podbox_store", Context.MODE_PRIVATE)

    // -------------------------------------------------------------- subscriptions

    fun subscriptions(): List<Podcast> {
        val raw = prefs.getString(KEY_SUBS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { Podcast.fromJson(it) }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveSubscriptions(list: List<Podcast>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SUBS, arr.toString()).apply()
    }

    fun subscribe(podcast: Podcast): List<Podcast> {
        if (podcast.feedUrl.isBlank()) return subscriptions()
        val current = subscriptions().toMutableList()
        if (current.none { it.feedUrl == podcast.feedUrl }) {
            current.add(0, podcast)
            saveSubscriptions(current)
        }
        return current
    }

    fun unsubscribe(podcast: Podcast): List<Podcast> {
        if (podcast.feedUrl.isBlank()) return subscriptions()
        val current = subscriptions().filterNot { it.feedUrl == podcast.feedUrl }
        saveSubscriptions(current)
        return current
    }

    fun isSubscribed(feedUrl: String): Boolean = subscriptions().any { it.feedUrl == feedUrl }

    // -------------------------------------------------------------- progress

    fun progressFor(episodeId: String): Long {
        if (episodeId.isBlank()) return 0L
        return prefs.getLong("progress_$episodeId", 0L)
    }

    fun setProgress(episodeId: String, ms: Long) {
        if (episodeId.isBlank()) return
        prefs.edit().putLong("progress_$episodeId", ms).apply()
    }

    // -------------------------------------------------------------- played

    fun played(): Set<String> {
        val raw = prefs.getString(KEY_PLAYED, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    fun setPlayed(episodeId: String, played: Boolean): Set<String> {
        val next = played().toMutableSet()
        if (played) next.add(episodeId) else next.remove(episodeId)
        val arr = JSONArray()
        next.forEach { arr.put(it) }
        prefs.edit().putString(KEY_PLAYED, arr.toString()).apply()
        return next
    }

    // -------------------------------------------------------------- favourites

    fun favourites(): Set<String> {
        val raw = prefs.getString(KEY_FAVS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }.toSet()
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun saveFavourites(ids: Set<String>) {
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs.edit().putString(KEY_FAVS, arr.toString()).apply()
    }

    fun isFavourite(episodeId: String): Boolean = favourites().contains(episodeId)

    fun toggleFavourite(episodeId: String): Boolean {
        val current = favourites().toMutableSet()
        val added = if (current.contains(episodeId)) {
            current.remove(episodeId); false
        } else {
            current.add(episodeId); true
        }
        saveFavourites(current)
        return added
    }

    // -------------------------------------------------------------- last played

    fun lastEpisode(): Episode? {
        val raw = prefs.getString(KEY_LAST_EPISODE, null) ?: return null
        return try {
            Episode.fromJson(JSONObject(raw))
        } catch (_: Throwable) {
            null
        }
    }

    fun saveLastEpisode(episode: Episode?) {
        if (episode == null) {
            prefs.edit().remove(KEY_LAST_EPISODE).apply()
        } else {
            prefs.edit().putString(KEY_LAST_EPISODE, episode.toJson().toString()).apply()
        }
    }

    // -------------------------------------------------------------- queue

    fun queue(): List<Episode> {
        val raw = prefs.getString(KEY_QUEUE, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { Episode.fromJson(it) }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveQueue(list: List<Episode>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_QUEUE, arr.toString()).apply()
    }

    // -------------------------------------------------------------- settings

    var transcribeEndpoint: String?
        get() = prefs.getString(KEY_TRANSCRIBE, null)?.ifBlank { null }
        set(value) {
            prefs.edit().putString(KEY_TRANSCRIBE, value?.trim() ?: "").apply()
        }

    var captionsEnabled: Boolean
        get() = prefs.getBoolean(KEY_CC, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CC, value).apply()
        }

    /** Master switch for generating captions from the Worker / Groq when the feed has none. */
    var captionsAutoGenerate: Boolean
        get() = prefs.getBoolean(KEY_CC_AUTO, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CC_AUTO, value).apply()
        }

    /** On-device Whisper (bundled 75 MB tiny.en model). On by default: works offline, no key. */
    var onDeviceCaptions: Boolean
        get() = prefs.getBoolean(KEY_CC_ON_DEVICE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CC_ON_DEVICE, value).apply()
        }

    var sleepTimerMinutes: Int
        get() = prefs.getInt(KEY_SLEEP, 0)
        set(value) {
            prefs.edit().putInt(KEY_SLEEP, value).apply()
        }

    var playbackSpeed: Float
        get() = prefs.getFloat(KEY_SPEED, 1f)
        set(value) {
            prefs.edit().putFloat(KEY_SPEED, value).apply()
        }

    // -------------------------------------------------------------- local profile

    var userName: String?
        get() = prefs.getString(KEY_USER_NAME, null)?.ifBlank { null }
        set(value) {
            prefs.edit().putString(KEY_USER_NAME, value?.trim() ?: "").apply()
        }

    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()
        }

    // -------------------------------------------------------------- downloads

    fun downloads(): List<Episode> {
        val raw = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { Episode.fromJson(it) }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveDownloads(list: List<Episode>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_DOWNLOADS, arr.toString()).apply()
    }

    // -------------------------------------------------------------- bookmarks

    fun bookmarks(episodeId: String): List<Long> {
        if (episodeId.isBlank()) return emptyList()
        val raw = prefs.getString("bookmarks_$episodeId", null) ?: return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }.sorted()
    }

    fun addBookmark(episodeId: String, positionMs: Long, episode: Episode? = null): List<Long> {
        if (episodeId.isBlank()) return emptyList()
        val next = (bookmarks(episodeId) + positionMs).distinct().sorted()
        val editor = prefs.edit().putString("bookmarks_$episodeId", next.joinToString(","))
        if (episode != null) editor.putString("bookmark_ep_$episodeId", episode.toJson().toString())
        editor.apply()
        return next
    }

    fun removeBookmark(episodeId: String, positionMs: Long): List<Long> {
        if (episodeId.isBlank()) return emptyList()
        val next = bookmarks(episodeId).filterNot { it == positionMs }
        val editor = prefs.edit().putString("bookmarks_$episodeId", next.joinToString(","))
        if (next.isEmpty()) editor.remove("bookmark_ep_$episodeId")
        editor.apply()
        return next
    }

    /** All bookmarked moments with their episode metadata, newest first. */
    fun allBookmarks(): List<Pair<Episode, Long>> {
        val out = mutableListOf<Pair<Episode, Long>>()
        for (key in prefs.all.keys.toList()) {
            if (!key.startsWith("bookmarks_")) continue
            val id = key.removePrefix("bookmarks_")
            if (id.isBlank()) continue
            val meta = prefs.getString("bookmark_ep_$id", null)
                ?.let { runCatching { Episode.fromJson(JSONObject(it)) }.getOrNull() }
                ?: continue
            for (ms in bookmarks(id)) out += meta to ms
        }
        return out.sortedWith(compareByDescending<Pair<Episode, Long>> { it.first.pubDate }.thenBy { it.second })
    }

    // -------------------------------------------------------------- history & auto-download

    var autoDownload: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DOWNLOAD, false)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD, value).apply() }

    fun history(): List<Episode> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> Episode.fromJson(o) } }
        }.getOrDefault(emptyList())
    }

    fun recordHistory(episode: Episode) {
        val next = (listOf(episode) + history()).distinctBy { it.id }.take(30)
        val arr = JSONArray()
        next.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    // -------------------------------------------------------------- playback extras

    var skipSilence: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()
        }

    // -------------------------------------------------------------- transcription

    var transcribeKey: String?
        get() = prefs.getString(KEY_TRANSCRIBE_KEY, null)?.ifBlank { null }
        set(value) {
            prefs.edit().putString(KEY_TRANSCRIBE_KEY, value?.trim() ?: "").apply()
        }

    var transcribeModel: String
        get() = prefs.getString(KEY_TRANSCRIBE_MODEL, "whisper-large-v3-turbo")?.ifBlank { "whisper-large-v3-turbo" } ?: "whisper-large-v3-turbo"
        set(value) {
            prefs.edit().putString(KEY_TRANSCRIBE_MODEL, value.trim().ifBlank { "whisper-large-v3-turbo" }).apply()
        }

    var profileImagePath: String?
        get() = prefs.getString(KEY_PROFILE_IMAGE, null)?.trim()?.takeIf { it.isNotBlank() && java.io.File(it).exists() }
        set(value) {
            prefs.edit().putString(KEY_PROFILE_IMAGE, value?.trim()?.ifBlank { null }).apply()
        }

    var interests: List<String>
        get() = prefs.getString(KEY_INTERESTS, null)
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(value) {
            prefs.edit().putString(KEY_INTERESTS, value.joinToString("|")).apply()
        }

    /** Wipes everything the app stored locally. */
    fun clearAll() {
        prefs.edit().clear().apply()
    }

    // -------------------------------------------------------------- local backup

    /** Everything the app remembers (shows, progress, queue, settings…) as one JSON document. */
    fun exportAll(): String {
        val data = JSONObject()
        // Values carry their original type: org.json collapses large numbers into Int/Double on
        // Android, which used to corrupt progress (Long) and playback speed (Float) on restore.
        for ((key, value) in prefs.all) {
            data.put(
                key,
                when (value) {
                    is Boolean -> "b:$value"
                    is Int -> "i:$value"
                    is Long -> "l:$value"
                    is Float -> "f:$value"
                    is String -> "s:$value"
                    else -> continue
                },
            )
        }
        return JSONObject()
            .put("app", "podbox")
            .put("version", 1)
            .put("savedAt", System.currentTimeMillis())
            .put("data", data)
            .toString(2)
    }

    /** Restores a document produced by [exportAll]. Returns false for anything else. */
    fun importAll(json: String): Boolean {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return false
        if (root.optString("app") != "podbox") return false
        val data = root.optJSONObject("data") ?: return false
        if (data.length() == 0) return false

        // Validate every entry before touching storage, so a corrupt document can never
        // leave SharedPreferences half-cleared.
        val entries = mutableMapOf<String, Any?>()
        for (key in data.keys()) {
            if (key.isBlank()) return false
            val raw = data.optString(key)
            val value: Any? = when {
                raw.startsWith("b:") -> runCatching { raw.substring(2).toBooleanStrict() }.getOrNull() ?: return false
                raw.startsWith("i:") -> runCatching { raw.substring(2).toInt() }.getOrNull() ?: return false
                raw.startsWith("l:") -> runCatching { raw.substring(2).toLong() }.getOrNull() ?: return false
                raw.startsWith("f:") -> runCatching { raw.substring(2).toFloat() }.getOrNull() ?: return false
                raw.startsWith("s:") -> raw.substring(2)
                else -> return false
            }
            entries[key] = value
        }

        val editor = prefs.edit()
        editor.clear()
        for ((key, value) in entries) {
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                else -> return false
            }
        }
        return editor.commit()
    }

    companion object {
        private const val KEY_PLAYED = "played"
        private const val KEY_SUBS = "subscriptions"
        private const val KEY_FAVS = "favourites"
        private const val KEY_LAST_EPISODE = "last_episode"
        private const val KEY_QUEUE = "queue"
        private const val KEY_TRANSCRIBE = "transcribe_endpoint"
        private const val KEY_CC = "captions_enabled"
        private const val KEY_CC_AUTO = "captions_auto_generate"
        private const val KEY_CC_ON_DEVICE = "captions_on_device"
        private const val KEY_SLEEP = "sleep_timer_minutes"
        private const val KEY_SPEED = "playback_speed"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_ONBOARDED = "onboarded"
        private const val KEY_INTERESTS = "interests"
        private const val KEY_DOWNLOADS = "downloads"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_TRANSCRIBE_KEY = "transcribe_key"
        private const val KEY_TRANSCRIBE_MODEL = "transcribe_model"
        private const val KEY_PROFILE_IMAGE = "profile_image_path"
        private const val KEY_AUTO_DOWNLOAD = "auto_download"
        private const val KEY_HISTORY = "playback_history"
    }
}
