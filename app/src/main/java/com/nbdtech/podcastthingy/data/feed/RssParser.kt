package com.nbdtech.podcastthingy.data.feed

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.InputStream

data class ParsedFeed(
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    val episodes: List<ParsedEpisode>,
)

data class ParsedEpisode(
    val guid: String,
    val title: String,
    val publishedAt: Long?,
    val durationSeconds: Long?,
    val audioUrl: String,
    /** The episode's own cover, or null when it uses the podcast's. */
    val artworkUrl: String?,
)

// Reads an RSS podcast feed. Items without an audio enclosure are skipped.
object RssParser {

    private const val NO_NAMESPACE = ""
    private const val ITUNES_NAMESPACE = "http://www.itunes.com/dtds/podcast-1.0.dtd"

    fun parse(parser: XmlPullParser, input: InputStream): ParsedFeed {
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(input, null)
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == XmlPullParser.START_TAG && parser.isElement(NO_NAMESPACE, "channel")) {
                return readChannel(parser)
            }
        }
        throw XmlPullParserException("The feed has no RSS channel")
    }

    private fun readChannel(parser: XmlPullParser): ParsedFeed {
        var title = ""
        var author = ""
        var description = ""
        var summary = ""
        var itunesImage: String? = null
        var rssImage: String? = null
        val episodes = mutableListOf<ParsedEpisode>()
        forEachChild(parser) {
            when {
                parser.isElement(NO_NAMESPACE, "title") -> title = readText(parser)
                parser.isElement(NO_NAMESPACE, "description") -> description = readText(parser)
                parser.isElement(NO_NAMESPACE, "image") -> rssImage = readRssImage(parser)
                parser.isElement(NO_NAMESPACE, "item") -> readItem(parser)?.let { episodes.add(it) }
                parser.isElement(ITUNES_NAMESPACE, "author") -> author = readText(parser)
                parser.isElement(ITUNES_NAMESPACE, "summary") -> summary = readText(parser)
                parser.isElement(ITUNES_NAMESPACE, "image") -> {
                    itunesImage = parser.getAttributeValue(null, "href")
                    readText(parser)
                }
                else -> readText(parser)
            }
        }
        return ParsedFeed(
            title = title,
            author = author,
            description = description.ifEmpty { summary },
            artworkUrl = itunesImage ?: rssImage,
            episodes = episodes,
        )
    }

    private fun readRssImage(parser: XmlPullParser): String? {
        var url: String? = null
        forEachChild(parser) {
            if (parser.isElement(NO_NAMESPACE, "url")) url = readText(parser) else readText(parser)
        }
        return url
    }

    private fun readItem(parser: XmlPullParser): ParsedEpisode? {
        var title = ""
        var guid: String? = null
        var publishedAt: Long? = null
        var durationSeconds: Long? = null
        var audioUrl: String? = null
        var artworkUrl: String? = null
        forEachChild(parser) {
            when {
                parser.isElement(NO_NAMESPACE, "title") -> title = readText(parser)
                parser.isElement(NO_NAMESPACE, "guid") -> guid = readText(parser)
                parser.isElement(NO_NAMESPACE, "pubDate") -> publishedAt = FeedValues.parseDate(readText(parser))
                parser.isElement(NO_NAMESPACE, "enclosure") -> {
                    audioUrl = parser.getAttributeValue(null, "url")
                    readText(parser)
                }
                parser.isElement(ITUNES_NAMESPACE, "duration") -> durationSeconds = FeedValues.parseDuration(readText(parser))
                parser.isElement(ITUNES_NAMESPACE, "image") -> {
                    artworkUrl = parser.getAttributeValue(null, "href")
                    readText(parser)
                }
                else -> readText(parser)
            }
        }
        val url = audioUrl ?: return null
        return ParsedEpisode(
            guid = guid?.ifEmpty { null } ?: url,
            title = title,
            publishedAt = publishedAt,
            durationSeconds = durationSeconds,
            audioUrl = url,
            artworkUrl = artworkUrl?.ifEmpty { null },
        )
    }

    private fun XmlPullParser.isElement(namespaceUri: String, elementName: String) =
        namespace == namespaceUri && name == elementName

    // Calls onChild with the parser on each direct child's start tag; onChild must consume the child.
    private fun forEachChild(parser: XmlPullParser, onChild: () -> Unit) {
        val depth = parser.depth
        while (true) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> onChild()
                XmlPullParser.END_TAG -> if (parser.depth == depth) return
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("Unexpected end of feed")
            }
        }
    }

    // Returns all the text inside the current element, including text of nested elements, and moves past its end tag.
    private fun readText(parser: XmlPullParser): String {
        val depth = parser.depth
        val text = StringBuilder()
        while (true) {
            when (parser.next()) {
                XmlPullParser.TEXT -> text.append(parser.text)
                XmlPullParser.END_TAG -> if (parser.depth == depth) return text.toString().trim()
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("Unexpected end of feed")
            }
        }
    }
}
