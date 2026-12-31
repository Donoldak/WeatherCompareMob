package io.github.donoldak.weathercompare

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithContentDescription
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.donoldak.weathercompare.data.CachedFeed
import io.github.donoldak.weathercompare.data.ServerConfig
import io.github.donoldak.weathercompare.domain.Actual
import io.github.donoldak.weathercompare.domain.ForecastPoint
import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.Reading
import io.github.donoldak.weathercompare.domain.Slot
import io.github.donoldak.weathercompare.domain.slotOf
import io.github.donoldak.weathercompare.ui.AccuracyScreen
import io.github.donoldak.weathercompare.ui.AccuracyState
import io.github.donoldak.weathercompare.ui.AppTheme
import io.github.donoldak.weathercompare.ui.NowScreen
import io.github.donoldak.weathercompare.ui.NowState
import io.github.donoldak.weathercompare.ui.SettingsScreen
import io.github.donoldak.weathercompare.ui.SettingsState
import io.github.donoldak.weathercompare.ui.Shell
import io.github.donoldak.weathercompare.ui.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import kotlin.math.sin
import kotlin.random.Random

/** Рисует экраны на вымышленных данных в app/build/screenshots. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w393dp-h852dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Europe/Minsk")
    private val now = Instant.parse("2026-12-20T12:20:00Z").epochSecond

    private fun slots(from: Int, to: Int): List<Slot> {
        val random = Random(7)
        val base = now - now % 10800
        return (from..to).filter { it !in -30..-24 }.map { i ->
            val target = base + i * 10800L
            val real = -4 + 5 * sin(i / 9.0) + 2 * sin(i * Math.PI / 4)
            val forecasts = (1..110).map { h ->
                ForecastPoint(
                    target - h * 3600L + 1200,
                    Reading(
                        real + 0.6 + random.nextDouble(-1.0, 1.0) * (1 + h / 24.0), real - 4, 85.0, 762.0, 4.3,
                        listOf("небольшой снег", "пасмурно", "облачно с прояснениями", "ясно", "небольшой дождь")[Math.floorMod(i, 5)],
                    ),
                )
            }.filter { it.capturedAt <= now }
            val actual = Actual(
                target + 1200, "ЮЗ",
                Reading(Math.round(real).toDouble(), Math.round(real - 5).toDouble(), 88.0, 748.0, 5.0, if (i % 2 == 0) "Пасмурно" else "Снег"),
            ).takeIf { target <= now }
            slotOf(target, actual, forecasts)
        }
    }

    private fun shoot(name: String, dark: Boolean = false, act: () -> Unit = {}, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark) { content() } }
        act()
        compose.onRoot().captureRoboImage(
            "build/screenshots/$name.png", RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Composable
    private fun Now(error: String? = null) = Shell("Погода сейчас", Tab.NOW, onSettings = {}) {
        NowScreen(NowState(feed = CachedFeed(now, slots(-16, 38)), error = error), now, zone) {}
    }

    @Composable
    private fun Accuracy(state: AccuracyState) = Shell("Точность прогноза", Tab.ACCURACY, onSettings = {}) {
        AccuracyScreen(state, now, zone, {}, {}, {}, {})
    }

    private fun touchChart() {
        compose.onNodeWithContentDescription("График прогноза", substring = true).performTouchInput { down(center); up() }
    }

    @Test fun now() = shoot("now") { Now() }
    @Test fun nowDark() = shoot("now-dark", dark = true) { Now("Нет связи с сервером. Проверьте интернет и адрес сервера.") }

    @Test
    @Config(qualifiers = "+h1700dp")
    fun accuracy() = shoot("accuracy", act = ::touchChart) { Accuracy(AccuracyState(slots = slots(-56, 0))) }

    @Test
    @Config(qualifiers = "+h1300dp")
    fun accuracyDark() = shoot("accuracy-dark", dark = true) {
        Accuracy(AccuracyState(days = 90, lead = 96, metric = Metric.PRESSURE, slots = slots(-720, 0)))
    }

    @Test fun accuracyLoading() = shoot("accuracy-loading") { Accuracy(AccuracyState(loading = true, progress = .4f)) }
    @Test fun accuracyEmpty() = shoot("accuracy-empty") { Accuracy(AccuracyState(slots = emptyList())) }

    @Test
    fun settings() = shoot("settings") {
        Shell("Подключение") {
            SettingsScreen(SettingsState(ServerConfig("http://10.0.0.1:8000", "secret"), error = "Нет связи с сервером.")) { _, _, _ -> }
        }
    }
}
