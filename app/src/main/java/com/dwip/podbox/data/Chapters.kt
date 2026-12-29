package com.dwip.podbox.data

import org.json.JSONObject

/** A chapter marker published by the podcast (Podcasting 2.0 <podcast:chapters>). */
data class Chapter(val startMs: Long, val title: String, val image: String? = null)

object Chapters {

    /** Loads chapters from a podcast:chapters JSON URL. Returns an empty list on any failure. */
    suspend fun load(url: String): List<Chapter> {
        if (url.isBlank()) return emptyList()
        val body = Net.getText(url) ?: return emptyList()
        return parse(body)
    }

    fun parse(body: String): List<Chapter> {
        val out = mutableListOf<Chapter>()
        try {
            val root = JSONObject(body.trim())
            val arr = root.optJSONArray("chapters") ?: return emptyList()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                // startTime may be a number (seconds) or a string; fall back to "start" attribute
                val startRaw = if (o.has("startTime")) o.opt("startTime") else if (o.has("start")) o.opt("start") else null
                val start = when (startRaw) {
                    is Number -> startRaw.toDouble()
                    is String -> parseStartSeconds(startRaw.trim())
                    else -> 0.0
                }
                val title = o.optString("title").trim().ifBlank { "Chapter ${i + 1}" }
                // support both "img" and "image" keys from Podcasting 2.0 spec
                val imageRaw = o.optString("img").trim().ifBlank { o.optString("image").trim().ifBlank { null } }
                out.add(Chapter((start * 1000).toLong().coerceAtLeast(0L), title, imageRaw))
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        return out.sortedBy { it.startMs }
    }

    private fun parseStartSeconds(raw: String): Double {
        if (raw.isBlank()) return 0.0
        raw.toDoubleOrNull()?.let { return it }
        if (raw.contains(':')) {
            var total = 0.0
            for (part in raw.split(':')) total = total * 60 + (part.trim().toDoubleOrNull() ?: 0.0)
            return total
        }
        return 0.0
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
