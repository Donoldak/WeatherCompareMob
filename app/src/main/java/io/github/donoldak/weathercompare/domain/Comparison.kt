package io.github.donoldak.weathercompare.domain

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

@Serializable
data class Reading(
    val temperature: Double? = null,
    val feelsLike: Double? = null,
    val humidity: Double? = null,
    val pressureMm: Double? = null,
    val wind: Double? = null,
    val condition: String? = null,
)

@Serializable
data class ForecastPoint(val capturedAt: Long, val reading: Reading)

@Serializable
data class Actual(val capturedAt: Long, val windDirection: String?, val reading: Reading)

/**
 * Один целевой час. Из множества почасовых снимков прогноза оставлены только нужные:
 * самый свежий и по одному на каждую заблаговременность из [LEADS].
 */
@Serializable
data class Slot(
    val target: Long,
    val actual: Actual? = null,
    val latest: ForecastPoint? = null,
    val byLead: Map<Int, ForecastPoint> = emptyMap(),
)

/** За сколько часов до целевого часа был сделан прогноз. OpenWeather даёт не больше 5 суток. */
val LEADS = listOf(3, 12, 24, 48, 72, 96)

/** Насколько возраст снимка может отличаться от заблаговременности (снимки делаются раз в час). */
private const val LEAD_TOLERANCE_SECONDS = 90 * 60L

fun hpaToMm(hpa: Double): Double = hpa * 0.750062

fun slotOf(target: Long, actual: Actual?, forecasts: List<ForecastPoint>): Slot {
    // Снимок, сделанный после наступления часа, прогнозом не считается.
    val honest = forecasts.filter { it.capturedAt < target }
    val byLead = LEADS.mapNotNull { lead ->
        val wanted = target - lead * 3600L
        honest.minByOrNull { abs(it.capturedAt - wanted) }
            ?.takeIf { abs(it.capturedAt - wanted) <= LEAD_TOLERANCE_SECONDS }
            ?.let { lead to it }
    }.toMap()
    return Slot(target, actual, honest.maxByOrNull { it.capturedAt }, byLead)
}

enum class Metric(val title: String, val unit: String, val closeEnough: Double) {
    TEMPERATURE("Температура", "°", 2.0),
    FEELS_LIKE("По ощущению", "°", 2.0),
    HUMIDITY("Влажность", "%", 10.0),
    PRESSURE("Давление", " мм", 3.0),
    WIND("Ветер", " м/с", 2.0),
    ;

    fun of(reading: Reading): Double? = when (this) {
        TEMPERATURE -> reading.temperature
        FEELS_LIKE -> reading.feelsLike
        HUMIDITY -> reading.humidity
        PRESSURE -> reading.pressureMm
        WIND -> reading.wind
    }
}

/** Прогноз и факт для одного часа (или средние за день). */
data class Match(
    val time: Long,
    val forecast: Double,
    val actual: Double,
    val forecastCondition: String? = null,
    val actualCondition: String? = null,
) {
    /** Плюс означает, что прогноз был завышен. */
    val error get() = forecast - actual
}

data class Stats(
    val count: Int,
    /** Средняя абсолютная ошибка. */
    val meanAbs: Double,
    /** Средняя ошибка со знаком. */
    val bias: Double,
    /** Доля прогнозов с ошибкой не больше [Metric.closeEnough], 0..1. */
    val closeShare: Double,
)

fun pairs(slots: List<Slot>, metric: Metric, lead: Int): List<Match> = slots.mapNotNull { slot ->
    val forecast = slot.byLead[lead]?.reading ?: return@mapNotNull null
    val actual = slot.actual?.reading ?: return@mapNotNull null
    Match(
        time = slot.target,
        forecast = metric.of(forecast) ?: return@mapNotNull null,
        actual = metric.of(actual) ?: return@mapNotNull null,
        forecastCondition = forecast.condition,
        actualCondition = actual.condition,
    )
}

fun stats(pairs: List<Match>, metric: Metric): Stats? {
    if (pairs.isEmpty()) return null
    return Stats(
        count = pairs.size,
        meanAbs = pairs.map { abs(it.error) }.average(),
        bias = pairs.map { it.error }.average(),
        closeShare = pairs.count { abs(it.error) <= metric.closeEnough + 1e-9 }.toDouble() / pairs.size,
    )
}

fun meanErrorByLead(slots: List<Slot>, metric: Metric): Map<Int, Double> =
    LEADS.mapNotNull { lead -> stats(pairs(slots, metric, lead), metric)?.let { lead to it.meanAbs } }.toMap()

fun dailyMeans(pairs: List<Match>, zone: ZoneId): List<Match> =
    pairs.groupBy { dayOf(it.time, zone) }.map { (day, items) ->
        Match(
            time = day.atTime(12, 0).atZone(zone).toEpochSecond(),
            forecast = items.map { it.forecast }.average(),
            actual = items.map { it.actual }.average(),
        )
    }.sortedBy { it.time }

fun dayOf(epochSecond: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochSecond(epochSecond).atZone(zone).toLocalDate()
