package com.nbdtech.podcastthingy.data.download

// Debug menu only: pretends conditions that are hard to reach by hand. Removed after step 15.
object DebugOverrides {
    @Volatile var noWifi = false
    @Volatile var lowSpace = false

    /** The next feed update fails, then this turns itself off. */
    @Volatile var failNextFeed = false

    /** The next episode download fails, then this turns itself off. */
    @Volatile var failNextEpisode = false
}
