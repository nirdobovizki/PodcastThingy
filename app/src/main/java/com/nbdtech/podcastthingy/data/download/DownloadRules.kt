package com.nbdtech.podcastthingy.data.download

import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

object DownloadRules {

    private const val DEFAULT_EXTENSION = ".mp3"
    private const val MAX_EXTENSION_LENGTH = 4
    private const val FULL_PERCENT = 100

    /**
     * The newest [count] episodes (episodes without a date count as oldest), minus those already on the device and
     * those published before [publishedAfter]: what to download when subscribing. An episode without a date may be
     * new, so the cutoff doesn't leave it out.
     */
    fun newestEpisodeIds(episodes: List<EpisodeEntity>, count: Int, publishedAfter: Long?): List<Long> =
        episodes
            .filter { publishedAfter == null || it.publishedAt == null || it.publishedAt >= publishedAfter }
            .sortedWith(compareBy<EpisodeEntity> { it.publishedAt == null }.thenByDescending { it.publishedAt })
            .take(count)
            .filter { it.filePath == null }
            .map { it.id }

    /** When subscribing, episodes published before this are too old to download: [months] before [now]. */
    fun subscribeCutoff(now: ZonedDateTime, months: Int): Long =
        now.minusMonths(months.toLong()).toInstant().toEpochMilli()

    /** The audio file's extension, including the dot, taken from the URL's file name; ".mp3" when there is none. */
    fun fileExtension(audioUrl: String): String {
        val fileName = audioUrl.toHttpUrlOrNull()?.pathSegments?.lastOrNull() ?: return DEFAULT_EXTENSION
        val dot = fileName.lastIndexOf('.')
        if (dot < 0) return DEFAULT_EXTENSION
        val extension = fileName.substring(dot + 1)
        if (extension.isEmpty() || extension.length > MAX_EXTENSION_LENGTH || !extension.all { it.isLetterOrDigit() }) {
            return DEFAULT_EXTENSION
        }
        return "." + extension.lowercase(Locale.ROOT)
    }

    /** Null when the total size isn't known. */
    fun percent(downloadedBytes: Long, totalBytes: Long): Int? =
        if (totalBytes <= 0) null else (downloadedBytes * FULL_PERCENT / totalBytes).toInt()

    /**
     * The played episodes to delete from the device: all but the [keep] played most recently, by when they were
     * played (not when they were published). Episodes without a play time count as played first.
     */
    fun playedToDelete(played: List<PlayedEpisode>, keep: Int): List<Long> =
        played
            .sortedWith(compareBy<PlayedEpisode> { it.playedAt != null }.thenBy { it.playedAt })
            .dropLast(keep)
            .map { it.id }

    /** How long from [now] until the next [time] of day; a full day when it's exactly that time. */
    fun delayUntil(time: LocalTime, now: ZonedDateTime): Duration {
        var next = now.with(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return Duration.between(now, next)
    }

    /**
     * A request while a run is going is appended, so it runs right after and picks up anything the current run
     * missed. Otherwise it replaces any run still waiting: a run killed with the app waits to retry, longer after each
     * kill, and a request appended behind it would wait too. A waiting full download stays a full download.
     */
    fun queueRequest(queued: List<QueuedRun>, refreshFeeds: Boolean): QueueRequest {
        if (queued.any { it.status == QueuedRun.Status.RUNNING }) return QueueRequest(append = true, refreshFeeds)
        val waitingFullDownload = queued.any { it.status == QueuedRun.Status.WAITING && it.refreshFeeds }
        return QueueRequest(append = false, refreshFeeds = refreshFeeds || waitingFullDownload)
    }

    /**
     * Whether a request to measure loudness replaces the queued measuring run. One going is kept: it picks up newly
     * downloaded episodes itself. One waiting is replaced, for the same reason as a waiting download run.
     */
    fun replaceMeasuring(queued: List<QueuedRun.Status>): Boolean = QueuedRun.Status.RUNNING !in queued
}

/** A download run already in the queue. */
data class QueuedRun(val status: Status, val refreshFeeds: Boolean) {
    enum class Status { RUNNING, WAITING, FINISHED }
}

/** How to queue a new download run: [append] it after the queued ones, or replace them. */
data class QueueRequest(val append: Boolean, val refreshFeeds: Boolean)
