package com.nbdtech.podcastthingy.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ItunesSearchParserTest {

    @Test
    fun parsesResults() {
        val json = """
            {"resultCount":1,"results":[{
              "collectionId":1296350485,
              "collectionName":"Darknet Diaries",
              "artistName":"Jack Rhysider",
              "primaryGenreName":"Technology",
              "artworkUrl100":"https://example.com/100.jpg",
              "artworkUrl600":"https://example.com/600.jpg",
              "feedUrl":"https://feeds.example.com/darknet"
            }]}
        """.trimIndent()

        val results = ItunesSearchParser.parse(json)

        assertEquals(1, results.size)
        val result = results[0]
        assertEquals(1296350485L, result.collectionId)
        assertEquals("Darknet Diaries", result.name)
        assertEquals("Jack Rhysider", result.publisher)
        assertEquals("Technology", result.genre)
        assertEquals("https://example.com/600.jpg", result.artworkUrl)
        assertEquals("https://feeds.example.com/darknet", result.feedUrl)
    }

    @Test
    fun resultsWithoutFeedUrlAreSkipped() {
        val json = """{"results":[
            {"collectionId":1,"collectionName":"No feed","artistName":"A"},
            {"collectionId":2,"collectionName":"Null feed","artistName":"A","feedUrl":null},
            {"collectionId":3,"collectionName":"Has feed","artistName":"A","feedUrl":"https://f"}
        ]}"""

        val results = ItunesSearchParser.parse(json)

        assertEquals(listOf("Has feed"), results.map { it.name })
    }

    @Test
    fun fallsBackToSmallerArtwork() {
        val json = """{"results":[{"collectionId":1,"collectionName":"N","artworkUrl100":"https://a/100.jpg","feedUrl":"https://f"}]}"""
        assertEquals("https://a/100.jpg", ItunesSearchParser.parse(json)[0].artworkUrl)
    }

    @Test
    fun missingOptionalFields() {
        val json = """{"results":[{"collectionId":1,"collectionName":"N","feedUrl":"https://f"}]}"""
        val result = ItunesSearchParser.parse(json)[0]
        assertEquals("", result.publisher)
        assertEquals("", result.genre)
        assertNull(result.artworkUrl)
    }

    @Test
    fun noResults() {
        assertEquals(0, ItunesSearchParser.parse("""{"resultCount":0,"results":[]}""").size)
    }

    @Test
    fun searchUrlEncodesTerm() {
        assertEquals(
            "https://itunes.apple.com/search?media=podcast&entity=podcast&limit=50&term=darknet%20diaries%20%26%20more",
            ItunesSearchParser.searchUrl("darknet diaries & more"),
        )
    }
}
