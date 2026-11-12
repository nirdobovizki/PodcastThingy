package com.nbdtech.podcastthingy.playback

import androidx.car.app.connection.CarConnection
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority

/** The Player's extra buttons, which Android Auto shows as custom actions. */
enum class CarAction { SKIP_BACK, SPEED, SKIP_FORWARD, NOT_INTERESTED }

object CarActions {

    /** Android Auto, on the phone; the Desktop Head Unit connects through it too. */
    const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

    private const val MILLIS_PER_SECOND = 1000L
    private const val COMPLETE = 1.0

    /**
     * The custom actions in the order the Android Auto priority setting gives them; some head units show only the
     * first 3 (spec: Player, Android Auto constraints).
     */
    fun order(priority: AndroidAutoPriority): List<CarAction> = when (priority) {
        AndroidAutoPriority.SPEED ->
            listOf(CarAction.SPEED, CarAction.SKIP_BACK, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED)
        AndroidAutoPriority.SKIP ->
            listOf(CarAction.NOT_INTERESTED, CarAction.SKIP_BACK, CarAction.SPEED, CarAction.SKIP_FORWARD)
    }

    /**
     * The Speed action's icon, which shows the current speed ("1.5x"), or null for a speed not in the list (one
     * saved before the list changed); that one gets the standard speed icon.
     */
    fun speedIcon(speed: Float): Int? = when (speed) {
        1f -> R.drawable.ic_car_speed_1x
        1.5f -> R.drawable.ic_car_speed_1_5x
        2f -> R.drawable.ic_car_speed_2x
        2.5f -> R.drawable.ic_car_speed_2_5x
        3f -> R.drawable.ic_car_speed_3x
        else -> null
    }

    /**
     * Whether the car shows [old] and [new] the same: the same episodes in the same order, each with the same title,
     * podcast and cover. Saving the playback position, every few seconds while playing and on every pause or skip,
     * changes the queue but not what the car shows of it. Sending the car the same queue again scrolls its queue
     * back to the top and redraws its playing screen.
     */
    fun sameCarQueue(old: List<QueueEpisode>, new: List<QueueEpisode>): Boolean =
        old.map(::carRow) == new.map(::carRow)

    /**
     * The podcasts in [queue] whose episodes have only the cover online, to save on the device: the car shows only
     * covers it gets as the app's own files (see [CoverUris]). A cover is saved when subscribing and with each feed
     * update, so this is one whose saving failed.
     */
    fun coversToSave(queue: List<QueueEpisode>): List<Long> = queue
        .filter { it.episode.coverPath == null && it.podcastCoverPath == null && it.podcastArtworkUrl != null }
        .map { it.episode.podcastId }
        .distinct()

    /**
     * How far an episode was played, from 0 to 1, for the progress bar on its row in the car. Null (no bar) when it
     * wasn't started, or its feed gave no duration.
     */
    fun completion(positionMs: Long, durationSeconds: Long?): Double? {
        if (durationSeconds == null || durationSeconds <= 0 || positionMs <= 0) return null
        return (positionMs.toDouble() / (durationSeconds * MILLIS_PER_SECOND)).coerceAtMost(COMPLETE)
    }

    /**
     * The part of [items] a browser asked for: page number [page], counted from 0, of [pageSize] items each. The car
     * asks for everything at once (page 0 of the largest size).
     */
    fun <T> page(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (page < 0 || pageSize <= 0) return emptyList()
        val from = page.toLong() * pageSize
        if (from >= items.size) return emptyList()
        val to = minOf(from + pageSize, items.size.toLong())
        return items.subList(from.toInt(), to.toInt())
    }

    // What a queue row in the car shows; the cover is the episode's, else the podcast's (see CoverUris).
    private data class CarRow(val episodeId: Long, val title: String, val podcastTitle: String, val covers: List<String?>)

    private fun carRow(item: QueueEpisode): CarRow = CarRow(
        item.episode.id,
        item.episode.title,
        item.podcastTitle,
        listOf(item.episode.coverPath, item.podcastCoverPath, item.podcastArtworkUrl),
    )

    /**
     * Whether the phone left the car: Android Auto's connection [type] (a [CarConnection] type) changed from
     * connected to not connected. [previousType] is null for the first one, which the service gets when it starts.
     */
    fun carLeft(previousType: Int?, type: Int): Boolean =
        previousType == CarConnection.CONNECTION_TYPE_PROJECTION && type == CarConnection.CONNECTION_TYPE_NOT_CONNECTED

    /** Whether a controller connecting to the playback service is the car. */
    fun isCar(packageName: String): Boolean = packageName == ANDROID_AUTO_PACKAGE
}
