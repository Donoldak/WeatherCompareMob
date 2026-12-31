package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun Notice(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(16.dp))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (action == null) 12.dp else 0.dp),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun Secondary(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

enum class Sky { CLEAR, PARTLY, CLOUDY, RAIN, SNOW, STORM, FOG }

/** Разбирает описания и OpenWeather («небольшой дождь»), и Gismeteo («Пасмурно»). */
fun skyOf(condition: String?): Sky? {
    val text = condition?.lowercase() ?: return null
    return when {
        "гроз" in text -> Sky.STORM
        "снег" in text || "снеж" in text -> Sky.SNOW
        "дожд" in text || "ливень" in text || "морос" in text -> Sky.RAIN
        "туман" in text || "дымка" in text || "мгла" in text -> Sky.FOG
        "малооблачно" in text || "небольшая облачность" in text || "переменная" in text -> Sky.PARTLY
        "ясно" in text -> Sky.CLEAR
        "облачн" in text || "пасмурно" in text -> Sky.CLOUDY
        else -> null
    }
}

@Composable
fun SkyIcon(condition: String?, modifier: Modifier = Modifier) {
    val sky = skyOf(condition)
    val cloud = MaterialTheme.colorScheme.onSurfaceVariant
    val sun = Color(0xFFF2A600)
    val water = LocalChartColors.current.forecast
    Canvas(modifier) {
        when (sky) {
            null -> Unit
            Sky.CLEAR -> sun(sun, Offset(size.width / 2, size.height / 2), size.width * .22f)
            Sky.PARTLY -> {
                sun(sun, Offset(size.width * .62f, size.height * .36f), size.width * .17f)
                cloud(cloud, top = .2f)
            }
            Sky.CLOUDY -> cloud(cloud, top = .1f)
            Sky.RAIN -> {
                cloud(cloud, top = 0f)
                for (x in listOf(.32f, .5f, .68f)) line(water, x, .74f, x - .07f, .92f)
            }
            Sky.SNOW -> {
                cloud(cloud, top = 0f)
                for ((x, y) in listOf(.3f to .78f, .5f to .9f, .7f to .78f)) {
                    drawCircle(water, size.width * .05f, Offset(size.width * x, size.height * y))
                }
            }
            Sky.STORM -> {
                cloud(cloud, top = 0f)
                line(sun, .55f, .68f, .44f, .82f)
                line(sun, .44f, .82f, .56f, .82f)
                line(sun, .56f, .82f, .46f, .97f)
            }
            Sky.FOG -> for ((i, y) in listOf(.3f, .5f, .7f).withIndex()) {
                line(cloud, if (i == 1) .12f else .22f, y, if (i == 1) .78f else .88f, y)
            }
        }
    }
}

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(
    color,
    Offset(size.width * x1, size.height * y1),
    Offset(size.width * x2, size.height * y2),
    strokeWidth = size.width * .075f,
    cap = StrokeCap.Round,
)

private fun DrawScope.sun(color: Color, center: Offset, radius: Float) {
    drawCircle(color, radius, center)
    for (i in 0 until 8) {
        val angle = i * PI / 4
        val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        drawLine(
            color, center + direction * (radius * 1.4f), center + direction * (radius * 1.85f),
            strokeWidth = radius * .3f, cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.cloud(color: Color, top: Float) {
    val w = size.width
    val h = size.height
    val dy = h * top
    val path = Path().apply {
        addOval(androidx.compose.ui.geometry.Rect(Offset(w * .1f, dy + h * .3f), Size(w * .34f, h * .34f)))
        addOval(androidx.compose.ui.geometry.Rect(Offset(w * .28f, dy + h * .12f), Size(w * .42f, h * .42f)))
        addOval(androidx.compose.ui.geometry.Rect(Offset(w * .56f, dy + h * .28f), Size(w * .36f, h * .36f)))
        addRect(androidx.compose.ui.geometry.Rect(Offset(w * .27f, dy + h * .4f), Size(w * .47f, h * .24f)))
    }
    drawPath(path, color)
}
