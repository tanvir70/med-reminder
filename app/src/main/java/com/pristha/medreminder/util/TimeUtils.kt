package com.pristha.medreminder.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeUtils {

    /**
     * Next occurrence of an "HH:mm" wall-clock time: today if still ahead,
     * otherwise tomorrow. Calendar-based on purpose — survives DST/timezone
     * shifts, unlike raw millis arithmetic (plan §9).
     */
    fun nextOccurrence(time: String): Calendar {
        val parts = time.split(":")
        val hour = parts[0].trim().toInt()
        val minute = parts[1].trim().toInt()
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
    }

    /** Today's instant for an "HH:mm" time (may be in the past). */
    fun todayAt(time: String): Long {
        val parts = time.split(":")
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, parts[0].trim().toInt())
            set(Calendar.MINUTE, parts[1].trim().toInt())
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun startOfDay(cal: Calendar = Calendar.getInstance()): Long =
        (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** DST-safe end of day: start of the NEXT day minus 1ms. */
    fun endOfDay(cal: Calendar = Calendar.getInstance()): Long =
        (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis - 1

    fun formatTime(millis: Long): String =
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(millis))

    fun formatDate(millis: Long): String =
        SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(millis))

    fun formatMonth(cal: Calendar): String =
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)

    /** "14:00" -> localized "02:00 PM". Falls back to the raw string. */
    fun formatClock(time: String): String = try {
        val parsed = SimpleDateFormat("HH:mm", Locale.US).parse(time)
        if (parsed != null) SimpleDateFormat("hh:mm a", Locale.getDefault()).format(parsed) else time
    } catch (t: Throwable) {
        time
    }
}
