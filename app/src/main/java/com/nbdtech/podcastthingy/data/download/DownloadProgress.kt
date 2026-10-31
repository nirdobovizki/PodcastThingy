package com.nbdtech.podcastthingy.data.download

import androidx.work.Data
import androidx.work.workDataOf

/**
 * What a download run is doing now, for the progress banner: updating feed [current] of [total], or downloading
 * episode [current] of [total]. [episodeTitle] is empty while updating feeds. [percent] is the current episode's
 * progress, null while updating feeds or when the file size isn't known. [measuring] is while the episode just
 * downloaded gets its volume measured.
 */
data class DownloadProgress(
    val checkingFeeds: Boolean,
    val current: Int,
    val total: Int,
    val podcastTitle: String,
    val episodeTitle: String,
    val percent: Int?,
    val measuring: Boolean = false,
) {
    /**
     * The percent the banner's bar shows: feeds done so far while updating feeds, the episode's progress while
     * downloading. Null shows a moving bar: the file size isn't known, or the volume is being measured.
     */
    val shownPercent: Int?
        get() = when {
            checkingFeeds -> (current - 1) * FULL_PERCENT / total
            measuring -> null
            else -> percent
        }

    fun toData(): Data = workDataOf(
        KEY_CHECKING_FEEDS to checkingFeeds,
        KEY_CURRENT to current,
        KEY_TOTAL to total,
        KEY_PODCAST_TITLE to podcastTitle,
        KEY_EPISODE_TITLE to episodeTitle,
        KEY_PERCENT to (percent ?: NO_PERCENT),
        KEY_MEASURING to measuring,
    )

    companion object {
        private const val KEY_CHECKING_FEEDS = "checkingFeeds"
        private const val KEY_CURRENT = "current"
        private const val KEY_TOTAL = "total"
        private const val KEY_PODCAST_TITLE = "podcastTitle"
        private const val KEY_EPISODE_TITLE = "episodeTitle"
        private const val KEY_PERCENT = "percent"
        private const val KEY_MEASURING = "measuring"
        private const val NO_PERCENT = -1
        private const val FULL_PERCENT = 100

        /** Null for data a worker hasn't filled in yet. */
        fun fromData(data: Data): DownloadProgress? {
            if (!data.keyValueMap.containsKey(KEY_TOTAL)) return null
            val percent = data.getInt(KEY_PERCENT, NO_PERCENT)
            return DownloadProgress(
                checkingFeeds = data.getBoolean(KEY_CHECKING_FEEDS, false),
                current = data.getInt(KEY_CURRENT, 0),
                total = data.getInt(KEY_TOTAL, 0),
                podcastTitle = data.getString(KEY_PODCAST_TITLE) ?: "",
                episodeTitle = data.getString(KEY_EPISODE_TITLE) ?: "",
                percent = if (percent == NO_PERCENT) null else percent,
                measuring = data.getBoolean(KEY_MEASURING, false),
            )
        }
    }
}
