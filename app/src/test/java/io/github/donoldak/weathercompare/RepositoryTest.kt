package io.github.donoldak.weathercompare

import io.github.donoldak.weathercompare.data.ServerConfig
import io.github.donoldak.weathercompare.data.WeatherException
import io.github.donoldak.weathercompare.data.WeatherRepository
import io.github.donoldak.weathercompare.data.WeatherSource
import io.github.donoldak.weathercompare.domain.Slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class RepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val start = Instant.parse("2026-12-01T01:00:00Z")
    private val step = 3 * 3600L
    private val calls = mutableListOf<LongRange>()
    private var failAfter = Int.MAX_VALUE

    private val source = WeatherSource { from, to ->
        if (calls.size >= failAfter) throw WeatherException("нет связи")
        val range = from.epochSecond..to!!.epochSecond
        calls += range
        range.filter { it % step == 0L }.map { Slot(it) }
    }

    private fun repository(now: Instant) = WeatherRepository(source, folder.root, Clock.fixed(now, ZoneOffset.UTC))
    private fun expected(now: Instant, days: Long) =
        (now.minus(Duration.ofDays(days)).epochSecond..now.minusSeconds(4 * 3600).epochSecond).filter { it % step == 0L }

    @Test
    fun `loads only what is missing`() = runTest {
        assertEquals(expected(start, 7), repository(start).loadHistory(7).map { it.target })
        calls.clear()

        val later = start.plus(Duration.ofDays(1))
        assertEquals(expected(later, 7), repository(later).loadHistory(7).map { it.target })
        assertEquals(24 * 3600L, calls.sumOf { it.last - it.first })
        calls.clear()

        val progress = mutableListOf<Float>()
        assertEquals(expected(later, 30), repository(later).loadHistory(30, progress::add).map { it.target })
        assertTrue(calls.all { it.last - it.first <= 7 * 24 * 3600 })
        assertEquals(1f, progress.last(), 1e-4f)
        calls.clear()

        repository(later).loadHistory(30)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun `interrupted download continues where it stopped`() = runTest {
        failAfter = 2
        assertTrue(runCatching { repository(start).loadHistory(30) }.exceptionOrNull() is WeatherException)
        failAfter = Int.MAX_VALUE
        calls.clear()
        assertEquals(expected(start, 30), repository(start).loadHistory(30).map { it.target })
        assertTrue(calls.sumOf { it.last - it.first } < 20 * 24 * 3600)
    }

    @Test
    fun `corrupted cache is ignored`() = runTest {
        folder.newFile("history.json").writeText("{oops")
        folder.newFile("feed.json").writeText("")
        assertNull(repository(start).cachedFeed())
        assertEquals(expected(start, 7).size, repository(start).loadHistory(7).size)
    }

    @Test
    fun `server address is normalized`() {
        assertEquals(ServerConfig("http://10.0.0.1:8000", "a.b.c"), ServerConfig.of(" 10.0.0.1:8000/ ", "Bearer a.b.c\n"))
        assertEquals("https://example.com", ServerConfig.of("https://example.com", "")!!.baseUrl)
        for (bad in listOf("", "ftp://x", "http://", "два слова")) assertNull(bad, ServerConfig.of(bad, "t"))
    }
}
