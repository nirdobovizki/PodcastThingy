package com.nbdtech.podcastthingy.data.feed

import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.util.Locale

// Parses the loosely formatted values podcast feeds put in <pubDate> and <itunes:duration>.
object FeedValues {

    private const val UTC_OFFSET = "+0000"

    // Time zone names RFC 822 allows in place of a numeric offset.
    private val zoneNameOffsets = mapOf(
        "GMT" to UTC_OFFSET,
        "UT" to UTC_OFFSET,
        "UTC" to UTC_OFFSET,
        "Z" to UTC_OFFSET,
        "EST" to "-0500",
        "EDT" to "-0400",
        "CST" to "-0600",
        "CDT" to "-0500",
        "MST" to "-0700",
        "MDT" to "-0600",
        "PST" to "-0800",
        "PDT" to "-0700",
    )

    // The weekday is dropped before parsing, because feeds often get it wrong.
    private val dateFormatter: DateTimeFormatter = DateTimeFormatterBuilder()
        .parseCaseInsensitive()
        .appendPattern("d MMM yyyy HH:mm[:ss] xx")
        .toFormatter(Locale.ENGLISH)

    /** Returns the duration in seconds for "H:MM:SS", "MM:SS" or plain seconds, or null when unreadable. */
    fun parseDuration(text: String): Long? {
        val parts = text.trim().split(':')
        if (parts.size > 3) return null
        var total = 0.0
        for (part in parts) {
            val value = part.trim().toDoubleOrNull() ?: return null
            total = total * 60 + value
        }
        return total.toLong()
    }

    /** Returns epoch milliseconds for an RFC 822 date, or null when unreadable. */
    fun parseDate(text: String): Long? {
        val tokens = text.trim().split(' ').filter { it.isNotEmpty() }.toMutableList()
        if (tokens.isEmpty()) return null
        if (tokens[0].trimEnd(',').toIntOrNull() == null) tokens.removeAt(0)
        if (tokens.isEmpty()) return null
        val zoneOffset = zoneNameOffsets[tokens.last().uppercase(Locale.ENGLISH)]
        if (zoneOffset != null) tokens[tokens.size - 1] = zoneOffset
        return try {
            OffsetDateTime.parse(tokens.joinToString(" "), dateFormatter).toInstant().toEpochMilli()
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
