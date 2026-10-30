package com.nbdtech.podcastthingy.data.backup

/** An episode of a restored podcast as stored after loading its feed. */
data class StoredEpisode(val id: Long, val guid: String, val publishedAt: Long?)

/** The played state and position an episode had on the old device. */
data class EpisodeState(val id: Long, val played: Boolean, val positionMs: Long)

/** What restoring one podcast does: the episodes to [download], and the [states] to give them. */
data class RestorePlan(val download: List<Long>, val states: List<EpisodeState>) {

    companion object {
        /**
         * The episodes that were on the old device download again, with their played state and position. Episodes
         * newer than the last one downloaded there also download, as the old device would have downloaded them
         * next. Episodes no longer in the feed are skipped.
         */
        fun create(stored: List<StoredEpisode>, lastDownloadedGuid: String?, onDevice: List<BackupEpisode>): RestorePlan {
            val byGuid = stored.associateBy { it.guid }
            val states = onDevice.mapNotNull { episode ->
                byGuid[episode.guid]?.let { EpisodeState(it.id, episode.played, episode.positionMs) }
            }
            val lastPublishedAt = lastDownloadedGuid?.let { byGuid[it] }?.publishedAt
            val newer = if (lastPublishedAt == null) {
                emptyList()
            } else {
                stored.filter { it.publishedAt != null && it.publishedAt > lastPublishedAt }.map { it.id }
            }
            return RestorePlan(download = (states.map { it.id } + newer).distinct(), states = states)
        }
    }
}
