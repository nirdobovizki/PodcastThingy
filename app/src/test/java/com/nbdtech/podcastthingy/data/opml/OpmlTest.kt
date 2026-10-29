package com.nbdtech.podcastthingy.data.opml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.kxml2.io.KXmlSerializer
import org.xmlpull.v1.XmlPullParserException
import java.io.ByteArrayOutputStream

class OpmlTest {

    private fun parse(xml: String): List<OpmlFeed> = OpmlParser.parse(KXmlParser(), xml.byteInputStream())

    @Test
    fun parsesFeedOutlines() {
        val feeds = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
               <opml version="2.0">
                 <head><title>My podcasts</title></head>
                 <body>
                   <outline type="rss" text="Darknet Diaries" title="Darknet Diaries" xmlUrl="https://feeds.example.com/darknet"/>
                   <outline type="rss" text="Risky Business" xmlUrl="https://feeds.example.com/risky"/>
                 </body>
               </opml>""",
        )
        assertEquals(
            listOf(
                OpmlFeed("https://feeds.example.com/darknet", "Darknet Diaries"),
                OpmlFeed("https://feeds.example.com/risky", "Risky Business"),
            ),
            feeds,
        )
    }

    @Test
    fun readsFeedsInsideCategoryOutlines() {
        val feeds = parse(
            """<opml version="1.0"><body>
                 <outline text="Tech">
                   <outline text="A" xmlUrl="https://a"/>
                   <outline text="Nested"><outline text="B" xmlUrl="https://b"/></outline>
                 </outline>
               </body></opml>""",
        )
        assertEquals(listOf("https://a", "https://b"), feeds.map { it.feedUrl })
    }

    @Test
    fun feedUrlAttributeNameIsCaseInsensitive() {
        val feeds = parse("""<opml><body><outline text="A" xmlURL="https://a"/></body></opml>""")
        assertEquals(listOf("https://a"), feeds.map { it.feedUrl })
    }

    @Test
    fun usesTitleWhenTextIsMissing() {
        val feeds = parse("""<opml><body><outline title="T" xmlUrl="https://a"/></body></opml>""")
        assertEquals("T", feeds[0].title)
    }

    @Test
    fun usesFeedUrlWhenThereIsNoName() {
        val feeds = parse("""<opml><body><outline xmlUrl="https://a"/></body></opml>""")
        assertEquals("https://a", feeds[0].title)
    }

    @Test
    fun trimsFeedUrls() {
        val feeds = parse("""<opml><body><outline text="A" xmlUrl="  https://a  "/></body></opml>""")
        assertEquals("https://a", feeds[0].feedUrl)
    }

    @Test
    fun emptyOpmlHasNoFeeds() {
        assertEquals(0, parse("""<opml version="2.0"><head/><body/></opml>""").size)
    }

    @Test(expected = XmlPullParserException::class)
    fun rejectsOtherXml() {
        parse("""<rss><channel><title>T</title></channel></rss>""")
    }

    @Test(expected = XmlPullParserException::class)
    fun rejectsNonXml() {
        parse("This is not an OPML file")
    }

    @Test
    fun writtenOpmlReadsBack() {
        val feeds = listOf(
            OpmlFeed("https://feeds.example.com/a?x=1&y=2", "Tom & Jerry's <Show>"),
            OpmlFeed("https://feeds.example.com/b", "B"),
        )
        val output = ByteArrayOutputStream()

        OpmlWriter.write(KXmlSerializer(), output, feeds)

        assertEquals(feeds, OpmlParser.parse(KXmlParser(), output.toByteArray().inputStream()))
    }

    @Test
    fun writtenOpmlIsOpml2WithRssOutlines() {
        val output = ByteArrayOutputStream()

        OpmlWriter.write(KXmlSerializer(), output, listOf(OpmlFeed("https://a", "A")))

        val xml = output.toString(Charsets.UTF_8.name())
        assertTrue(xml, xml.contains("<opml version=\"2.0\">"))
        assertTrue(xml, xml.contains("type=\"rss\""))
        assertTrue(xml, xml.contains("xmlUrl=\"https://a\""))
    }

    @Test
    fun importPlanSkipsSubscribedAndDuplicateFeeds() {
        val fileFeeds = listOf(
            OpmlFeed("https://a", "A"),
            OpmlFeed("https://b", "B"),
            OpmlFeed("https://a", "A again"),
            OpmlFeed("https://c", "C"),
        )

        val plan = OpmlImportPlan.create(fileFeeds, subscribedFeedUrls = setOf("https://b"))

        assertEquals(listOf("https://a", "https://c"), plan.newFeeds.map { it.feedUrl })
        assertEquals(1, plan.alreadySubscribed)
        assertEquals(3, plan.totalInFile)
    }

    @Test
    fun importPlanForEmptyFile() {
        val plan = OpmlImportPlan.create(emptyList(), subscribedFeedUrls = setOf("https://b"))
        assertEquals(0, plan.newFeeds.size)
        assertEquals(0, plan.alreadySubscribed)
        assertEquals(0, plan.totalInFile)
    }
}
