package com.nbdtech.podcastthingy.playback

import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.settings.AndroidAutoPriority
import org.junit.Assert.assertEquals
import org.junit.Test

class CarActionsTest {

    @Test
    fun speedPriorityPutsSpeedSecond() {
        assertEquals(
            listOf(CarAction.SKIP_BACK, CarAction.SPEED, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED),
            CarActions.order(AndroidAutoPriority.SPEED),
        )
    }

    @Test
    fun skipPriorityPutsSpeedLast() {
        assertEquals(
            listOf(CarAction.SKIP_BACK, CarAction.SKIP_FORWARD, CarAction.NOT_INTERESTED, CarAction.SPEED),
            CarActions.order(AndroidAutoPriority.SKIP),
        )
    }

    @Test
    fun withAutoPlayOffTheCarsOwnPlayRightAfterConnectingIsIgnored() {
        assertEquals(true, CarActions.ignorePlay(autoPlay = false, millisSinceConnected = 1_000, isPlaying = false))
    }

    @Test
    fun withAutoPlayOnTheCarMayPlay() {
        assertEquals(false, CarActions.ignorePlay(autoPlay = true, millisSinceConnected = 1_000, isPlaying = false))
    }

    @Test
    fun laterPlayRequestsFromTheCarAreTheDriversOwn() {
        assertEquals(false, CarActions.ignorePlay(autoPlay = false, millisSinceConnected = 10_000, isPlaying = false))
    }

    @Test
    fun pausingRightAfterConnectingIsNeverIgnored() {
        // Play/pause while playing pauses.
        assertEquals(false, CarActions.ignorePlay(autoPlay = false, millisSinceConnected = 1_000, isPlaying = true))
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
}
