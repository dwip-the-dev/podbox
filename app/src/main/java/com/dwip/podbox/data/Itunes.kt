package com.dwip.podbox.data

import org.json.JSONObject

/**
 * Podcast discovery uses Apple's public iTunes Search API. No key, no quota worth worrying about,
 * and it returns the RSS feedUrl we need to actually play episodes.
 */
object Itunes {

    private const val SEARCH = "https://itunes.apple.com/search"
    private const val LOOKUP = "https://itunes.apple.com/lookup"

    val genres = listOf(
        "Technology",
        "True Crime",
        "Comedy",
        "News",
        "Science",
        "History",
        "Business",
        "Health",
        "Society & Culture",
        "Sports",
        "Arts",
        "Education",
        "Fiction",
        "Kids & Family",
        "Music",
        "TV & Film",
    )

    suspend fun search(term: String, limit: Int = 30): List<Podcast> {
        if (term.isBlank()) return emptyList()
        val url = "$SEARCH?media=podcast&entity=podcast&limit=$limit&term=${Net.enc(term)}"
        val body = Net.getText(url) ?: return emptyList()
        return parseResults(body)
    }

    suspend fun popular(term: String, limit: Int = 20): List<Podcast> {
        return search(term, limit)
    }

    private fun parseResults(body: String): List<Podcast> {
        val out = mutableListOf<Podcast>()
        val seenFeeds = mutableSetOf<String>()
        try {
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return emptyList()
            for (i in 0 until results.length()) {
                val o = results.optJSONObject(i) ?: continue
                val feed = o.optString("feedUrl").trim()
                if (feed.isBlank() || !seenFeeds.add(feed)) continue
                out.add(
                    Podcast(
                        id = o.optString("collectionId", feed),
                        title = o.optString("collectionName", "Podcast"),
                        author = o.optString("artistName", ""),
                        artwork = o.optString("artworkUrl600").ifBlank {
                            o.optString("artworkUrl100").ifBlank { null }
                        },
                        feedUrl = feed,
                        description = null,
                        genre = o.optString("primaryGenreName").ifBlank { null },
                    )
                )
            }
        } catch (_: Throwable) {
        }
        return out
    }

    /** Enriches a search result with the description from the feed-less lookup endpoint. */
    suspend fun lookupPodcast(id: String): Podcast? {
        val body = Net.getText("$LOOKUP?id=${Net.enc(id)}&entity=podcast") ?: return null
        return parseResults(body).firstOrNull()
    }
}
