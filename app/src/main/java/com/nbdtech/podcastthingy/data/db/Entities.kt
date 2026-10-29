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
    /** The last feed update failed. */
    @ColumnInfo(defaultValue = "0") val feedUpdateFailed: Boolean = false,
    /** The last episode download failed. */
    @ColumnInfo(defaultValue = "0") val downloadFailed: Boolean = false,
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
)
