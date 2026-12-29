package com.dwip.podbox.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Reads an RSS 2.0 podcast feed. No third-party XML library: Android's pull parser is fast and
 * already on the device, and podcast feeds are the one thing that must never break.
 *
 * Handles: itunes:duration / itunes:image / itunes:author, Podcasting 2.0 <podcast:transcript>
 * (the free, already-published subtitle track), media:content, and CDATA descriptions.
 */
object Rss {

    data class Feed(val podcast: Podcast, val episodes: List<Episode>)

    fun parse(xml: String, feedUrl: String): Feed? {
        val parsed = try {
            parseInternal(xml, feedUrl)
        } catch (_: Throwable) {
            null
        }
        if (parsed != null && parsed.episodes.isNotEmpty()) return parsed
        // Some feeds contain malformed XML or entities that make a strict pull parser bail.
        // Fall back to a tolerant tag scan so episodes still show up.
        val fallback = try {
            parseFallback(xml, feedUrl)
        } catch (_: Throwable) {
            null
        }
        return when {
            fallback != null && fallback.episodes.isNotEmpty() -> fallback
            parsed != null -> parsed
            else -> fallback
        }
    }

    private fun uniqueEpisodes(episodes: List<Episode>): List<Episode> {
        val seen = mutableSetOf<String>()
        return episodes.mapIndexed { index, ep ->
            if (seen.add(ep.id)) ep
            else ep.copy(id = "${ep.id}#$index")
        }
    }

    private val itemBlockRegex = Regex("<item\\b[^>]*>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE)
    private val attrRegex = Regex("([A-Za-z0-9_:.-]+)\\s*=\\s*(?:\\\"([^\\\"]*)\\\"|'([^']*)')")

    private fun parseFallback(xml: String, feedUrl: String): Feed? {
        val firstItem = xml.indexOf("<item", ignoreCase = true).let { if (it < 0) xml.length else it }
        val head = xml.substring(0, firstItem)

        fun tagText(block: String, name: String): String? {
            val pattern = Regex("<$name\\b[^>]*>([\\s\\S]*?)</$name>", RegexOption.IGNORE_CASE)
            return pattern.find(block)?.groupValues?.getOrNull(1)?.let { cleanText(it) }
        }

        fun tagAttrs(block: String, name: String): Map<String, String> {
            val tag = Regex("<$name\\b[^>]*>", RegexOption.IGNORE_CASE).find(block)?.value ?: return emptyMap()
            val out = mutableMapOf<String, String>()
            attrRegex.findAll(tag).forEach { m ->
                val key = m.groupValues[1].lowercase(Locale.ROOT)
                val value = m.groupValues[2].ifEmpty { m.groupValues[3] }
                out[key] = unescapeXml(value).trim()
            }
            return out
        }

        val channelTitle = tagText(head, "title") ?: ""
        val channelAuthor = tagText(head, "itunes:author") ?: tagText(head, "author") ?: ""
        val channelImage = tagAttrs(head, "itunes:image")["href"]
            ?: tagText(head, "image")?.let { Regex("<url>\\s*(.*?)\\s*</url>", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1) }
        val channelDesc = tagText(head, "description")
        val channelGenre = tagAttrs(head, "itunes:category")["text"]

        val episodes = mutableListOf<Episode>()
        itemBlockRegex.findAll(xml).forEach { match ->
            val block = match.groupValues[1]
            val title = tagText(block, "title")?.takeIf { it.isNotBlank() } ?: "Episode"
            val guid = tagText(block, "guid")
            val enclosures = Regex("<enclosure\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(block)
                .map { m ->
                    val attrs = mutableMapOf<String, String>()
                    attrRegex.findAll(m.value).forEach { a ->
                        attrs[a.groupValues[1].lowercase(Locale.ROOT)] =
                            unescapeXml(a.groupValues[2].ifEmpty { a.groupValues[3] }).trim()
                    }
                    attrs
                }.toList()
            val enclosure = enclosures.firstOrNull { it["type"]?.startsWith("audio/", true) == true }?.get("url")
                ?: enclosures.firstOrNull { it["type"]?.startsWith("image/", true) != true }?.get("url")
            val mediaTag = tagAttrs(block, "media:content")
            val media = mediaTag["url"]?.takeIf { mediaTag["type"]?.startsWith("image/", true) != true }
            val audio = enclosure ?: media ?: return@forEach
            val episodeType = (tagText(block, "itunes:episodeType") ?: "").lowercase(Locale.ROOT)
            if (episodeType == "preview" || episodeType == "trailer") return@forEach
            val image = tagAttrs(block, "itunes:image")["href"]
            val transcriptRefs = mutableListOf<TranscriptRef>()
            Regex("<podcast:transcript\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(block).forEach { m ->
                val attrs = mutableMapOf<String, String>()
                attrRegex.findAll(m.value).forEach { a ->
                    attrs[a.groupValues[1].lowercase(Locale.ROOT)] =
                        unescapeXml(a.groupValues[2].ifEmpty { a.groupValues[3] })
                }
                val url = attrs["url"]
                if (!url.isNullOrBlank()) transcriptRefs.add(TranscriptRef(url, attrs["type"]?.trim()?.ifBlank { "text/vtt" } ?: "text/vtt"))
            }
            val chapters = tagAttrs(block, "podcast:chapters")["url"]
            val description = tagText(block, "description")
                ?: tagText(block, "itunes:summary")
                ?: tagText(block, "summary")
            val baseId = guid?.takeIf { it.isNotBlank() } ?: audio
            episodes.add(
                Episode(
                    id = baseId,
                    podcastTitle = channelTitle.ifBlank { "Untitled podcast" },
                    podcastArtwork = image ?: channelImage,
                    title = title,
                    description = description?.let { stripHtml(it).trim().ifBlank { null } },
                    audioUrl = audio,
                    pubDate = parseDate(tagText(block, "pubdate")),
                    durationSec = parseDuration(tagText(block, "itunes:duration") ?: tagText(block, "duration")),
                    transcripts = transcriptRefs,
                    chaptersUrl = chapters,
                )
            )
        }

        if (channelTitle.isBlank() && episodes.isEmpty()) return null

        val podcast = Podcast(
            id = feedUrl,
            title = channelTitle.ifBlank { "Untitled podcast" },
            author = channelAuthor.ifBlank { channelDesc.orEmpty().take(60) },
            artwork = channelImage,
            feedUrl = feedUrl,
            description = channelDesc?.let { stripHtml(it).trim().ifBlank { null } },
            genre = channelGenre,
        )
        return Feed(podcast, uniqueEpisodes(episodes).sortedByDescending { it.pubDate })
    }

    private fun cleanText(raw: String): String {
        var s = raw.trim()
        s = s.removePrefix("<![CDATA[")
        s = s.removeSuffix("]]>")
        s = s.replace("<![CDATA[", "").replace("]]>", "")
        return unescapeXml(s).trim()
    }

    private val entityRegex = Regex("&(amp|quot|apos|nbsp|lt|gt|rsquo|lsquo|rdquo|ldquo|hellip|mdash|ndash|copy|reg|trade|bull|middot|laquo|raquo|#x[0-9a-fA-F]+|#[0-9]+);")

    /** Single-pass decoding so "&amp;lt;" becomes "&lt;" instead of "<", and bad surrogates are safe. */
    private fun unescapeXml(raw: String): String = entityRegex.replace(raw) { m ->
        when (val entity = m.groupValues[1]) {
            "amp" -> "&"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            "lt" -> "<"
            "gt" -> ">"
            "rsquo" -> "’"
            "lsquo" -> "‘"
            "rdquo" -> "”"
            "ldquo" -> "“"
            "hellip" -> "…"
            "mdash" -> "—"
            "ndash" -> "–"
            "copy" -> "©"
            "reg" -> "®"
            "trade" -> "™"
            "bull" -> "•"
            "middot" -> "·"
            "laquo" -> "«"
            "raquo" -> "»"
            else -> {
                val hex = entity.startsWith("#x")
                val code = entity.substring(if (hex) 2 else 1).toIntOrNull(if (hex) 16 else 10)
                if (code != null && code in 1..0x10FFFF && code !in 0xD800..0xDFFF) {
                    String(Character.toChars(code))
                } else m.value
            }
        }
    }

    private fun parseInternal(xml: String, feedUrl: String): Feed? {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(StringReader(xml))

        var channelTitle = ""
        var channelAuthor = ""
        var channelImage: String? = null
        var channelDesc: String? = null
        var channelGenre: String? = null
        var channelLink: String? = null

        val episodes = mutableListOf<Episode>()

        var inItem = false
        var itemTitle = ""
        var itemDesc: String? = null
        var itemAudio: String? = null
        var itemPubDate = 0L
        var itemDuration = 0L
        var itemImage: String? = null
        var itemGuid: String? = null
        var itemFallbackAudio: String? = null
        var itemTranscripts = mutableListOf<TranscriptRef>()
        var itemChapters: String? = null
        var itemEpisodeType = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name?.lowercase(Locale.ROOT) ?: ""
                    when (name) {
                        "item" -> {
                            inItem = true
                            itemTitle = ""
                            itemDesc = null
                            itemAudio = null
                            itemPubDate = 0L
                            itemDuration = 0L
                            itemImage = null
                            itemGuid = null
                            itemFallbackAudio = null
                            itemTranscripts = mutableListOf()
                            itemChapters = null
                            itemEpisodeType = ""
                        }
                        "title" -> {
                            val t = readText(parser)
                            if (t.isNotBlank()) {
                                if (inItem && itemTitle.isBlank()) itemTitle = t
                                else if (!inItem && channelTitle.isBlank()) channelTitle = t
                            }
                        }
                        "description" -> {
                            val t = readText(parser)
                            if (inItem) {
                                if (itemDesc == null) itemDesc = t
                            } else {
                                if (channelDesc == null) channelDesc = t
                            }
                        }
                        "summary" -> {
                            val t = readText(parser)
                            if (inItem && itemDesc == null) itemDesc = t
                        }
                        "link" -> {
                            val t = readText(parser)
                            if (!inItem && t.isNotBlank() && channelLink.isNullOrBlank()) channelLink = t
                        }
                        "author", "itunes:author" -> {
                            val t = readText(parser)
                            if (!inItem && t.isNotBlank() && channelAuthor.isBlank()) channelAuthor = t
                        }
                        "pubdate" -> {
                            val t = readText(parser)
                            if (inItem) itemPubDate = parseDate(t)
                        }
                        "guid" -> {
                            val t = readText(parser)
                            if (inItem) itemGuid = t
                        }
                        "duration" -> {
                            val t = readText(parser)
                            if (inItem) itemDuration = parseDuration(t)
                        }
                        "episodetype" -> {
                            val t = readText(parser)
                            if (inItem) itemEpisodeType = t.lowercase(Locale.ROOT)
                        }
                        "enclosure" -> {
                            val url = attr(parser, "url")?.trim()
                            if (inItem && !url.isNullOrBlank()) {
                                val type = attr(parser, "type")?.lowercase(Locale.ROOT)?.trim().orEmpty()
                                if ((type.startsWith("audio/") || type.isBlank()) && itemAudio == null) itemAudio = url
                                else if (itemFallbackAudio == null && !type.startsWith("image/")) itemFallbackAudio = url
                            }
                        }
                        "content" -> {
                            val url = attr(parser, "url")?.trim()
                            val type = attr(parser, "type")?.lowercase(Locale.ROOT)?.trim().orEmpty()
                            if (inItem && !url.isNullOrBlank() && itemAudio == null &&
                                !type.startsWith("image/")) itemAudio = url
                        }
                        "image" -> {
                            val href = attr(parser, "href")?.trim()
                            if (!href.isNullOrBlank()) {
                                if (inItem) {
                                    if (itemImage == null) itemImage = href
                                } else {
                                    if (channelImage == null) channelImage = href
                                }
                            } else {
                                // <image><url>..</url></image>
                                val url = readNestedText(parser, "url")
                                if (url != null && !inItem && channelImage == null) channelImage = url
                            }
                        }
                        "chapters" -> {
                            val url = attr(parser, "url")?.trim()
                            if (inItem && !url.isNullOrBlank()) itemChapters = url
                        }
                        "transcript" -> {
                            val url = attr(parser, "url")?.trim()
                            val type = attr(parser, "type")?.trim()?.ifBlank { "text/vtt" } ?: "text/vtt"
                            if (!url.isNullOrBlank()) itemTranscripts.add(TranscriptRef(url!!, type))
                        }
                        "category" -> {
                            val text = attr(parser, "text")?.trim()
                            if (!text.isNullOrBlank() && !inItem && channelGenre == null) channelGenre = text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name?.lowercase(Locale.ROOT) == "item") {
                        inItem = false
                        val audio = itemAudio ?: itemFallbackAudio
                        val preview = itemEpisodeType == "preview" || itemEpisodeType == "trailer"
                        if (audio != null && !preview) {
                            episodes.add(
                                Episode(
                                    id = itemGuid?.takeIf { it.isNotBlank() } ?: audio,
                                    podcastTitle = channelTitle,
                                    podcastArtwork = itemImage ?: channelImage,
                                    title = itemTitle.ifBlank { "Episode" },
                                    description = itemDesc?.let { stripHtml(it).trim().ifBlank { null } },
                                    audioUrl = audio,
                                    pubDate = itemPubDate,
                                    durationSec = itemDuration,
                                    transcripts = itemTranscripts.toList(),
                                    chaptersUrl = itemChapters,
                                )
                            )
                        }
                    }
                }
            }
            event = parser.next()
        }

        if (channelTitle.isBlank() && episodes.isEmpty()) return null

        val podcast = Podcast(
            id = feedUrl,
            title = channelTitle.ifBlank { "Untitled podcast" },
            author = channelAuthor.ifBlank { channelLink ?: "" },
            artwork = channelImage,
            feedUrl = feedUrl,
            description = channelDesc?.let { stripHtml(it).trim().ifBlank { null } },
            genre = channelGenre,
        )

        return Feed(podcast, uniqueEpisodes(episodes).sortedByDescending { it.pubDate })
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        var event = parser.next()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.TEXT -> sb.append(parser.text ?: "")
                XmlPullParser.CDSECT -> sb.append(parser.text ?: "")
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> {
                    depth--
                    if (depth == 0) break
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    /** Reads <tag><url>x</url></tag> style nests and leaves the parser at its END_TAG. */
    private fun readNestedText(parser: XmlPullParser, wanted: String): String? {
        var depth = 1
        var found: String? = null
        var event = parser.next()
        if (event == XmlPullParser.END_TAG) return null // empty/self-closing tag
        while (event != XmlPullParser.END_DOCUMENT && depth > 0) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    depth++
                    if (parser.name.equals(wanted, ignoreCase = true)) {
                        found = readText(parser)
                        // readText already consumed the matching END_TAG, which this loop skips.
                        depth--
                    }
                }
                XmlPullParser.END_TAG -> depth--
            }
            event = parser.next()
        }
        return found
    }

    private fun attr(parser: XmlPullParser, local: String): String? {
        for (i in 0 until parser.attributeCount) {
            val n = parser.getAttributeName(i) ?: continue
            if (n.equals(local, ignoreCase = true) || n.endsWith(":$local", ignoreCase = true)) {
                return parser.getAttributeValue(i)?.trim()
            }
        }
        return null
    }

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm zzz",
        "yyyy-MM-dd'T'HH:mm:ssX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd HH:mm:ss",
        "yyyy-MM-dd",
    )

    fun parseDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        for (f in dateFormats) {
            try {
                return SimpleDateFormat(f, Locale.ENGLISH).parse(raw.trim())?.time ?: 0L
            } catch (_: Throwable) {
            }
        }
        return 0L
    }

    fun parseDuration(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val s = raw.trim()
        return try {
            if (s.contains(':')) {
                var total = 0.0
                s.split(':').forEach { part -> total = total * 60 + (part.toDoubleOrNull() ?: 0.0) }
                total.toLong().coerceAtLeast(0L)
            } else {
                s.toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
            }
        } catch (_: Throwable) {
            0L
        }
    }

    fun stripHtml(html: String): String {
        var s = html
        s = s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        s = s.replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
        s = s.replace(Regex("<[^>]+>"), "")
        s = unescapeXml(s)
        s = s.replace(Regex("\\n{3,}"), "\n\n")
        return s.trim()
    }
}
