package com.nbdtech.podcastthingy.data.feed

// A podcast can be reachable under more than one feed URL (an old http address, a feed that moved hosts). A feed is
// the same podcast as a stored one when both have the same title and at least one episode in common.
object SamePodcast {

    fun matches(feed: ParsedFeed, storedTitle: String, storedGuids: Collection<String>): Boolean =
        sameTitle(feed.title, storedTitle) && sharesEpisode(feed, storedGuids)

    fun sameTitle(title: String, storedTitle: String): Boolean = title.trim().equals(storedTitle.trim(), ignoreCase = true)

    private fun sharesEpisode(feed: ParsedFeed, storedGuids: Collection<String>): Boolean {
        val guids = storedGuids.toSet()
        return feed.episodes.any { it.guid in guids }
    }
}
