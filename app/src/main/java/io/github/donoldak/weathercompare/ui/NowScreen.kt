package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.donoldak.weathercompare.domain.Actual
import io.github.donoldak.weathercompare.domain.LEADS
import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.Slot
import io.github.donoldak.weathercompare.domain.dayOf
import java.time.ZoneId

/** Факт появляется раз в 3 часа; если он старше, сервер, вероятно, пропустил замер. */
private const val STALE_SECONDS = 4 * 3600L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowScreen(state: NowState, now: Long, zone: ZoneId, onRefresh: () -> Unit) {
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        val slots = state.feed?.slots.orEmpty()
        val measured = slots.lastOrNull { it.actual != null }
        val upcoming = slots.filter { it.target > now && it.latest != null }.groupBy { dayOf(it.target, zone) }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.error != null) {
                item {
                    val saved = state.feed?.let { " Показаны данные, полученные ${moment(it.fetchedAt, zone, now)}." }
                    Notice(state.error + saved.orEmpty(), "Повторить", onRefresh)
                }
            }
            if (state.feed != null) {
                item {
                    val actual = measured?.actual
                    if (actual != null) {
                        CurrentWeather(actual, now, zone)
                    } else {
                        Panel { Text("За последние двое суток сервер не записал фактическую погоду.") }
                    }
                }
                if (measured != null) item { ForecastCheck(measured, zone) }
                if (upcoming.isEmpty()) {
                    item { Panel { Text("На сервере нет прогноза на ближайшие дни.") } }
                }
                items(upcoming.values.toList()) { day -> DayForecast(day, now, zone) }
            }
        }
    }
}

@Composable
private fun CurrentWeather(actual: Actual, now: Long, zone: ZoneId) = Panel {
    val reading = actual.reading
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                reading.temperature?.let { signed(it) + "°" } ?: "Нет данных",
                fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight.SemiBold,
            )
            reading.condition?.let { Text(capitalized(it), style = MaterialTheme.typography.titleMedium) }
            reading.feelsLike?.let { Secondary("По ощущению ${signed(it)}°") }
        }
        SkyIcon(reading.condition, Modifier.size(88.dp))
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        val wind = reading.wind?.let { Metric.WIND.format(it) + actual.windDirection?.let { d -> ", $d" }.orEmpty() }
        Fact("Ветер", wind, Modifier.weight(1f))
        Fact("Влажность", reading.humidity?.let(Metric.HUMIDITY::format), Modifier.weight(1f))
        Fact("Давление", reading.pressureMm?.let(Metric.PRESSURE::format), Modifier.weight(1f))
    }
    val stale = now - actual.capturedAt > STALE_SECONDS
    Secondary(
        "Gismeteo, измерено ${moment(actual.capturedAt, zone, now)}" +
            if (stale) ". Более свежих данных на сервере нет." else "",
    )
}

@Composable
private fun Fact(title: String, value: String?, modifier: Modifier) = Column(modifier) {
    Secondary(title)
    Text(value ?: "нет", style = MaterialTheme.typography.titleMedium)
}

/** Что обещал прогноз на тот час, для которого уже известен факт. */
@Composable
private fun ForecastCheck(slot: Slot, zone: ZoneId) = Panel {
    val fact = slot.actual?.reading?.temperature
    val rows = LEADS.mapNotNull { lead -> slot.byLead[lead]?.reading?.temperature?.let { lead to it } }
    Text("Что обещал прогноз на ${time(slot.target, zone)}", style = MaterialTheme.typography.titleMedium)
    if (fact == null || rows.isEmpty()) {
        Secondary("Для этого часа не хватает данных для сравнения.")
        return@Panel
    }
    Row(Modifier.fillMaxWidth()) {
        Secondary("Сделан", Modifier.weight(1f))
        Secondary("Прогноз", Modifier.weight(1f))
        Secondary("Отличие от факта", Modifier.weight(1.4f))
    }
    for ((lead, value) in rows) {
        Row(Modifier.fillMaxWidth()) {
            Text("за ${leadTitle(lead)}", Modifier.weight(1f))
            Text(signed(value) + "°", Modifier.weight(1f))
            Text(differenceText(value - fact), Modifier.weight(1.4f), fontWeight = FontWeight.Medium)
        }
    }
}

private fun differenceText(error: Double): String = when (val text = number(kotlin.math.abs(error))) {
    "0" -> "точно"
    else -> if (error > 0) "на $text° теплее" else "на $text° холоднее"
}

@Composable
private fun DayForecast(slots: List<Slot>, now: Long, zone: ZoneId) = Panel {
    Text(dayTitle(slots.first().target, zone, now), style = MaterialTheme.typography.titleMedium)
    for (slot in slots) {
        val reading = slot.latest?.reading ?: continue
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Secondary(time(slot.target, zone), Modifier.width(44.dp))
            SkyIcon(reading.condition, Modifier.size(28.dp))
            Text(
                reading.condition?.let(::capitalized).orEmpty(),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                reading.temperature?.let { signed(it) + "°" } ?: "нет",
                Modifier.width(60.dp),
                textAlign = TextAlign.End,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
