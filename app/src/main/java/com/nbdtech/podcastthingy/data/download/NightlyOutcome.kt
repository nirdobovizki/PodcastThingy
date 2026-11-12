package com.nbdtech.podcastthingy.data.download

/** Why last night's download needs the user's attention; shown as an error banner on the Player. */
enum class NightlyOutcome {
    /** Not run: Wi-Fi only, and not on Wi-Fi. */
    SKIPPED,

    /** Stopped: too little free space and no played episodes left to delete. */
    STOPPED,

    /** An episode failed to download, or every feed failed to update. */
    HAD_ERRORS,

    /** Stopped part way: Wi-Fi only, and Wi-Fi was lost. What's left downloads with the next run. */
    WIFI_LOST,
    ;

    companion object {
        fun beforeRun(wifiOnly: Boolean, onWifi: Boolean): NightlyOutcome? = if (wifiOnly && !onWifi) SKIPPED else null

        /** Checked while the run downloads, so it never goes on over mobile data. */
        fun duringRun(wifiOnly: Boolean, onWifi: Boolean): NightlyOutcome? = if (wifiOnly && !onWifi) WIFI_LOST else null

        /** One feed failing out of several shows on the Podcasts screen only, not as a banner. */
        fun afterRun(stoppedForStorage: Boolean, failedEpisodes: Int, feedCount: Int, failedFeeds: Int): NightlyOutcome? =
            when {
                stoppedForStorage -> STOPPED
                failedEpisodes > 0 -> HAD_ERRORS
                feedCount > 0 && failedFeeds == feedCount -> HAD_ERRORS
                else -> null
            }
    }
}

/** A played episode still on the device. */
data class PlayedEpisode(val id: Long, val playedAt: Long?)
