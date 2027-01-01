package com.example.geoquiz.ui.common

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** "10:42" today, "Yesterday", "Mon" this week, otherwise "12 Dec". */
fun formatListTime(timestamp: Long, now: Long = System.currentTimeMillis(), locale: Locale = Locale.getDefault()): String {
    if (timestamp <= 0L) return ""
    return when (val days = daysBetween(timestamp, now)) {
        0 -> SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
        1 -> "Yesterday"
        in 2..6 -> SimpleDateFormat("EEE", locale).format(Date(timestamp))
        else -> if (days < 0) {
            SimpleDateFormat("HH:mm", locale).format(Date(timestamp))
        } else {
            SimpleDateFormat("d MMM", locale).format(Date(timestamp))
        }
    }
}

/** "10:42". */
fun formatClock(timestamp: Long, locale: Locale = Locale.getDefault()): String =
    SimpleDateFormat("HH:mm", locale).format(Date(timestamp))

/** "Today", "Yesterday" or "Monday, 12 December". */
fun formatDayHeader(timestamp: Long, now: Long = System.currentTimeMillis(), locale: Locale = Locale.getDefault()): String =
    when (daysBetween(timestamp, now)) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> SimpleDateFormat("EEEE, d MMMM", locale).format(Date(timestamp))
    }

/** "2 min ago", "3 h ago", or the list time for older ones. */
fun formatAgo(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = (now - timestamp) / 60_000
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> formatListTime(timestamp, now)
    }
}

/** Calendar days from [timestamp] to [now] in the phone's time zone (0 = same day). */
fun daysBetween(timestamp: Long, now: Long): Int {
    val start = startOfDay(timestamp)
    val end = startOfDay(now)
    return ((end - start + 12 * 3_600_000L) / 86_400_000L).toInt() // +12 h absorbs daylight-saving shifts
}

fun startOfDay(timestamp: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timestamp
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
