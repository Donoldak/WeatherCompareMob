package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.donoldak.weathercompare.domain.LEADS
import io.github.donoldak.weathercompare.domain.Match
import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.Stats
import io.github.donoldak.weathercompare.domain.dailyMeans
import io.github.donoldak.weathercompare.domain.dayOf
import io.github.donoldak.weathercompare.domain.meanErrorByLead
import io.github.donoldak.weathercompare.domain.pairs
import io.github.donoldak.weathercompare.domain.stats
import java.time.ZoneId
import kotlin.math.roundToInt

private val PERIODS = listOf(7, 30, 90)

@Composable
fun AccuracyScreen(
    state: AccuracyState,
    now: Long,
    zone: ZoneId,
    onDays: (Int) -> Unit,
    onLead: (Int) -> Unit,
    onMetric: (Metric) -> Unit,
    onRetry: () -> Unit,
) {
    val slots = state.slots
    val matches = remember(slots, state.metric, state.lead) { slots?.let { pairs(it, state.metric, state.lead) } }
    val summary = remember(matches) { matches?.let { stats(it, state.metric) } }
    val byLead = remember(slots, state.metric) { slots?.let { meanErrorByLead(it, state.metric) } }
    val daily = state.days > 7
    val points = remember(matches, daily, zone) { matches?.let { if (daily) dailyMeans(it, zone) else it } }
    val byDay = remember(matches, zone) { matches.orEmpty().asReversed().groupBy { dayOf(it.time, zone) }.values.toList() }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Choice("Показатель", Metric.entries, state.metric, { it.title }, onMetric)
                Choice("Период", PERIODS, state.days, { "$it дней" }, onDays)
                Choice("Прогноз сделан за", LEADS, state.lead, ::leadTitle, onLead)
            }
        }
        if (state.error != null) item { Notice(state.error, "Повторить", onRetry) }
        if (state.loading) {
            item {
                Panel {
                    Text("Загружаю историю с сервера")
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Secondary("Долго бывает только в первый раз: загруженное хранится на телефоне.")
                }
            }
        }
        if (matches != null && summary == null) {
            item {
                Panel {
                    Text("Нечего сравнивать", style = MaterialTheme.typography.titleMedium)
                    Secondary("За этот период нет часов, для которых есть и прогноз за ${leadTitle(state.lead)}, и факт.")
                }
            }
        }
        if (summary != null) item { Summary(summary, state.metric) }
        if (summary != null && points != null) {
            item {
                Panel {
                    Text(
                        state.metric.title + if (daily) ", средние за день" else "",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    ForecastVsActualChart(points, state.metric, daily, zone)
                }
            }
        }
        if (!byLead.isNullOrEmpty()) {
            item {
                Panel {
                    Text("Ошибка по дальности прогноза", style = MaterialTheme.typography.titleMedium)
                    Secondary("Насколько в среднем ошибался прогноз, сделанный заранее")
                    ErrorByLeadChart(byLead, state.metric)
                }
            }
        }
        items(byDay) { day -> DayDifferences(day, state.metric, now, zone) }
    }
}

@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column {
        Secondary(title)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) {
                FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
            }
        }
    }
}

@Composable
private fun Summary(stats: Stats, metric: Metric) = Panel {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Secondary("Средняя ошибка")
            Text(metric.format(stats.meanAbs), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Secondary("Ошибка до ${metric.format(metric.closeEnough)}")
            Text("${(stats.closeShare * 100).roundToInt()}%", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        }
    }
    val amount = metric.format(kotlin.math.abs(stats.bias))
    Text(
        when {
            number(stats.bias) == "0" -> "Прогноз не завышает и не занижает: в среднем ошибки гасят друг друга."
            stats.bias > 0 -> "В среднем прогноз завышает на $amount."
            else -> "В среднем прогноз занижает на $amount."
        },
    )
    if (metric == Metric.PRESSURE) {
        Secondary(
            "OpenWeather сообщает давление, приведённое к уровню моря, а Gismeteo, скорее всего, на высоте города. " +
                "Поэтому постоянный сдвиг здесь ещё не ошибка прогноза.",
        )
    }
    Secondary("Сравнений: ${stats.count}")
}

@Composable
private fun DayDifferences(matches: List<Match>, metric: Metric, now: Long, zone: ZoneId) = Panel {
    Text(dayTitle(matches.first().time, zone, now), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth()) {
        Secondary("Время", Modifier.width(56.dp))
        for (title in listOf("Прогноз", "Факт", "Разница")) HeaderCell(title, Modifier.weight(1f))
    }
    for (match in matches) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Secondary(time(match.time, zone), Modifier.width(56.dp))
                Cell(metric.format(match.forecast), Modifier.weight(1f))
                Cell(metric.format(match.actual), Modifier.weight(1f))
                Cell(metric.formatSigned(match.error), Modifier.weight(1f), FontWeight.SemiBold)
            }
            if (metric == Metric.TEMPERATURE && match.forecastCondition != null && match.actualCondition != null) {
                Text(
                    "${capitalized(match.forecastCondition)} → ${match.actualCondition.lowercase()}",
                    Modifier.padding(start = 56.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier) = Text(
    text, modifier, textAlign = TextAlign.End,
    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun Cell(text: String, modifier: Modifier, weight: FontWeight = FontWeight.Normal) =
    Text(text, modifier, textAlign = TextAlign.End, fontWeight = weight, style = MaterialTheme.typography.bodyMedium)
