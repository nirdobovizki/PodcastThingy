package com.nbdtech.podcastthingy.data.search

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

data class SearchResult(
    val collectionId: Long,
    val name: String,
    val publisher: String,
    val genre: String,
    val artworkUrl: String?,
    val feedUrl: String,
)

// Builds requests for and reads responses from the iTunes Search API.
object ItunesSearchParser {

    private const val SEARCH_ENDPOINT = "https://itunes.apple.com/search"
    private const val RESULT_LIMIT = "50"

    fun searchUrl(term: String): String = SEARCH_ENDPOINT.toHttpUrl().newBuilder()
        .addQueryParameter("media", "podcast")
        .addQueryParameter("entity", "podcast")
        .addQueryParameter("limit", RESULT_LIMIT)
        .addQueryParameter("term", term)
        .build()
        .toString()

    /** Results without a feed URL can't be subscribed to, so they are left out. */
    fun parse(json: String): List<SearchResult> {
        val items = JSONObject(json).getJSONArray("results")
        val results = mutableListOf<SearchResult>()
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val feedUrl = item.stringOrNull("feedUrl") ?: continue
            results.add(
                SearchResult(
                    collectionId = item.optLong("collectionId"),
                    name = item.stringOrNull("collectionName") ?: "",
                    publisher = item.stringOrNull("artistName") ?: "",
                    genre = item.stringOrNull("primaryGenreName") ?: "",
                    artworkUrl = item.stringOrNull("artworkUrl600") ?: item.stringOrNull("artworkUrl100"),
                    feedUrl = feedUrl,
                ),
            )
        }
        return results
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (isNull(key)) null else getString(key).ifEmpty { null }
}
