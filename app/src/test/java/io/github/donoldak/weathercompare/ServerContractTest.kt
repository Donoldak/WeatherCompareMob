package io.github.donoldak.weathercompare

import io.github.donoldak.weathercompare.data.ServerConfig
import io.github.donoldak.weathercompare.data.WeatherApi
import io.github.donoldak.weathercompare.data.WeatherException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Проверка на запущенном сервере. Включается переменными WEATHER_TEST_URL и WEATHER_TEST_TOKEN. */
class ServerContractTest {
    private val url = System.getenv("WEATHER_TEST_URL").orEmpty()
    private val token = System.getenv("WEATHER_TEST_TOKEN").orEmpty()

    @Test
    fun `reads data from a real server`() {
        assumeTrue(url.isNotEmpty())
        val now = Instant.now()
        val api = WeatherApi { ServerConfig.of(url, token)!! }

        val feed = api.fetch(now.minus(Duration.ofHours(48)), null)
        assertTrue(feed.any { it.actual?.reading?.temperature != null })
        assertTrue(feed.any { it.target > now.epochSecond && it.actual == null && it.latest != null })

        val week = api.fetch(now.minus(Duration.ofDays(7)), now)
        assertTrue(week.all { it.target in now.minus(Duration.ofDays(7)).epochSecond..now.epochSecond })
        assertNotNull(week.last().byLead[24])
    }

    @Test
    fun `bad token is reported`() {
        assumeTrue(url.isNotEmpty())
        val api = WeatherApi { ServerConfig.of(url, "wrong")!! }
        val error = assertThrows(WeatherException::class.java) { api.fetch(Instant.now(), Instant.now()) }
        assertEquals("Сервер не принял токен. Проверьте его в настройках.", error.message)
    }
}
