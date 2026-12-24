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
        return try {
            parseInternal(xml, feedUrl)
        } catch (_: Throwable) {
            null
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
        var itemTranscripts = mutableListOf<TranscriptRef>()
        var itemChapters: String? = null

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
                            itemTranscripts = mutableListOf()
                            itemChapters = null
                        }
                        "title" -> {
                            val t = readText(parser)
                            if (inItem) itemTitle = t else channelTitle = t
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
                            if (!inItem) channelLink = t
                        }
                        "author", "itunes:author" -> {
                            val t = readText(parser)
                            if (!inItem) channelAuthor = t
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
                        "enclosure" -> {
                            val url = attr(parser, "url")
                            if (inItem && url != null && itemAudio == null) itemAudio = url
                        }
                        "content" -> {
                            val url = attr(parser, "url")
                            if (inItem && url != null && itemAudio == null) itemAudio = url
                        }
                        "image" -> {
                            val href = attr(parser, "href")
                            if (href != null) {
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
                            val url = attr(parser, "url")
                            if (inItem && url != null) itemChapters = url
                        }
                        "transcript" -> {
                            val url = attr(parser, "url")
                            val type = attr(parser, "type") ?: "text/vtt"
                            if (url != null) itemTranscripts.add(TranscriptRef(url, type))
                        }
                        "category" -> {
                            val text = attr(parser, "text")
                            if (text != null && !inItem && channelGenre == null) channelGenre = text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name?.lowercase(Locale.ROOT) == "item") {
                        inItem = false
                        val audio = itemAudio
                        if (audio != null) {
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

        return Feed(podcast, episodes.sortedByDescending { it.pubDate })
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
        while (event != XmlPullParser.END_DOCUMENT && depth > 0) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    depth++
                    if (parser.name.equals(wanted, ignoreCase = true)) found = readText(parser)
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
                return parser.getAttributeValue(i)
            }
        }
        return null
    }

    private val dateFormats = listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm zzz",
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
                var total = 0L
                s.split(':').forEach { part -> total = total * 60 + (part.toLongOrNull() ?: 0L) }
                total
            } else {
                s.toDoubleOrNull()?.toLong() ?: 0L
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
        s = s.replace("&nbsp;", " ")
        s = s.replace("&amp;", "&")
        s = s.replace("&quot;", "\"")
        s = s.replace("&#39;", "'")
        s = s.replace("&apos;", "'")
        s = s.replace("&lt;", "<")
        s = s.replace("&gt;", ">")
        s = s.replace(Regex("\\n{3,}"), "\n\n")
        return s.trim()
    }
}
