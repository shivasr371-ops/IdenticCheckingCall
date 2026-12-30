package com.identic.checkingcall.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DurationFormatter {

    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val shortDateFormat = SimpleDateFormat("dd MMM", Locale.getDefault())
    private val dayOfWeekFormat = SimpleDateFormat("EEEE", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    /** Formats seconds into clean human-readable duration like "2h 14m", "18m 05s", or "42s". */
    fun formatDuration(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        if (safe == 0L) return "0s"
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h 0m"
            minutes > 0 && seconds > 0 -> "${minutes}m ${seconds}s"
            minutes > 0 -> "${minutes}m"
            else -> "${seconds}s"
        }
    }

    /** Formats seconds compactly for headline stats like "02h 15m" or "12m 08s". */
    fun formatHoursMinutes(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return when {
            hours > 0 -> String.format(Locale.US, "%dh %02dm", hours, minutes)
            minutes > 0 -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
            else -> "${seconds}s"
        }
    }

    fun formatTime(timestampMs: Long): String =
        if (timestampMs <= 0L) "—" else timeFormat.format(Date(timestampMs))

    fun formatDate(timestampMs: Long): String =
        if (timestampMs <= 0L) "—" else dateFormat.format(Date(timestampMs))

    fun formatShortDate(timestampMs: Long): String =
        if (timestampMs <= 0L) "—" else shortDateFormat.format(Date(timestampMs))

    fun formatDateTime(timestampMs: Long): String =
        if (timestampMs <= 0L) "—" else dateTimeFormat.format(Date(timestampMs))

    fun startOfDay(timestampMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestampMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDay(timestampMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestampMs
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun dayLabel(dayStartMs: Long): String {
        val today = startOfDay(System.currentTimeMillis())
        val yesterday = today - 24L * 60L * 60L * 1000L
        return when (startOfDay(dayStartMs)) {
            today -> "Today"
            yesterday -> "Yesterday"
            else -> shortDateFormat.format(Date(dayStartMs))
        }
    }

    fun daySubLabel(dayStartMs: Long): String {
        val today = startOfDay(System.currentTimeMillis())
        val yesterday = today - 24L * 60L * 60L * 1000L
        return when (startOfDay(dayStartMs)) {
            today, yesterday -> dateFormat.format(Date(dayStartMs))
            else -> dayOfWeekFormat.format(Date(dayStartMs))
        }
    }
}
