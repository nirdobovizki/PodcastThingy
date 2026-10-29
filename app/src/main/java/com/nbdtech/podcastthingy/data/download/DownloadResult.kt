package com.nbdtech.podcastthingy.data.download

import androidx.work.Data
import androidx.work.workDataOf

/**
 * How a full download (Download now) ended when it found nothing to download: no new episodes, or no feed could be
 * updated ([feedsFailed]). [finishedAt] tells results apart and lets the banner close itself after a few seconds.
 */
data class DownloadResult(val feedsFailed: Boolean, val finishedAt: Long) {

    fun toData(): Data = workDataOf(KEY_FEEDS_FAILED to feedsFailed, KEY_FINISHED_AT to finishedAt)

    companion object {
        private const val KEY_FEEDS_FAILED = "feedsFailed"
        private const val KEY_FINISHED_AT = "finishedAt"

        /**
         * The result once a full download has updated the feeds: null when there are episodes to download (the run
         * goes on to download them), else no new episodes, or a download error when every feed failed.
         */
        fun afterFeedUpdate(feedCount: Int, failedFeeds: Int, pendingDownloads: Int, now: Long): DownloadResult? {
            if (pendingDownloads > 0) return null
            return DownloadResult(feedsFailed = feedCount > 0 && failedFeeds == feedCount, finishedAt = now)
        }

        /** Null for runs that downloaded something, or weren't a full download. */
        fun fromData(data: Data): DownloadResult? {
            if (!data.keyValueMap.containsKey(KEY_FINISHED_AT)) return null
            return DownloadResult(data.getBoolean(KEY_FEEDS_FAILED, false), data.getLong(KEY_FINISHED_AT, 0))
        }
    }
}
