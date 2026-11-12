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
    fun aPartlyPlayedEpisodeShowsHowFarItWasPlayed() {
        assertEquals(0.25, CarActions.completion(positionMs = 150_000, durationSeconds = 600))
    }

    @Test
    fun anEpisodeNotStartedShowsNoProgress() {
        assertEquals(null, CarActions.completion(positionMs = 0, durationSeconds = 600))
    }

    @Test
    fun anEpisodeWithoutADurationShowsNoProgress() {
        assertEquals(null, CarActions.completion(positionMs = 150_000, durationSeconds = null))
        assertEquals(null, CarActions.completion(positionMs = 150_000, durationSeconds = 0))
    }

    @Test
    fun progressPastTheFeedsDurationShowsAsComplete() {
        assertEquals(1.0, CarActions.completion(positionMs = 700_000, durationSeconds = 600))
    }

    @Test
    fun aBrowserAskingForEverythingGetsTheWholeList() {
        assertEquals(listOf(1, 2, 3), CarActions.page(listOf(1, 2, 3), page = 0, pageSize = Int.MAX_VALUE))
    }

    @Test
    fun aBrowserAskingForPagesGetsEachPageOnce() {
        val items = listOf(1, 2, 3, 4, 5)
        assertEquals(listOf(1, 2), CarActions.page(items, page = 0, pageSize = 2))
        assertEquals(listOf(3, 4), CarActions.page(items, page = 1, pageSize = 2))
        assertEquals(listOf(5), CarActions.page(items, page = 2, pageSize = 2))
        assertEquals(emptyList<Int>(), CarActions.page(items, page = 3, pageSize = 2))
    }

    @Test
    fun aPageFarPastTheEndIsEmpty() {
        assertEquals(emptyList<Int>(), CarActions.page(listOf(1, 2), page = 5, pageSize = Int.MAX_VALUE))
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
