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
    private const val WEAK_ETAG_PREFIX = "W/"
    private const val HTTP_PARTIAL_CONTENT = 206

    /** A partly downloaded episode file, named after the episode's id. */
    const val PARTIAL_FILE_EXTENSION = ".part"

    /** Kept with a partly downloaded file: what tells whether the server's file is still the same one. */
    const val RESUME_FILE_EXTENSION = ".resume"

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

    /**
     * The episodes a feed refresh [added] that download: the ones published after [newestStoredAt], the newest
     * episode the podcast had before, and the ones without a date. A feed that moved to another host can list all its
     * old episodes as new ones; those stay not downloaded. All of them download when no stored episode has a date.
     */
    fun refreshedToDownload(added: List<AddedEpisode>, newestStoredAt: Long?): List<Long> =
        added
            .filter { newestStoredAt == null || it.publishedAt == null || it.publishedAt > newestStoredAt }
            .map { it.id }

    /**
     * How to go on with a partly downloaded file of [partialBytes], or null to download from the start: when there's
     * no part, or no [validator] to tell whether the server's file is still the one the part came from.
     */
    fun resume(partialBytes: Long, validator: String?): Resume? =
        if (partialBytes > 0 && !validator.isNullOrEmpty()) Resume(partialBytes, validator) else null

    /**
     * What tells a later download whether the server's file is still the same: its ETag, unless it's a weak one
     * (which can't be used to go on with a part), else when it last changed. Null when the server gave neither.
     */
    fun validator(etag: String?, lastModified: String?): String? =
        etag?.takeUnless { it.startsWith(WEAK_ETAG_PREFIX) } ?: lastModified

    /**
     * Where the server's answer starts in the file: after the part already downloaded when it sent only the rest,
     * else at the beginning (it sent the whole file: it can't send parts, or the file changed).
     */
    fun startByte(resume: Resume?, responseCode: Int): Long =
        if (resume != null && responseCode == HTTP_PARTIAL_CONTENT) resume.fromByte else 0L

    /**
     * The files among [fileNames] left from downloads that no longer wait ([pendingIds] are the episodes that do):
     * their download was cancelled, or their podcast was removed.
     */
    fun stalePartialFiles(fileNames: List<String>, pendingIds: Set<Long>): List<String> =
        fileNames
            .filter { it.endsWith(PARTIAL_FILE_EXTENSION) || it.endsWith(RESUME_FILE_EXTENSION) }
            .filter { name -> name.substringBefore('.').toLongOrNull().let { it == null || it !in pendingIds } }

    /**
     * Whether a download run updates the feeds: when [requested], except a run tried again (the system stopped it)
     * that already updated them ([refreshedByThisRun]); it goes straight on with the downloads.
     */
    fun refreshesFeeds(requested: Boolean, runAttemptCount: Int, refreshedByThisRun: Boolean): Boolean =
        requested && !(runAttemptCount > 0 && refreshedByThisRun)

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

/** An episode a feed refresh found and stored. */
data class AddedEpisode(val id: Long, val publishedAt: Long?)

/** Going on with a partly downloaded file from [fromByte], if the server's file still matches [validator]. */
data class Resume(val fromByte: Long, val validator: String)

/**
 * Thrown from a download's progress callback to stop the download there. What's downloaded so far is kept, and the
 * episode keeps waiting: the next run goes on from there.
 */
class StopDownload : Exception()

/** A download run already in the queue. */
data class QueuedRun(val status: Status, val refreshFeeds: Boolean) {
    enum class Status { RUNNING, WAITING, FINISHED }
}

/** How to queue a new download run: [append] it after the queued ones, or replace them. */
data class QueueRequest(val append: Boolean, val refreshFeeds: Boolean)
