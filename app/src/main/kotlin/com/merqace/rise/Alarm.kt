package com.merqace.rise

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val days: Set<Int>,
    val name: String,
    val sound: String,
    val snooze: Int,
    val on: Boolean,
    val snoozedUntil: Long = 0,
)

fun Alarm.active(now: Long = System.currentTimeMillis()) = on || snoozedUntil > now

fun Alarm.nextRing(now: ZonedDateTime): ZonedDateTime {
    val time = LocalTime.of(hour, minute)
    for (i in 0L..8L) {
        val date = now.toLocalDate().plusDays(i)
        if (days.isNotEmpty() && date.dayOfWeek.value !in days) continue
        val at = date.atTime(time).atZone(now.zone)
        if (at.isAfter(now)) return at
    }
    return now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
}

fun Alarm.nextMillis(now: ZonedDateTime): Long? {
    val regular = if (on) nextRing(now).toInstant().toEpochMilli() else null
    val snoozed = snoozedUntil.takeIf { it > now.toInstant().toEpochMilli() }
    return listOfNotNull(regular, snoozed).minOrNull()
}

fun List<Alarm>.soonest(now: ZonedDateTime): Pair<Alarm, Long>? =
    mapNotNull { a -> a.nextMillis(now)?.let { a to it } }.minByOrNull { it.second }

fun twelveHour(hour: Int) = (hour + 11) % 12 + 1

fun clock(hour: Int, minute: Int, twelve: Boolean): String {
    val mm = minute.toString().padStart(2, '0')
    return if (twelve) "${twelveHour(hour)}:$mm ${if (hour < 12) "AM" else "PM"}" else "${hour.toString().padStart(2, '0')}:$mm"
}

fun weekFrom(first: DayOfWeek) = List(7) { first.plus(it.toLong()).value }

fun dayText(days: Set<Int>, week: List<Int>, locale: Locale = Locale.ENGLISH): String {
    if (days.isEmpty()) return "Once"
    if (days.size == 7) return "Every day"
    val order = week.filter { it in days }
    val names = order.map { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale) }
    val spots = order.map { week.indexOf(it) }
    return when {
        names.size == 1 -> names[0]
        names.size == 2 -> "${names[0]} and ${names[1]}"
        spots.last() - spots.first() == spots.size - 1 -> "${names.first()} to ${names.last()}"
        else -> names.joinToString(", ")
    }
}

fun untilText(minutes: Long): String = when {
    minutes >= 1440 -> "${minutes / 1440} d ${minutes % 1440 / 60} h"
    minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
    minutes < 1 -> "1 min"
    else -> "$minutes min"
}

fun isNewer(candidate: String, installed: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(installed)
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}
