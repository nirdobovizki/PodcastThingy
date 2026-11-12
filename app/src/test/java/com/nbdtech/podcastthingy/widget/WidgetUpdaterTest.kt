package com.nbdtech.podcastthingy.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetUpdaterTest {

    @Test
    fun aLargeCoverIsReadSmallerButNeverSmallerThanTheWidgetShowsIt() {
        // 3000 / 16 = 187, still at least 154; 3000 / 32 would be too small.
        assertEquals(16, WidgetUpdater.coverSampleSize(width = 3000, height = 3000, size = 154))
    }

    @Test
    fun theSmallerSideDecidesForACoverThatIsNotSquare() {
        assertEquals(2, WidgetUpdater.coverSampleSize(width = 3000, height = 400, size = 154))
    }

    @Test
    fun aCoverNoLargerThanTheWidgetShowsItIsReadWhole() {
        assertEquals(1, WidgetUpdater.coverSampleSize(width = 154, height = 154, size = 154))
        assertEquals(1, WidgetUpdater.coverSampleSize(width = 100, height = 100, size = 154))
    }

    @Test
    fun aCoverWhoseSizeCantBeReadIsReadWhole() {
        assertEquals(1, WidgetUpdater.coverSampleSize(width = -1, height = -1, size = 154))
    }
}
