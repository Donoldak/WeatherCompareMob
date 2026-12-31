package io.github.donoldak.weathercompare

import io.github.donoldak.weathercompare.domain.Actual
import io.github.donoldak.weathercompare.domain.ForecastPoint
import io.github.donoldak.weathercompare.domain.Metric
import io.github.donoldak.weathercompare.domain.Reading
import io.github.donoldak.weathercompare.domain.dailyMeans
import io.github.donoldak.weathercompare.domain.pairs
import io.github.donoldak.weathercompare.domain.slotOf
import io.github.donoldak.weathercompare.domain.stats
import io.github.donoldak.weathercompare.ui.axisTicks
import io.github.donoldak.weathercompare.ui.number
import io.github.donoldak.weathercompare.ui.signed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ComparisonTest {
    private val target = 1_800_000_000L
    private fun forecast(hoursBefore: Double, temp: Double) =
        ForecastPoint(target - (hoursBefore * 3600).toLong(), Reading(temperature = temp))
    private fun actual(temp: Double?) = Actual(target, "С", Reading(temperature = temp))

    @Test
    fun `picks snapshot closest to each lead time`() {
        val slot = slotOf(target, null, listOf(forecast(25.4, 1.0), forecast(24.4, 2.0), forecast(23.4, 3.0), forecast(2.6, 4.0)))
        assertEquals(2.0, slot.byLead.getValue(24).reading.temperature!!, 0.0)
        assertEquals(4.0, slot.byLead.getValue(3).reading.temperature!!, 0.0)
        assertEquals(setOf(3, 24), slot.byLead.keys)
        assertEquals(4.0, slot.latest!!.reading.temperature!!, 0.0)
    }

    @Test
    fun `gap in snapshots is not replaced by a distant one`() {
        assertTrue(slotOf(target, null, listOf(forecast(30.0, 1.0))).byLead.isEmpty())
    }

    @Test
    fun `snapshot taken after the hour is not a forecast`() {
        assertNull(slotOf(target, null, listOf(forecast(-0.2, 1.0), forecast(0.0, 1.0))).latest)
    }

    @Test
    fun `stats keep sign and skip missing values`() {
        fun slot(f: Double, a: Double?) = slotOf(target, actual(a), listOf(forecast(24.0, f)))
        val matches = pairs(listOf(slot(5.0, 2.0), slot(1.0, 2.0), slot(9.0, null)), Metric.TEMPERATURE, 24)
        val stats = stats(matches, Metric.TEMPERATURE)!!
        assertEquals(2, stats.count)
        assertEquals(2.0, stats.meanAbs, 1e-9)
        assertEquals(1.0, stats.bias, 1e-9)
        assertEquals(0.5, stats.closeShare, 1e-9)
        assertEquals(1, dailyMeans(matches, ZoneOffset.UTC).size)
        assertNull(stats(emptyList(), Metric.TEMPERATURE))
    }

    @Test
    fun `numbers and axis`() {
        assertEquals("−1,5", number(-1.5))
        assertEquals("0", signed(-0.04))
        assertEquals("+3", signed(3.0))
        assertEquals(listOf(-5.0, 0.0, 5.0, 10.0), axisTicks(-3.0, 9.0, 3))
        val flat = axisTicks(5.0, 5.0)
        assertTrue(flat.first() <= 5.0 && flat.last() > flat.first())
    }
}
