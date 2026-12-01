package org.cleanpipe.app.playmode

import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsRetryAfterTest {
    private val now = 1_700_000_000_000L

    @Test
    fun numericSecondsAreUsedAsCooldown() {
        assertEquals(2_000L, retryAfterMillis("2", now))
    }

    @Test
    fun missingHeaderUsesDefaultCooldown() {
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis(null, now))
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis("  ", now))
    }

    @Test
    fun invalidOrNonPositiveHeaderUsesDefaultCooldown() {
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis("soon", now))
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis("0", now))
        assertEquals(DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis("-5", now))
    }

    @Test
    fun oversizedDelayIsCapped() {
        assertEquals(MAX_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis("999999", now))
        assertEquals(MAX_RATE_LIMIT_COOLDOWN_MILLIS, retryAfterMillis(Long.MAX_VALUE.toString(), now))
    }

    @Test
    fun httpDateBecomesRemainingDelay() {
        val date = httpDate(DateTimeFormatter.RFC_1123_DATE_TIME, now + 5_000)
        assertEquals(5_000L, retryAfterMillis(date, now))
    }

    @Test
    fun httpDateInThePastIsClampedToMinimumCooldown() {
        val date = httpDate(DateTimeFormatter.RFC_1123_DATE_TIME, now - 60_000)
        assertEquals(1_000L, retryAfterMillis(date, now))
    }

    @Test
    fun legacyHttpDateIsHonoured() {
        val formatter = DateTimeFormatter.ofPattern("EEEE, dd-MMM-yy HH:mm:ss zzz", Locale.US)
        val date = httpDate(formatter, now + 5_000)
        assertEquals(5_000L, retryAfterMillis(date, now))
    }

    private fun httpDate(formatter: DateTimeFormatter, epochMillis: Long): String = formatter.format(
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZoneOffset.UTC)
    )
}
