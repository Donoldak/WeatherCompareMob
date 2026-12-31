package io.github.donoldak.weathercompare.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Цвета графиков. Пара «прогноз/факт» различима при нарушениях цветового зрения. */
data class ChartColors(val forecast: Color, val actual: Color, val grid: Color, val axis: Color)

val LocalChartColors = staticCompositionLocalOf<ChartColors> { error("Нет темы") }

private val LightCharts = ChartColors(Color(0xFF257DE0), Color(0xFFF47230), Color(0xFFE7E7E7), Color(0xFFC2C2C2))
private val DarkCharts = ChartColors(Color(0xFF338CED), Color(0xFFE76624), Color(0xFF303030), Color(0xFF474747))

private val Light = lightColorScheme(
    primary = Color(0xFF1B64BE),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFCCE3FD),
    onSecondaryContainer = Color(0xFF0E3D7E),
    background = Color(0xFFF9F9F9),
    onBackground = Color(0xFF191919),
    surface = Color(0xFFF9F9F9),
    onSurface = Color(0xFF191919),
    onSurfaceVariant = Color(0xFF666666),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    outline = Color(0xFFC2C2C2),
    outlineVariant = Color(0xFFE7E7E7),
    errorContainer = Color(0xFFFFE5E3),
    onErrorContainer = Color(0xFF7A1614),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF84B9F3),
    onPrimary = Color(0xFF0B2A55),
    secondaryContainer = Color(0xFF0F4A96),
    onSecondaryContainer = Color(0xFFE3F0FE),
    background = Color(0xFF0B0B0B),
    onBackground = Color(0xFFEFEFEF),
    surface = Color(0xFF0B0B0B),
    onSurface = Color(0xFFEFEFEF),
    onSurfaceVariant = Color(0xFF9C9C9C),
    surfaceContainer = Color(0xFF191919),
    surfaceContainerHigh = Color(0xFF191919),
    outline = Color(0xFF474747),
    outlineVariant = Color(0xFF303030),
    errorContainer = Color(0xFF4A1514),
    onErrorContainer = Color(0xFFFFD9D6),
)

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartColors provides if (dark) DarkCharts else LightCharts) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
