package com.dwip.podbox.data

import org.json.JSONArray
import org.json.JSONObject

data class Podcast(
    val id: String,
    val title: String,
    val author: String,
    val artwork: String?,
    val feedUrl: String,
    val description: String? = null,
    val genre: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("author", author)
        put("artwork", artwork ?: "")
        put("feedUrl", feedUrl)
        put("description", description ?: "")
        put("genre", genre ?: "")
    }

    companion object {
        fun fromJson(o: JSONObject): Podcast? {
            val feed = o.optString("feedUrl")
            if (feed.isBlank()) return null
            return Podcast(
                id = o.optString("id", feed).ifBlank { feed },
                title = o.optString("title", "Podcast"),
                author = o.optString("author", ""),
                artwork = o.optString("artwork").ifBlank { null },
                feedUrl = feed,
                description = o.optString("description").ifBlank { null },
                genre = o.optString("genre").ifBlank { null },
            )
        }
    }
}

data class TranscriptRef(val url: String, val type: String)

data class Episode(
    val id: String,
    val podcastTitle: String,
    val podcastArtwork: String?,
    val title: String,
    val description: String?,
    val audioUrl: String,
    val pubDate: Long,
    val durationSec: Long,
    val transcripts: List<TranscriptRef> = emptyList(),
    val chaptersUrl: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("podcastTitle", podcastTitle)
        put("podcastArtwork", podcastArtwork ?: "")
        put("title", title)
        put("description", description ?: "")
        put("audioUrl", audioUrl)
        put("pubDate", pubDate)
        put("durationSec", durationSec)
        put("chaptersUrl", chaptersUrl ?: "")
        put("transcripts", JSONArray().apply {
            transcripts.forEach { t ->
                put(JSONObject().apply { put("url", t.url); put("type", t.type) })
            }
        })
    }

    companion object {
        fun fromJson(o: JSONObject): Episode? {
            val audio = o.optString("audioUrl")
            if (audio.isBlank()) return null
            val arr = o.optJSONArray("transcripts") ?: JSONArray()
            val refs = mutableListOf<TranscriptRef>()
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val u = r.optString("url")
                if (u.isNotBlank()) refs.add(TranscriptRef(u, r.optString("type", "text/vtt")))
            }
            return Episode(
                id = o.optString("id", audio).ifBlank { audio },
                podcastTitle = o.optString("podcastTitle", ""),
                podcastArtwork = o.optString("podcastArtwork").ifBlank { null },
                title = o.optString("title", "Episode"),
                description = o.optString("description").ifBlank { null },
                audioUrl = audio,
                pubDate = o.optLong("pubDate", 0L),
                durationSec = o.optLong("durationSec", 0L),
                transcripts = refs,
                chaptersUrl = o.optString("chaptersUrl").ifBlank { null },
            )
        }
    }
}

/** One caption line, already time-synced to the audio. */
data class Cue(val startMs: Long, val endMs: Long, val text: String)
