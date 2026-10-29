package com.nbdtech.podcastthingy.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// A subscribed podcast.
@Entity(tableName = "podcasts", indices = [Index(value = ["feedUrl"], unique = true)])
data class PodcastEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedUrl: String,
    val title: String,
    val author: String,
    val description: String,
    val artworkUrl: String?,
    /** The cover saved on the device, or null when it isn't saved (yet). */
    val coverPath: String? = null,
    /**
     * False for a podcast kept only because episodes were downloaded from Search without subscribing. Such podcasts
     * aren't listed, refreshed or exported.
     */
    @ColumnInfo(defaultValue = "1") val subscribed: Boolean = true,
    /** The last feed update failed. */
    @ColumnInfo(defaultValue = "0") val feedUpdateFailed: Boolean = false,
    /** The last episode download failed. */
    @ColumnInfo(defaultValue = "0") val downloadFailed: Boolean = false,
)

/** A queued episode with what the Queue screen shows of its podcast. */
data class QueueEpisode(
    @Embedded val episode: EpisodeEntity,
    val podcastTitle: String,
    val podcastArtworkUrl: String?,
    val podcastCoverPath: String?,
)

/** A podcast with the publish date of its newest episode, or null when it has none. */
data class PodcastListItem(
    @Embedded val podcast: PodcastEntity,
    val latestEpisodeAt: Long?,
)

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["podcastId", "guid"], unique = true)],
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val podcastId: Long,
    val guid: String,
    val title: String,
    val publishedAt: Long?,
    val durationSeconds: Long?,
    val audioUrl: String,
    val played: Boolean = false,
    /** The downloaded audio file, or null when the episode isn't on the device. */
    val filePath: String? = null,
    /** The episode's own cover, or null when it uses the podcast's. */
    val artworkUrl: String? = null,
    /** The episode's own cover saved on the device; saved when the episode downloads. */
    val coverPath: String? = null,
    /** Where playback stopped, so the episode resumes there. */
    @ColumnInfo(defaultValue = "0") val positionMs: Long = 0,
    /** Waiting to be downloaded (or downloading now). Cleared once the file is on the device. */
    @ColumnInfo(defaultValue = "0") val downloadRequested: Boolean = false,
    /** The last download attempt failed; it's retried by the next full download run, not immediately. */
    @ColumnInfo(defaultValue = "0") val downloadFailed: Boolean = false,
    /** When it was marked as played, or null when not played; played episodes kept on the device go by this. */
    val playedAt: Long? = null,
    /** The downloaded file's loudness in LUFS, for Normalize volume; null until it's measured. */
    val loudnessLufs: Double? = null,
    /** Measuring the downloaded file failed (it can't be decoded, or it's silent); it isn't tried again. */
    @ColumnInfo(defaultValue = "0") val loudnessFailed: Boolean = false,
)
