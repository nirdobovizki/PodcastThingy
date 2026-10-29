package com.nbdtech.podcastthingy.data.opml

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlSerializer
import java.io.InputStream
import java.io.OutputStream

data class OpmlFeed(val feedUrl: String, val title: String)

// Reads the feeds of an OPML subscription list, including feeds nested inside category outlines.
object OpmlParser {

    fun parse(parser: XmlPullParser, input: InputStream): List<OpmlFeed> {
        parser.setInput(input, null)
        if (parser.nextTag() != XmlPullParser.START_TAG || parser.name != "opml") {
            throw XmlPullParserException("Not an OPML file")
        }
        val feeds = mutableListOf<OpmlFeed>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG || parser.name != "outline") continue
            val feedUrl = attribute(parser, "xmlUrl")?.trim()?.ifEmpty { null } ?: continue
            val title = attribute(parser, "text")?.ifEmpty { null } ?: attribute(parser, "title")?.ifEmpty { null } ?: feedUrl
            feeds.add(OpmlFeed(feedUrl, title))
        }
        return feeds
    }

    private fun attribute(parser: XmlPullParser, name: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i).equals(name, ignoreCase = true)) return parser.getAttributeValue(i)
        }
        return null
    }
}

object OpmlWriter {

    private const val ENCODING = "UTF-8"
    private const val TITLE = "Podcast Thingy subscriptions"

    fun write(serializer: XmlSerializer, output: OutputStream, feeds: List<OpmlFeed>) {
        serializer.setOutput(output, ENCODING)
        serializer.startDocument(ENCODING, null)
        serializer.startTag(null, "opml").attribute(null, "version", "2.0")
        serializer.startTag(null, "head")
        serializer.startTag(null, "title").text(TITLE).endTag(null, "title")
        serializer.endTag(null, "head")
        serializer.startTag(null, "body")
        for (feed in feeds) {
            serializer.startTag(null, "outline")
                .attribute(null, "type", "rss")
                .attribute(null, "text", feed.title)
                .attribute(null, "title", feed.title)
                .attribute(null, "xmlUrl", feed.feedUrl)
                .endTag(null, "outline")
        }
        serializer.endTag(null, "body")
        serializer.endTag(null, "opml")
        serializer.endDocument()
        serializer.flush()
    }
}

/** What importing an OPML file will do: the feeds to subscribe to, and how many are already subscribed. */
data class OpmlImportPlan(val newFeeds: List<OpmlFeed>, val alreadySubscribed: Int) {

    /** Distinct feeds in the file. */
    val totalInFile: Int
        get() = newFeeds.size + alreadySubscribed

    companion object {
        fun create(fileFeeds: List<OpmlFeed>, subscribedFeedUrls: Set<String>): OpmlImportPlan {
            val uniqueFeeds = fileFeeds.distinctBy { it.feedUrl }
            val (subscribed, new) = uniqueFeeds.partition { it.feedUrl in subscribedFeedUrls }
            return OpmlImportPlan(new, subscribed.size)
        }
    }
}
