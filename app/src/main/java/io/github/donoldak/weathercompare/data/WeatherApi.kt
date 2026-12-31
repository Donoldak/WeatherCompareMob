package io.github.donoldak.weathercompare.data

import io.github.donoldak.weathercompare.domain.Actual
import io.github.donoldak.weathercompare.domain.ForecastPoint
import io.github.donoldak.weathercompare.domain.Reading
import io.github.donoldak.weathercompare.domain.Slot
import io.github.donoldak.weathercompare.domain.hpaToMm
import io.github.donoldak.weathercompare.domain.slotOf
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.zip.GZIPInputStream

@Serializable
data class SnapshotDto(
    @SerialName("captured_at_utc") val capturedAt: String,
    @SerialName("temperature_c") val temperature: Double? = null,
    @SerialName("feels_like_c") val feelsLike: Double? = null,
    val condition: String? = null,
    @SerialName("humidity_percent") val humidity: Double? = null,
    @SerialName("pressure_hpa") val pressureHpa: Double? = null,
    @SerialName("wind_speed_m_s") val wind: Double? = null,
)

@Serializable
data class ActualDto(
    @SerialName("captured_at_utc") val capturedAt: String? = null,
    @SerialName("temperature_c") val temperature: Double? = null,
    @SerialName("feels_like_c") val feelsLike: Double? = null,
    val condition: String? = null,
    @SerialName("humidity_percent") val humidity: Double? = null,
    @SerialName("pressure_mm") val pressureMm: Double? = null,
    @SerialName("wind_direction") val windDirection: String? = null,
    @SerialName("wind_speed_m_s") val wind: Double? = null,
)

@Serializable
data class WeatherHourDto(
    @SerialName("target_hour_utc") val targetHour: String,
    @SerialName("forecast_snapshots") val snapshots: List<SnapshotDto> = emptyList(),
    @SerialName("actual_weather") val actual: ActualDto? = null,
)

/** Сервер хранит и отдаёт время в UTC без указания зоны. */
internal fun parseUtc(value: String): Instant =
    LocalDateTime.parse(value.removeSuffix("Z")).toInstant(ZoneOffset.UTC)

internal fun formatUtc(value: Instant): String =
    DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(
        LocalDateTime.ofInstant(value.truncatedTo(ChronoUnit.SECONDS), ZoneOffset.UTC),
    )

fun WeatherHourDto.toSlot(): Slot {
    val forecasts = snapshots.map {
        ForecastPoint(
            capturedAt = parseUtc(it.capturedAt).epochSecond,
            reading = Reading(
                temperature = it.temperature,
                feelsLike = it.feelsLike,
                humidity = it.humidity,
                pressureMm = it.pressureHpa?.let(::hpaToMm),
                wind = it.wind,
                condition = it.condition,
            ),
        )
    }
    // Сервер всегда присылает объект actual_weather; пока факта нет, все его поля null.
    val measured = actual?.capturedAt?.let {
        Actual(
            capturedAt = parseUtc(it).epochSecond,
            windDirection = actual.windDirection,
            reading = Reading(
                temperature = actual.temperature,
                feelsLike = actual.feelsLike,
                humidity = actual.humidity,
                pressureMm = actual.pressureMm,
                wind = actual.wind,
                condition = actual.condition,
            ),
        )
    }
    return slotOf(parseUtc(targetHour).epochSecond, measured, forecasts)
}

/** Ошибка с текстом, который можно показать пользователю. */
class WeatherException(message: String, cause: Throwable? = null) : Exception(message, cause)

fun interface WeatherSource {
    /** Блокирующий вызов: выполнять вне главного потока. */
    fun fetch(from: Instant, to: Instant?): List<Slot>
}

data class ServerConfig(val baseUrl: String, val token: String) {
    val isComplete get() = baseUrl.isNotEmpty() && token.isNotEmpty()

    companion object {
        /** Приводит введённое вручную к рабочему виду; null, если адрес некорректен. */
        fun of(rawUrl: String, rawToken: String): ServerConfig? {
            var url = rawUrl.trim()
            if (url.isEmpty()) return null
            if (!url.contains("://")) url = "http://$url"
            url = url.trimEnd('/')
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host == null) return null
            val token = rawToken.trim().replace(Regex("^Bearer\\s+", RegexOption.IGNORE_CASE), "")
                .filterNot(Char::isWhitespace)
            return ServerConfig(url, token)
        }
    }
}

class WeatherApi(private val config: () -> ServerConfig) : WeatherSource {
    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(ExperimentalSerializationApi::class)
    override fun fetch(from: Instant, to: Instant?): List<Slot> {
        val cfg = config()
        val query = buildString {
            append("from=").append(encode(formatUtc(from)))
            if (to != null) append("&to=").append(encode(formatUtc(to)))
        }
        var connection: HttpURLConnection? = null
        try {
            connection = URL("${cfg.baseUrl}/weather?$query").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Authorization", "Bearer ${cfg.token}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Accept-Encoding", "gzip")
            when (val code = connection.responseCode) {
                200 -> Unit
                401 -> throw WeatherException("Сервер не принял токен. Проверьте его в настройках.")
                403 -> throw WeatherException("В токене нет права admin=true.")
                404 -> throw WeatherException("По этому адресу нет API погоды. Проверьте адрес сервера.")
                else -> throw WeatherException("Сервер ответил ошибкой $code.")
            }
            // Раз Accept-Encoding задан явно, Android не распаковывает ответ сам.
            val gzipped = connection.contentEncoding.equals("gzip", ignoreCase = true)
            val body = connection.inputStream.let { if (gzipped) GZIPInputStream(it) else it }
            return body.use { json.decodeFromStream<List<WeatherHourDto>>(it) }
                .map { it.toSlot() }
        } catch (e: IOException) {
            throw WeatherException("Нет связи с сервером. Проверьте интернет и адрес сервера.", e)
        } catch (e: SerializationException) {
            throw WeatherException("Сервер прислал ответ в неизвестном формате.", e)
        } catch (e: java.time.DateTimeException) {
            throw WeatherException("Сервер прислал ответ в неизвестном формате.", e)
        } catch (e: IllegalArgumentException) {
            throw WeatherException("Адрес сервера или токен записаны с ошибкой.", e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}
