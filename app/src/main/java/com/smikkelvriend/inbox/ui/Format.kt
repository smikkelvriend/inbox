package com.smikkelvriend.inbox.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Format {
    private val nl = Locale("nl", "NL")
    private val time = DateTimeFormatter.ofPattern("HH:mm", nl)
    private val shortDate = DateTimeFormatter.ofPattern("d MMM", nl)
    private val longDate = DateTimeFormatter.ofPattern("d MMM yyyy", nl)

    /** Tijd in de lijst: 14:05, gisteren, ma, 3 dec, 3 dec 2025. */
    fun listTime(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val t = Instant.ofEpochMilli(millis).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val d = t.toLocalDate()
        return when {
            d == today -> t.format(time)
            d == today.minusDays(1) -> "gisteren"
            d.isAfter(today.minusDays(7)) -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, nl).removeSuffix(".")
            d.year == today.year -> t.format(shortDate)
            else -> t.format(longDate)
        }
    }

    fun clock(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(time)

    /** Kopje boven een dag in een gesprek: Vandaag, Gisteren, maandag 14 december. */
    fun day(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (d) {
            today -> "Vandaag"
            today.minusDays(1) -> "Gisteren"
            else -> {
                val wd = d.dayOfWeek.getDisplayName(TextStyle.FULL, nl)
                val pattern = if (d.year == today.year) "d MMMM" else "d MMMM yyyy"
                "$wd ${d.format(DateTimeFormatter.ofPattern(pattern, nl))}"
            }
        }
    }

    fun sameDay(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        localDate(a, zone) == localDate(b, zone)

    private fun localDate(m: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(m).atZone(zone).toLocalDate()

    /** Initialen voor een avatar zonder foto: "Jan de Vries" -> "JV", "+31 6 1234" -> "#". */
    fun initials(name: String): String {
        val words = name.split(Regex("\\s+")).filter { w -> w.firstOrNull()?.isLetter() == true }
        if (words.isEmpty()) return "#"
        val first = words.first().first()
        val last = if (words.size > 1) words.last().first() else null
        return (first.toString() + (last?.toString() ?: "")).uppercase(nl)
    }
}
