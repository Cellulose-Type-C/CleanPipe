package org.cleanpipe.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Text formatting shared by the new screens, so counts and times read the same everywhere. */
object Formats {
    /** 950 -> "950", 48_200 -> "48K", 2_140_000 -> "2.1M". */
    fun compactCount(value: Long): String {
        val absolute = abs(value)
        val (divisor, suffix) = when {
            absolute >= 1_000_000_000 -> 1_000_000_000.0 to "B"
            absolute >= 1_000_000 -> 1_000_000.0 to "M"
            absolute >= 1_000 -> 1_000.0 to "K"
            else -> return value.toString()
        }
        val scaled = absolute / divisor
        // One decimal below 10 (2.1M), none above (48K), rounded down the way YouTube shows counts.
        val text = if (scaled < 10) {
            String.format(Locale.getDefault(), "%.1f", floor(scaled * 10) / 10)
                .removeSuffix(".0").removeSuffix(",0")
        } else {
            floor(scaled).toLong().toString()
        }
        return (if (value < 0) "-" else "") + text + suffix
    }

    /** 75 -> "1:15", 3725 -> "1:02:05". */
    fun duration(seconds: Long): String {
        if (seconds < 0) return ""
        val h = seconds / 3600
        val m = seconds % 3600 / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** The time of day in the user's 12- or 24-hour format: "9:41 AM". */
    fun clockTime(context: Context, instant: Instant): String = DateFormat.getTimeFormat(context).format(Date.from(instant))

    /** A date without the year when it is this year's: "Oct 3", "Oct 3, 2025". */
    fun shortDate(context: Context, date: LocalDate): String {
        val millis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or
            if (date.year == LocalDate.now().year) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR
        return DateUtils.formatDateTime(context, millis, flags)
    }
}

/** "3 h 41 min", "52 min", "2 h": the length of a list of videos. */
@Composable
fun totalDurationText(seconds: Long): String {
    val minutes = (seconds + 30) / 60
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0L -> stringResource(R.string.ui_minutes_short, rest)
        rest == 0L -> stringResource(R.string.ui_hours_short, hours)
        else -> stringResource(R.string.ui_hours_minutes_short, hours, rest)
    }
}

/** "2 hours ago", "3 weeks ago", as YouTube words upload dates. */
@Composable
fun relativeTimeText(instant: Instant, now: Instant = Instant.now()): String {
    val elapsed = Duration.between(instant, now)
    if (elapsed.isNegative) {
        // Premieres and scheduled streams.
        return stringResource(R.string.ui_scheduled, Formats.shortDate(LocalContext.current, instant.atZone(ZoneId.systemDefault()).toLocalDate()))
    }
    val minutes = elapsed.toMinutes()
    val hours = elapsed.toHours()
    val days = elapsed.toDays()
    return when {
        minutes < 1 -> stringResource(R.string.ui_just_now)
        hours < 1 -> pluralStringResource(R.plurals.ui_minutes_ago, minutes.toInt(), minutes)
        days < 1 -> pluralStringResource(R.plurals.ui_hours_ago, hours.toInt(), hours)
        days < 7 -> pluralStringResource(R.plurals.ui_days_ago, days.toInt(), days)
        days < 30 -> pluralStringResource(R.plurals.ui_weeks_ago, (days / 7).toInt(), days / 7)
        days < 365 -> pluralStringResource(R.plurals.ui_months_ago, (days / 30).toInt(), days / 30)
        else -> pluralStringResource(R.plurals.ui_years_ago, (days / 365).toInt(), days / 365)
    }
}

/** "120K views", or "1.2K watching" for a live stream. */
@Composable
fun viewsText(video: VideoItem): String? {
    if (video.viewCount < 0) return null
    val quantity = video.viewCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val count = Formats.compactCount(video.viewCount)
    return if (video.isLive) {
        pluralStringResource(R.plurals.ui_watching, quantity, count)
    } else {
        pluralStringResource(R.plurals.ui_views, quantity, count)
    }
}

/** When the video came out, in the words the lists use. */
@Composable
fun uploadedText(video: VideoItem): String? = when {
    video.isLive -> null
    video.uploadedAt != null -> relativeTimeText(video.uploadedAt)
    else -> video.uploadedText?.takeIf { it.isNotBlank() }
}

/** "Night Sky · 120K views · 2 hours ago", leaving out what isn't known. */
@Composable
fun videoDetailsText(video: VideoItem, withChannel: Boolean): String = listOfNotNull(
    video.channelName.takeIf { withChannel && it.isNotBlank() },
    viewsText(video),
    uploadedText(video)
).joinToString(" · ")
