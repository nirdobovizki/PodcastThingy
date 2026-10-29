package com.nbdtech.podcastthingy.data.opml

import org.junit.Assert.assertEquals
import org.junit.Test

class OpmlImporterTest {

    @Test
    fun confirmsWhenThereAreNewFeeds() {
        val plan = OpmlImportPlan(listOf(OpmlFeed("https://a", "A")), alreadySubscribed = 2)
        assertEquals(OpmlImportState.Confirm(plan), stateAfterReading(plan))
    }

    @Test
    fun confirmsWhenAllFeedsAreAlreadySubscribed() {
        val plan = OpmlImportPlan(emptyList(), alreadySubscribed = 3)
        assertEquals(OpmlImportState.Confirm(plan), stateAfterReading(plan))
    }

    @Test
    fun fileWithoutFeedsFinishesWithoutConfirming() {
        val plan = OpmlImportPlan(emptyList(), alreadySubscribed = 0)
        assertEquals(OpmlImportState.Finished(added = 0, alreadySubscribed = 0, failed = emptyList()), stateAfterReading(plan))
    }
}
