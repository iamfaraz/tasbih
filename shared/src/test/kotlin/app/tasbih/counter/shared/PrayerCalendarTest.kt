package app.tasbih.counter.shared

import app.tasbih.counter.shared.ui.HijriDay
import app.tasbih.counter.shared.ui.hijriDayOf
import app.tasbih.counter.shared.ui.hijriRange
import app.tasbih.counter.shared.ui.hijriSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date

/** Builds days by hand, so these tests don't depend on the prayer time calculation. */
private val utc: ZoneId = ZoneOffset.UTC

private fun at(date: LocalDate, minutes: Int): Date =
    Date(date.atStartOfDay(utc).toInstant().toEpochMilli() + minutes * 60_000L)

/** A day whose times are all [shift] minutes later than a fixed base. */
private fun day(date: LocalDate, shift: Int = 0) = PrayerDay(
    date = date,
    fajr = at(date, 5 * 60 + shift),
    sunrise = at(date, 6 * 60 + 30 + shift),
    dhuhr = at(date, 12 * 60 + 15 + shift),
    asr = at(date, 15 * 60 + 40 + shift),
    maghrib = at(date, 17 * 60 + 50 + shift),
    isha = at(date, 19 * 60 + 10 + shift),
    tahajjud = at(date.plusDays(1), 2 * 60 + shift),
)

private val start: LocalDate = LocalDate.of(2027, 1, 1)

private fun days(count: Int, shiftOn: (Int) -> Int = { 0 }) =
    (0 until count).map { day(start.plusDays(it.toLong()), shiftOn(it)) }

class PrayerDaysTest {
    @Test
    fun `range includes both ends in order`() {
        val result = prayerDays(start, start.plusDays(30)) { day(it) }

        assertEquals(31, result.size)
        assertEquals(start, result.first().date)
        assertEquals(start.plusDays(30), result.last().date)
        assertEquals(result.map { it.date }.sorted(), result.map { it.date })
    }

    @Test
    fun `one day and an empty range`() {
        assertEquals(1, prayerDays(start, start) { day(it) }.size)
        assertTrue(prayerDays(start, start.minusDays(1)) { day(it) }.isEmpty())
    }

    @Test
    fun `no location gives no days`() {
        val config = PrayerConfig()

        assertNull(config.prayerDays(start, start.plusDays(3)))
        assertNull(config.yearDays(2027))
    }

    @Test
    fun `dates are kept inside the calendar`() {
        assertEquals(CALENDAR_FIRST_DAY, LocalDate.of(1850, 6, 1).inCalendar())
        assertEquals(CALENDAR_LAST_DAY, LocalDate.of(2300, 6, 1).inCalendar())
        assertEquals(start, start.inCalendar())
    }
}

class ClockMinutesTest {
    @Test
    fun `counts from midnight`() {
        assertEquals(330L, clockMinutes(at(start, 330), start, utc))
    }

    @Test
    fun `a time after midnight counts on past a day`() {
        assertEquals(24 * 60L + 20, clockMinutes(at(start.plusDays(1), 20), start, utc))
    }

    @Test
    fun `follows the clock across a daylight saving change`() {
        val london = ZoneId.of("Europe/London")
        // Clocks went forward at 1:00 on 28 March 2027, so 6:00 came five hours after midnight.
        val change = LocalDate.of(2027, 3, 28)
        val six = Date(change.atTime(6, 0).atZone(london).toInstant().toEpochMilli())

        assertEquals(360L, clockMinutes(six, change, london))
    }
}

class GroupSimilarDaysTest {
    @Test
    fun `identical days make one band`() {
        val bands = groupSimilarDays(days(30), 5, utc)

        assertEquals(1, bands.size)
        assertEquals(30, bands.single().size)
        assertTrue(bands.single().range(DailyTime.FAJR).isSingle)
    }

    @Test
    fun `a minute a day splits into runs that stay within the tolerance`() {
        val bands = groupSimilarDays(days(30) { it }, 5, utc)

        // Each run spans shifts 0 to 5, so it holds six days.
        assertEquals(listOf(6, 6, 6, 6, 6), bands.map { it.size })
        bands.forEach { band ->
            DailyTime.entries.forEach { assertEquals(5L, band.range(it).spreadMinutes) }
        }
    }

    @Test
    fun `bands cover every day once in order`() {
        val all = days(365) { (it * 0.7).toInt() }
        val bands = groupSimilarDays(all, 2, utc)

        assertEquals(all.map { it.date }, bands.flatMap { band -> band.days.map { it.date } })
        bands.zipWithNext().forEach { (a, b) -> assertEquals(a.last.plusDays(1), b.first) }
    }

    @Test
    fun `a wider tolerance makes fewer bands`() {
        val all = days(365) { (it * 0.7).toInt() }

        val counts = GROUPING_MINUTES.map { groupSimilarDays(all, it, utc).size }

        assertEquals(counts.sortedDescending(), counts)
        assertTrue(counts.first() > counts.last())
    }

    @Test
    fun `no tolerance groups only identical times`() {
        val bands = groupSimilarDays(days(6) { if (it < 3) 0 else 1 }, 0, utc)

        assertEquals(listOf(3, 3), bands.map { it.size })
    }

    @Test
    fun `a jump starts a new band`() {
        // Like a daylight saving change: every time moves an hour.
        val bands = groupSimilarDays(days(10) { if (it < 4) 0 else 60 }, 10, utc)

        assertEquals(listOf(4, 6), bands.map { it.size })
    }

    @Test
    fun `any one time drifting is enough to split`() {
        val all = (0 until 10).map { index ->
            val base = day(start.plusDays(index.toLong()))
            base.copy(asr = at(base.date, 15 * 60 + 40 + index))
        }

        val bands = groupSimilarDays(all, 3, utc)

        assertEquals(listOf(4, 4, 2), bands.map { it.size })
        assertTrue(bands.first().range(DailyTime.FAJR).isSingle)
    }

    @Test
    fun `range gives the earliest and latest time`() {
        val band = groupSimilarDays(days(4) { listOf(2, 0, 3, 1)[it] }, 5, utc).single()
        val fajr = band.range(DailyTime.FAJR)

        assertEquals(at(start.plusDays(1), 5 * 60), fajr.earliest)
        assertEquals(at(start.plusDays(2), 5 * 60 + 3), fajr.latest)
        assertEquals(3L, fajr.spreadMinutes)
        assertFalse(fajr.isSingle)
    }

    @Test
    fun `band knows its days`() {
        val band = groupSimilarDays(days(5), 5, utc).single()

        assertEquals(start, band.first)
        assertEquals(start.plusDays(4), band.last)
        assertTrue(start.plusDays(2) in band)
        assertFalse(start.plusDays(5) in band)
    }

    @Test
    fun `nothing in, nothing out`() {
        assertTrue(groupSimilarDays(emptyList(), 5, utc).isEmpty())
    }
}

class HijriLabelsTest {
    @Test
    fun `structured date follows umm al-qura`() {
        assertEquals(HijriDay(25, 5, 1448), hijriDayOf(LocalDate.of(2026, 11, 5), 0))
        assertEquals("25 Jumada al-Ula 1448", hijriDayOf(LocalDate.of(2026, 11, 5), 0).toString())
    }

    @Test
    fun `adjustment moves the structured date`() {
        assertEquals(HijriDay(29, 5, 1448), hijriDayOf(LocalDate.of(2026, 11, 11), -2))
        assertEquals(HijriDay(2, 6, 1448), hijriDayOf(LocalDate.of(2026, 11, 11), 1))
    }

    @Test
    fun `out of range has no hijri date`() {
        assertNull(hijriDayOf(LocalDate.of(1800, 1, 1), 0))
    }

    @Test
    fun `the whole calendar has hijri dates at any adjustment`() {
        listOf(-2, 0, 2).forEach { adjustment ->
            assertNotNull(hijriDayOf(CALENDAR_FIRST_DAY, adjustment))
            assertNotNull(hijriDayOf(CALENDAR_LAST_DAY, adjustment))
        }
    }

    @Test
    fun `span names the months a stretch falls in`() {
        // 11 to 20 November 2026 is 1 to 10 Jumada al-Akhirah 1448.
        assertEquals(
            "Jumada al-Akhirah 1448",
            hijriSpan(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 20), 0),
        )
        assertEquals(
            "Jumada al-Akhirah – Rajab 1448",
            hijriSpan(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 0),
        )
        assertEquals(
            "Dhu al-Hijjah 1447 – Muharram 1448",
            hijriSpan(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), 0),
        )
    }

    @Test
    fun `range writes each part once`() {
        val first = LocalDate.of(2026, 11, 11)

        assertEquals("1 Jumada al-Akhirah 1448", hijriRange(first, first, 0))
        assertEquals("1 – 10 Jumada al-Akhirah 1448", hijriRange(first, LocalDate.of(2026, 11, 20), 0))
        assertEquals(
            "21 Jumada al-Akhirah – 22 Rajab 1448",
            hijriRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), 0),
        )
        assertEquals(
            "15 Dhu al-Hijjah 1447 – 15 Muharram 1448",
            hijriRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), 0),
        )
    }

    @Test
    fun `span and range are empty outside the calendar`() {
        assertNull(hijriSpan(LocalDate.of(1800, 1, 1), LocalDate.of(1800, 1, 31), 0))
        assertNull(hijriRange(LocalDate.of(1800, 1, 1), LocalDate.of(1800, 1, 31), 0))
    }
}
