package com.nbdtech.podcastthingy.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsTest {

    private val limit = SettingLimit(5, 120)

    @Test
    fun numberInRangeIsAccepted() {
        assertEquals(15, limit.parse("15"))
        assertEquals(5, limit.parse("5"))
        assertEquals(120, limit.parse("120"))
    }

    @Test
    fun surroundingSpacesAreIgnored() {
        assertEquals(45, limit.parse(" 45 "))
    }

    @Test
    fun numberOutOfRangeIsRejected() {
        assertNull(limit.parse("4"))
        assertNull(limit.parse("121"))
        assertNull(limit.parse("-10"))
    }

    @Test
    fun textThatIsNotAWholeNumberIsRejected() {
        assertNull(limit.parse(""))
        assertNull(limit.parse("abc"))
        assertNull(limit.parse("1.5"))
        assertNull(limit.parse("99999999999"))
    }

    @Test
    fun defaultsMatchTheSpec() {
        val settings = AppSettings()
        assertEquals(30, settings.skipForwardSeconds)
        assertEquals(10, settings.skipBackSeconds)
        assertEquals(3, settings.queueSpacing)
        assertEquals(3, settings.skipPushDown)
        assertEquals(2, settings.nightlyHour)
        assertEquals(0, settings.nightlyMinute)
        assertEquals(true, settings.wifiOnly)
        assertEquals(5, settings.episodesOnSubscribe)
        assertEquals(6, settings.subscribeMaxAgeMonths)
        assertEquals(10, settings.playedEpisodesKept)
        assertEquals(5, settings.minFreeGigabytes)
        assertEquals(true, settings.normalizeVolume)
        assertEquals(true, settings.autoPlayOnAndroidAuto)
        assertEquals(AndroidAutoPriority.SPEED, settings.androidAutoPriority)
    }
}
