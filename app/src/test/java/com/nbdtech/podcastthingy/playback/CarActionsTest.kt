package com.nbdtech.podcastthingy.playback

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
    fun theCarIsAndroidAuto() {
        assertEquals(true, CarActions.isCar("com.google.android.projection.gearhead"))
        assertEquals(false, CarActions.isCar("com.nbdtech.podcastthingy"))
        assertEquals(false, CarActions.isCar("com.android.systemui"))
    }
}
