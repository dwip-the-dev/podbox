package com.dwip.podbox.data

import org.json.JSONObject

/** A chapter marker published by the podcast (Podcasting 2.0 <podcast:chapters>). */
data class Chapter(val startMs: Long, val title: String, val image: String? = null)

object Chapters {

    /** Loads chapters from a podcast:chapters JSON URL. Returns an empty list on any failure. */
    suspend fun load(url: String): List<Chapter> {
        val body = Net.getText(url) ?: return emptyList()
        return parse(body)
    }

    fun parse(body: String): List<Chapter> {
        val out = mutableListOf<Chapter>()
        try {
            val root = JSONObject(body)
            val arr = root.optJSONArray("chapters") ?: return emptyList()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val start = o.optDouble("startTime", 0.0)
                val title = o.optString("title").ifBlank { "Chapter ${i + 1}" }
                val image = o.optString("img").ifBlank { null }
                out.add(Chapter((start * 1000).toLong().coerceAtLeast(0L), title, image))
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        return out.sortedBy { it.startMs }
    }

    /** Index of the chapter that contains [positionMs], or -1. */
    fun activeIndex(chapters: List<Chapter>, positionMs: Long): Int {
        var index = -1
        for (i in chapters.indices) {
            if (chapters[i].startMs <= positionMs) {
                if (index == -1 || chapters[i].startMs >= chapters[index].startMs) index = i
            }
        }
        return index
    }
}
