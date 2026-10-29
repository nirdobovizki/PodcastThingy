package com.nbdtech.podcastthingy.data.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.OffsetDateTime
import java.time.ZoneOffset

class RssParserTest {

    private fun parse(xml: String): ParsedFeed =
        RssParser.parse(KXmlParser(), xml.byteInputStream())

    private val sampleFeed = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
          <channel>
            <title>Darknet Diaries</title>
            <link>https://darknetdiaries.com</link>
            <itunes:author>Jack Rhysider</itunes:author>
            <description><![CDATA[True stories from the <b>dark side</b> of the internet.]]></description>
            <itunes:image href="https://example.com/cover.jpg"/>
            <image><url>https://example.com/rss-image.jpg</url><title>ignored</title></image>
            <item>
              <title>141: Sakura Samurai</title>
              <guid isPermaLink="false">ep-141</guid>
              <pubDate>Wed, 22 Oct 2025 07:00:00 +0000</pubDate>
              <enclosure url="https://example.com/141.mp3" length="123" type="audio/mpeg"/>
              <itunes:duration>1:02:03</itunes:duration>
              <itunes:image href="https://example.com/141.jpg"/>
            </item>
            <item>
              <title>140: Jared</title>
              <pubDate>Wed, 8 Oct 2025 07:00:00 GMT</pubDate>
              <enclosure url="https://example.com/140.mp3" type="audio/mpeg"/>
              <itunes:duration>3600</itunes:duration>
            </item>
          </channel>
        </rss>
    """.trimIndent()

    @Test
    fun parsesChannelFields() {
        val feed = parse(sampleFeed)
        assertEquals("Darknet Diaries", feed.title)
        assertEquals("Jack Rhysider", feed.author)
        assertEquals("True stories from the <b>dark side</b> of the internet.", feed.description)
    }

    @Test
    fun prefersItunesImageOverRssImage() {
        assertEquals("https://example.com/cover.jpg", parse(sampleFeed).artworkUrl)
    }

    @Test
    fun fallsBackToRssImage() {
        val feed = parse(
            """<rss><channel><title>T</title>
               <image><url>https://example.com/rss-image.jpg</url></image>
               </channel></rss>""",
        )
        assertEquals("https://example.com/rss-image.jpg", feed.artworkUrl)
    }

    @Test
    fun parsesItems() {
        val episodes = parse(sampleFeed).episodes
        assertEquals(2, episodes.size)

        val first = episodes[0]
        assertEquals("ep-141", first.guid)
        assertEquals("141: Sakura Samurai", first.title)
        assertEquals("https://example.com/141.mp3", first.audioUrl)
        assertEquals(3723L, first.durationSeconds)
        assertEquals(
            OffsetDateTime.of(2025, 10, 22, 7, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli(),
            first.publishedAt,
        )

        assertEquals(3600L, episodes[1].durationSeconds)
    }

    @Test
    fun parsesEpisodeArtwork() {
        val episodes = parse(sampleFeed).episodes
        assertEquals("https://example.com/141.jpg", episodes[0].artworkUrl)
        assertNull(episodes[1].artworkUrl)
    }

    @Test
    fun episodeArtworkDoesNotChangeTheFeedArtwork() {
        assertEquals("https://example.com/cover.jpg", parse(sampleFeed).artworkUrl)
    }

    @Test
    fun itemWithoutGuidUsesEnclosureUrl() {
        assertEquals("https://example.com/140.mp3", parse(sampleFeed).episodes[1].guid)
    }

    @Test
    fun itemWithoutGuidOrEnclosureIsSkipped() {
        val feed = parse("<rss><channel><title>T</title><item><title>No audio</title></item></channel></rss>")
        assertEquals(0, feed.episodes.size)
    }

    @Test
    fun missingChannelFieldsAreEmpty() {
        val feed = parse("<rss><channel><title>T</title></channel></rss>")
        assertEquals("", feed.author)
        assertEquals("", feed.description)
        assertNull(feed.artworkUrl)
    }

    @Test
    fun usesItunesSummaryWhenDescriptionIsMissing() {
        val feed = parse(
            """<rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd"><channel><title>T</title>
               <itunes:summary>Summary text</itunes:summary></channel></rss>""",
        )
        assertEquals("Summary text", feed.description)
    }

    @Test
    fun ignoresNestedElementsInsideText() {
        val feed = parse("<rss><channel><title>A <i>B</i> C</title></channel></rss>")
        assertEquals("A B C", feed.title)
    }

    @Test
    fun textIsTrimmed() {
        val feed = parse("<rss><channel><title>\n   Spaced   \n</title></channel></rss>")
        assertEquals("Spaced", feed.title)
    }
}
