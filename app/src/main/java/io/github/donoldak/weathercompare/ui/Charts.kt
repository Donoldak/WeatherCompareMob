package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.donoldak.weathercompare.domain.LEADS
import io.github.donoldak.weathercompare.domain.Match
import io.github.donoldak.weathercompare.domain.Metric
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Круглые деления оси, покрывающие [min; max]. */
fun axisTicks(min: Double, max: Double, wanted: Int = 4): List<Double> {
    val span = (max - min).coerceAtLeast(1.0)
    val rough = span / wanted
    val power = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { it * power >= rough - 1e-9 } * power
    val first = floor(min / step).toLong()
    val last = ceil(maxOf(max, min + span) / step).toLong()
    return (first..last).map { it * step }
}

@Composable
private fun LegendItem(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Secondary(text)
    }
}

/** Две линии на одной оси. Касание показывает значения ближайшей точки. */
@Composable
fun ForecastVsActualChart(
    points: List<Match>,
    metric: Metric,
    daily: Boolean,
    zone: ZoneId,
    modifier: Modifier = Modifier,
) {
    val colors = LocalChartColors.current
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val label = TextStyle(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.typography.labelSmall.fontSize)
    val measurer = rememberTextMeasurer()
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val ticks = remember(points) {
        axisTicks(points.minOf { minOf(it.forecast, it.actual) }, points.maxOf { maxOf(it.forecast, it.actual) })
    }
    // Если между точками пропуск, линия рвётся: дорисовывать отсутствующие данные нельзя.
    val maxGap = if (daily) 36 * 3600L else 4 * 3600L
    val start = points.first().time
    val span = (points.last().time - start).coerceAtLeast(1)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegendItem(colors.forecast, "Прогноз")
            LegendItem(colors.actual, "Факт")
        }
        val current = selected?.let(points::getOrNull)
        Text(
            if (current == null) {
                "Коснитесь графика, чтобы увидеть значения"
            } else {
                val date = shortDate(current.time, zone) + if (daily) "" else ", ${time(current.time, zone)}"
                "$date: прогноз ${metric.format(current.forecast)}, факт ${metric.format(current.actual)}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (current == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(200.dp)
                .semantics { contentDescription = "График прогноза и факта, ${metric.title.lowercase()}. Значения есть в списке ниже." }
                .pointerInput(points) {
                    val left = 36.dp.toPx()
                    val right = 8.dp.toPx()
                    fun pick(x: Float) {
                        val at = start + ((x - left) / (size.width - left - right)).coerceIn(0f, 1f).toDouble() * span
                        selected = points.indices.minByOrNull { abs(points[it].time - at) }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pick(down.position.x)
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // Вертикальную прокрутку страницы забирает список.
                            if (!change.pressed || change.isConsumed) break
                            val delta = change.positionChange()
                            if (abs(delta.x) > abs(delta.y)) {
                                change.consume()
                                pick(change.position.x)
                            }
                        }
                    }
                },
        ) {
            val left = 36.dp.toPx()
            val right = size.width - 8.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            fun x(t: Long) = if (points.size == 1) (left + right) / 2 else left + (right - left) * (t - start) / span
            fun y(v: Double) = bottom - (bottom - top) * ((v - ticks.first()) / (ticks.last() - ticks.first())).toFloat()

            for (tick in ticks) {
                drawLine(colors.grid, Offset(left, y(tick)), Offset(right, y(tick)), 1.dp.toPx())
                val text = measurer.measure(number(tick), label)
                drawText(text, topLeft = Offset(left - 6.dp.toPx() - text.size.width, y(tick) - text.size.height / 2f))
            }
            val marks = if (points.size < 3) listOf(points.first()) else listOf(0, points.size / 2, points.lastIndex).map(points::get)
            for (mark in marks) {
                val text = measurer.measure(shortDate(mark.time, zone), label)
                val at = (x(mark.time) - text.size.width / 2f).coerceIn(left, right - text.size.width)
                drawText(text, topLeft = Offset(at, bottom + 6.dp.toPx()))
            }

            fun series(color: Color, value: (Match) -> Double) {
                val path = Path()
                points.forEachIndexed { i, p ->
                    val broken = i == 0 || p.time - points[i - 1].time > maxGap
                    if (broken) path.moveTo(x(p.time), y(value(p))) else path.lineTo(x(p.time), y(value(p)))
                    val alone = broken && (i == points.lastIndex || points[i + 1].time - p.time > maxGap)
                    if (alone) drawCircle(color, 3.dp.toPx(), Offset(x(p.time), y(value(p))))
                }
                drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            series(colors.forecast) { it.forecast }
            series(colors.actual) { it.actual }

            if (current != null) {
                drawLine(colors.axis, Offset(x(current.time), top), Offset(x(current.time), bottom), 1.dp.toPx())
                for ((color, value) in listOf(colors.forecast to current.forecast, colors.actual to current.actual)) {
                    val at = Offset(x(current.time), y(value))
                    drawCircle(surface, 6.dp.toPx(), at)
                    drawCircle(color, 4.dp.toPx(), at)
                }
            }
        }
    }
}

/** Средняя ошибка в зависимости от того, за сколько был сделан прогноз. */
@Composable
fun ErrorByLeadChart(errors: Map<Int, Double>, metric: Metric, modifier: Modifier = Modifier) {
    val color = LocalChartColors.current.forecast
    val max = errors.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (lead in LEADS) {
            val value = errors[lead]
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Secondary("за ${leadTitle(lead)}", Modifier.width(76.dp))
                Box(Modifier.weight(1f)) {
                    if (value != null) {
                        Box(
                            Modifier
                                .fillMaxWidth((value / max).toFloat().coerceAtLeast(.01f))
                                .height(16.dp)
                                .background(color, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                        )
                    }
                }
                Text(
                    value?.let(metric::format) ?: "нет",
                    Modifier.width(64.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
