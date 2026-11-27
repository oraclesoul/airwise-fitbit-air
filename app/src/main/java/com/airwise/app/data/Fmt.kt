package com.airwise.app.data

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object Fmt {
    fun duration(min: Int): String {
        val h = min / 60
        val m = min % 60
        return if (h == 0) "${m}m" else "${h}h ${m}m"
    }

    fun time(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalTime()
            .format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

    fun clock(minuteOfDay: Int): String =
        LocalTime.of((minuteOfDay / 60) % 24, minuteOfDay % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

    fun bedtime(shiftedMinutes: Double): String = clock(((shiftedMinutes.roundToInt()) % (24 * 60) + 24 * 60) % (24 * 60))

    fun km(meters: Double): String = String.format(Locale.getDefault(), "%.2f km", meters / 1000.0)

    fun number(n: Long): String = String.format(Locale.getDefault(), "%,d", n)

    fun ago(ms: Long): String {
        val diff = (System.currentTimeMillis() - ms) / 60_000
        return when {
            diff < 1 -> "just now"
            diff < 60 -> "$diff min ago"
            diff < 24 * 60 -> "${diff / 60} h ago"
            else -> "${diff / (24 * 60)} d ago"
        }
    }

    fun pace(distanceM: Double?, durationMin: Int): String? {
        if (distanceM == null || distanceM < 100 || durationMin <= 0) return null
        val secPerKm = durationMin * 60.0 / (distanceM / 1000.0)
        return "%d:%02d /km".format(Locale.getDefault(), (secPerKm / 60).toInt(), (secPerKm % 60).toInt())
    }

    fun signed(v: Double, digits: Int = 0): String =
        (if (v >= 0) "+" else "−") + String.format(Locale.getDefault(), "%.${digits}f", abs(v))
}
