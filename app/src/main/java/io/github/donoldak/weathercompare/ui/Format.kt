package io.github.donoldak.weathercompare.ui

import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.dayOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private val RU = Locale("ru")
private val TIME = DateTimeFormatter.ofPattern("HH:mm", RU)
private val DAY = DateTimeFormatter.ofPattern("d MMMM", RU)
private val DAY_SHORT = DateTimeFormatter.ofPattern("d MMM", RU)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)

/** Не больше одного знака после запятой, без «−0». */
fun number(value: Double): String {
    val tenths = (abs(value) * 10).roundToLong()
    val text = if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10},${tenths % 10}"
    return if (value < 0 && tenths != 0L) "−$text" else text
}

fun signed(value: Double): String = number(value).let { if (it == "0" || it.startsWith("−")) it else "+$it" }

fun Metric.format(value: Double) = number(value) + unit
fun Metric.formatSigned(value: Double) = signed(value) + unit

fun time(epoch: Long, zone: ZoneId): String = TIME.format(Instant.ofEpochSecond(epoch).atZone(zone))
fun shortDate(epoch: Long, zone: ZoneId): String = DAY_SHORT.format(Instant.ofEpochSecond(epoch).atZone(zone))

fun dayTitle(epoch: Long, zone: ZoneId, now: Long): String {
    val day = dayOf(epoch, zone)
    val today = dayOf(now, zone)
    return when (day) {
        today -> "Сегодня, ${DAY.format(day)}"
        today.plusDays(1) -> "Завтра, ${DAY.format(day)}"
        today.minusDays(1) -> "Вчера, ${DAY.format(day)}"
        else -> WEEKDAY.format(day).replaceFirstChar { it.titlecase(RU) }
    }
}

fun moment(epoch: Long, zone: ZoneId, now: Long): String = when (dayOf(epoch, zone)) {
    dayOf(now, zone) -> "сегодня в ${time(epoch, zone)}"
    dayOf(now, zone).minusDays(1) -> "вчера в ${time(epoch, zone)}"
    else -> "${DAY.format(dayOf(epoch, zone))} в ${time(epoch, zone)}"
}

fun leadTitle(hours: Int): String = when {
    hours < 24 -> "$hours ч"
    hours == 24 -> "1 день"
    else -> "${hours / 24} дня"
}

fun capitalized(text: String): String = text.replaceFirstChar { it.titlecase(RU) }
