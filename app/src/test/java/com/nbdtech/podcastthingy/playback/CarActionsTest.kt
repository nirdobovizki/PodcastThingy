package com.nbdtech.podcastthingy.playback

import androidx.car.app.connection.CarConnection
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class CarActionsTest {

    @Test
    fun speedPriorityPutsSpeedFirst() {
        assertEquals(
            listOf(CarAction.SPEED, CarAction.SKIP_BACK, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED),
            CarActions.order(AndroidAutoPriority.SPEED),
        )
    }

    @Test
    fun skipPriorityPutsNotInterestedFirst() {
        assertEquals(
            listOf(CarAction.NOT_INTERESTED, CarAction.SKIP_BACK, CarAction.SPEED, CarAction.SKIP_FORWARD),
            CarActions.order(AndroidAutoPriority.SKIP),
        )
    }

    @Test
    fun androidAutoDisconnectingIsTheCarLeaving() {
        assertEquals(
            true,
            CarActions.carLeft(CarConnection.CONNECTION_TYPE_PROJECTION, CarConnection.CONNECTION_TYPE_NOT_CONNECTED),
        )
    }

    @Test
    fun androidAutoConnectingIsNotTheCarLeaving() {
        assertEquals(
            false,
            CarActions.carLeft(CarConnection.CONNECTION_TYPE_NOT_CONNECTED, CarConnection.CONNECTION_TYPE_PROJECTION),
        )
    }

    @Test
    fun noCarWhenTheServiceStartsIsNotTheCarLeaving() {
        assertEquals(false, CarActions.carLeft(previousType = null, type = CarConnection.CONNECTION_TYPE_NOT_CONNECTED))
    }

    @Test
    fun theCarIsAndroidAuto() {
        assertEquals(true, CarActions.isCar("com.google.android.projection.gearhead"))
        assertEquals(false, CarActions.isCar("com.nbdtech.podcastthingy"))
        assertEquals(false, CarActions.isCar("com.android.systemui"))
    }

    @Test
    fun everySpeedHasItsOwnIcon() {
        assertEquals(
            listOf(
                R.drawable.ic_car_speed_1x,
                R.drawable.ic_car_speed_1_5x,
                R.drawable.ic_car_speed_2x,
                R.drawable.ic_car_speed_2_5x,
                R.drawable.ic_car_speed_3x,
            ),
            PlaybackRules.SPEEDS.map { CarActions.speedIcon(it) },
        )
    }

    @Test
    fun aSpeedNotInTheListHasNoIcon() {
        assertEquals(null, CarActions.speedIcon(1.25f))
    }

    private fun queued(
        id: Long,
        positionMs: Long = 0,
        coverPath: String? = null,
        podcastId: Long = 1,
        podcastCoverPath: String? = null,
        podcastArtworkUrl: String? = "https://example.com/cover.jpg",
    ) = QueueEpisode(
        episode = EpisodeEntity(
            id = id,
            podcastId = podcastId,
            guid = "guid-$id",
            title = "Episode $id",
            publishedAt = null,
            durationSeconds = null,
            audioUrl = "https://example.com/$id.mp3",
            filePath = "/episodes/$id.mp3",
            coverPath = coverPath,
            positionMs = positionMs,
        ),
        podcastTitle = "Podcast",
        podcastArtworkUrl = podcastArtworkUrl,
        podcastCoverPath = podcastCoverPath,
    )

    @Test
    fun aSavedPositionDoesNotChangeTheCarsQueue() {
        assertEquals(
            true,
            CarActions.sameCarQueue(listOf(queued(1), queued(2)), listOf(queued(1, positionMs = 5_000), queued(2))),
        )
    }

    @Test
    fun aReorderedQueueChangesTheCarsQueue() {
        assertEquals(false, CarActions.sameCarQueue(listOf(queued(1), queued(2)), listOf(queued(2), queued(1))))
    }

    @Test
    fun anAddedEpisodeChangesTheCarsQueue() {
        assertEquals(false, CarActions.sameCarQueue(listOf(queued(1)), listOf(queued(1), queued(2))))
    }

    @Test
    fun aNewCoverChangesTheCarsQueue() {
        assertEquals(false, CarActions.sameCarQueue(listOf(queued(1)), listOf(queued(1, coverPath = "/covers/1.img"))))
    }

    @Test
    fun podcastsInTheQueueWithOnlyAnOnlineCoverGetTheirCoverSaved() {
        val queue = listOf(
            queued(1, podcastId = 10),
            queued(2, podcastId = 10),
            queued(3, podcastId = 20, podcastCoverPath = "/covers/20.img"),
            queued(4, podcastId = 30),
        )
        assertEquals(listOf(10L, 30L), CarActions.coversToSave(queue))
    }

    @Test
    fun anEpisodeWithItsOwnSavedCoverNeedsNoPodcastCover() {
        assertEquals(emptyList<Long>(), CarActions.coversToSave(listOf(queued(1, coverPath = "/covers/1.img"))))
    }

    @Test
    fun aPodcastWithNoCoverOnlineHasNoCoverToSave() {
        assertEquals(emptyList<Long>(), CarActions.coversToSave(listOf(queued(1, podcastArtworkUrl = null))))
    }
}
