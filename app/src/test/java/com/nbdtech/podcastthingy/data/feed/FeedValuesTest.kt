package com.nbdtech.podcastthingy.data.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.OffsetDateTime
import java.time.ZoneOffset

class FeedValuesTest {

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int, offsetHours: Int = 0) =
        OffsetDateTime.of(year, month, day, hour, minute, second, 0, ZoneOffset.ofHours(offsetHours))
            .toInstant().toEpochMilli()

    @Test
    fun durationInHoursMinutesSeconds() = assertEquals(3723L, FeedValues.parseDuration("1:02:03"))

    @Test
    fun durationInMinutesSeconds() = assertEquals(3723L, FeedValues.parseDuration("62:03"))

    @Test
    fun durationInSeconds() = assertEquals(3723L, FeedValues.parseDuration("3723"))

    @Test
    fun durationWithFraction() = assertEquals(3723L, FeedValues.parseDuration("3723.6"))

    @Test
    fun durationWithSpaces() = assertEquals(90L, FeedValues.parseDuration(" 1:30 "))

    @Test
    fun durationEmpty() = assertNull(FeedValues.parseDuration(""))

    @Test
    fun durationInvalid() = assertNull(FeedValues.parseDuration("about an hour"))

    @Test
    fun dateWithNumericOffset() =
        assertEquals(utcMillis(2025, 10, 22, 7, 0, 0), FeedValues.parseDate("Wed, 22 Oct 2025 07:00:00 +0000"))

    @Test
    fun dateWithGmt() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0), FeedValues.parseDate("Wed, 8 Oct 2025 07:00:00 GMT"))

    @Test
    fun dateWithoutWeekday() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0), FeedValues.parseDate("8 Oct 2025 07:00:00 GMT"))

    @Test
    fun dateWithoutSeconds() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0), FeedValues.parseDate("Wed, 08 Oct 2025 07:00 GMT"))

    @Test
    fun dateWithUsTimeZoneName() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0, -4), FeedValues.parseDate("Wed, 08 Oct 2025 07:00:00 EDT"))

    @Test
    fun dateWithPacificStandardTime() =
        assertEquals(utcMillis(2025, 1, 8, 7, 0, 0, -8), FeedValues.parseDate("Wed, 08 Jan 2025 07:00:00 PST"))

    @Test
    fun dateWithWrongWeekdayStillParses() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0), FeedValues.parseDate("Mon, 08 Oct 2025 07:00:00 GMT"))

    @Test
    fun dateWithExtraSpaces() =
        assertEquals(utcMillis(2025, 10, 8, 7, 0, 0), FeedValues.parseDate("  Wed,  08 Oct 2025 07:00:00 GMT "))

    @Test
    fun dateInvalid() = assertNull(FeedValues.parseDate("yesterday"))
}
