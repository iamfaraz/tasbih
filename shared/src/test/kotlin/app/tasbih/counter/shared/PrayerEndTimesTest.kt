package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Date

class PrayerEndTimesTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private val thursday = LocalDate.of(2026, 11, 5)
    private val friday = thursday.plusDays(1)

    private fun at(date: LocalDate, hour: Int, minute: Int): Date =
        Date.from(date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant())

    /** A made-up day with round times, so each end can be read off directly. */
    private fun dayOn(date: LocalDate, fajrMinute: Int = 30) = PrayerDay(
        date = date,
        fajr = at(date, 5, fajrMinute),
        sunrise = at(date, 6, 50),
        dhuhr = at(date, 12, 5),
        asr = at(date, 15, 40),
        maghrib = at(date, 17, 25),
        isha = at(date, 18, 50),
        tahajjud = at(date.plusDays(1), 2, 45),
    )

    private val day = dayOn(thursday)
    private val nextDay = dayOn(friday, fajrMinute = 31)

    @Test
    fun `fajr ends at sunrise`() {
        assertEquals(day.sunrise, Prayer.FAJR.end(day, nextDay))
    }

    @Test
    fun `dhuhr ends when asr starts`() {
        assertEquals(day.asr, Prayer.DHUHR.end(day, nextDay))
    }

    @Test
    fun `asr ends at maghrib`() {
        assertEquals(day.maghrib, Prayer.ASR.end(day, nextDay))
    }

    @Test
    fun `maghrib ends when isha starts`() {
        assertEquals(day.isha, Prayer.MAGHRIB.end(day, nextDay))
    }

    @Test
    fun `isha ends at the next day's fajr, not today's`() {
        assertEquals(nextDay.fajr, Prayer.ISHA.end(day, nextDay))
        assertEquals(at(friday, 5, 31), Prayer.ISHA.end(day, nextDay))
    }

    @Test
    fun `jummah ends when asr starts, like dhuhr`() {
        val fridayDay = dayOn(friday)
        assertEquals(fridayDay.asr, Prayer.DHUHR.end(fridayDay, dayOn(friday.plusDays(1))))
    }

    @Test
    fun `the end times cover all five prayers`() {
        val ends = prayerEndTimes(day, nextDay)
        assertEquals(Prayer.entries.toSet(), ends.keys)
        Prayer.entries.forEach { assertEquals(it.end(day, nextDay), ends.getValue(it)) }
    }

    @Test
    fun `every prayer ends after it starts`() {
        prayerEndTimes(day, nextDay).forEach { (prayer, end) ->
            assertTrue("$prayer ends before it starts", end.after(prayer.start(day)))
        }
    }

    @Test
    fun `asr's end includes the forbidden time before maghrib`() {
        val end = Prayer.ASR.end(day, nextDay)
        assertEquals(day.forbiddenBeforeMaghrib.end, end)
    }
}
