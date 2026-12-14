package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The calendar with real calculated times, for Karachi, which has no daylight saving. */
class PrayerCalendarYearTest {
    private val config = PrayerConfig(latitude = 24.8607, longitude = 67.0011)
    private val karachi = ZoneId.of("Asia/Karachi")

    @Test
    fun `month and year have every day`() {
        assertEquals(29, config.monthDays(YearMonth.of(2028, 2))!!.size)
        assertEquals(31, config.monthDays(YearMonth.of(2027, 12))!!.size)
        assertEquals(365, config.yearDays(2027)!!.size)
        assertEquals(366, config.yearDays(2028)!!.size)
    }

    @Test
    fun `days match the single day calculation`() {
        val date = LocalDate.of(2027, 3, 14)
        val fromMonth = config.monthDays(YearMonth.from(date))!!.single { it.date == date }

        assertEquals(config.today(date), fromMonth)
    }

    @Test
    fun `a year falls into a few dozen stretches that keep their promise`() {
        val days = config.yearDays(2027)!!
        val bands = groupSimilarDays(days, DEFAULT_GROUPING_MINUTES, karachi)

        assertTrue("got ${bands.size}", bands.size in 10..150)
        assertEquals(days.size, bands.sumOf { it.size })
        bands.forEach { band ->
            DailyTime.entries.forEach { time ->
                assertTrue(band.range(time).spreadMinutes <= DEFAULT_GROUPING_MINUTES)
            }
        }
    }

    @Test
    fun `a wider tolerance groups more days together`() {
        val days = config.yearDays(2027)!!
        val counts = GROUPING_MINUTES.map { groupSimilarDays(days, it, karachi).size }

        assertTrue(counts.zipWithNext().all { (a, b) -> a > b })
    }
}
