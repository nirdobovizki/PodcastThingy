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

    /** How long after the car connects a play request from it counts as the car resuming on its own. */
    private const val CONNECT_PLAY_WINDOW_MILLIS = 5_000L

    /** How soon after the car's last connection ended a new one counts as the car reconnecting, not connecting. */
    private const val RECONNECT_WINDOW_MILLIS = 30_000L

    /**
     * The custom actions in the order the Android Auto priority setting gives them; some head units show only the
     * first 3 (spec: Player, Android Auto constraints).
     */
    fun order(priority: AndroidAutoPriority): List<CarAction> = when (priority) {
        AndroidAutoPriority.SPEED ->
            listOf(CarAction.SKIP_BACK, CarAction.SPEED, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED)
        AndroidAutoPriority.SKIP ->
            listOf(CarAction.SKIP_BACK, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED, CarAction.SPEED)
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

    // What a queue row in the car shows; the cover is the episode's, else the podcast's (see CoverUris).
    private data class CarRow(val episodeId: Long, val title: String, val podcastTitle: String, val covers: List<String?>)

    private fun carRow(item: QueueEpisode): CarRow = CarRow(
        item.episode.id,
        item.episode.title,
        item.podcastTitle,
        listOf(item.episode.coverPath, item.podcastCoverPath, item.podcastArtworkUrl),
    )

    /**
     * Whether a controller from the car connecting is the car connecting (spec: Android Auto: Auto-play on Android
     * Auto applies then). Android Auto browses and controls through separate connections, and one that was idle for a
     * while reconnects on its next command, so it isn't while [otherCarControllers] from the car are connected, or
     * when the last one left [millisSinceCarLeft] ago, within a moment (null when none has left yet).
     */
    fun carConnecting(otherCarControllers: Int, millisSinceCarLeft: Long?): Boolean =
        otherCarControllers == 0 && (millisSinceCarLeft == null || millisSinceCarLeft >= RECONNECT_WINDOW_MILLIS)

    /**
     * Whether the phone left the car: Android Auto's connection [type] (a [CarConnection] type) changed from
     * connected to not connected. [previousType] is null for the first one, which the service gets when it starts.
     */
    fun carLeft(previousType: Int?, type: Int): Boolean =
        previousType == CarConnection.CONNECTION_TYPE_PROJECTION && type == CarConnection.CONNECTION_TYPE_NOT_CONNECTED

    /** Whether a controller connecting to the playback service is the car. */
    fun isCar(packageName: String): Boolean = packageName == ANDROID_AUTO_PACKAGE

    /**
     * With Auto-play on Android Auto off, the app opens paused when the car connects (spec), even if the car itself
     * asks to resume playing: its first play request this soon after it connected is ignored. A pause, a play the
     * driver asks for later, or another play right after the ignored one (the driver's), goes through.
     */
    fun ignorePlay(autoPlay: Boolean, millisSinceConnected: Long, isPlaying: Boolean, ignoredBefore: Boolean): Boolean =
        !autoPlay && !isPlaying && !ignoredBefore && millisSinceConnected < CONNECT_PLAY_WINDOW_MILLIS
}
