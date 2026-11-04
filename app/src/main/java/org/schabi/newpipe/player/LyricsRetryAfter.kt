package org.schabi.newpipe.player

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Used when a 429 response carries no usable Retry-After value. */
internal const val DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS = 60_000L

/** Upper bound for a server-requested cooldown, so a bad header cannot block lyrics for long. */
internal const val MAX_RATE_LIMIT_COOLDOWN_MILLIS = 15 * 60_000L

/**
 * Converts a Retry-After header into a cooldown in milliseconds. Accepts both defined forms
 * (delay in seconds or an HTTP date) and falls back to a bounded default when it is absent or
 * invalid. The result is always at least one second and at most [MAX_RATE_LIMIT_COOLDOWN_MILLIS].
 */
internal fun retryAfterMillis(raw: String?, nowMillis: Long): Long {
    val value = raw?.trim().orEmpty()
    val delayMillis = if (value.isEmpty()) {
        DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
    } else {
        value.toLongOrNull()?.let { seconds ->
            if (seconds <= 0) {
                DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
            } else {
                TimeUnit.SECONDS.toMillis(minOf(seconds, MAX_RATE_LIMIT_COOLDOWN_MILLIS / 1000))
            }
        } ?: httpDateMillis(value, nowMillis) ?: DEFAULT_RATE_LIMIT_COOLDOWN_MILLIS
    }
    return delayMillis.coerceIn(1_000L, MAX_RATE_LIMIT_COOLDOWN_MILLIS)
}

private fun httpDateMillis(value: String, nowMillis: Long): Long? {
    val target = parseHttpDate(value, DateTimeFormatter.RFC_1123_DATE_TIME)
        ?: parseHttpDate(value, rfc850DateTime)
        ?: return null
    return (target - nowMillis).coerceAtLeast(0)
}

private fun parseHttpDate(value: String, formatter: DateTimeFormatter): Long? = runCatching {
    ZonedDateTime.parse(value, formatter).toInstant().toEpochMilli()
}.getOrNull()

private val rfc850DateTime: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEEE, dd-MMM-yy HH:mm:ss zzz", Locale.US)
