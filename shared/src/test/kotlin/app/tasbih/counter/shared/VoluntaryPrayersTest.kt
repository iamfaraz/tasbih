package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Date

class VoluntaryPrayersTest {
    private val date = LocalDate.of(2026, 11, 5)
    private val day = calculatePrayerDay(24.8607, 67.0011, PrayerMethod.KARACHI, School.HANAFI, date)
    private val windows = day.voluntaryWindows().associateBy { it.prayer }

    private fun minutes(n: Int) = n * 60_000L

    @Test
    fun `karachi has all three every day`() {
        assertEquals(VoluntaryPrayer.entries, day.voluntaryWindows().map { it.prayer })
    }

    @Test
    fun `ishraq starts when the forbidden time after sunrise ends`() {
        val ishraq = windows.getValue(VoluntaryPrayer.ISHRAQ)

        assertEquals(day.forbiddenAfterSunrise.end, ishraq.start)
        assertEquals(day.sunrise.time + minutes(FORBIDDEN_AFTER_SUNRISE_MINUTES), ishraq.start.time)
        assertEquals(windows.getValue(VoluntaryPrayer.DUHA).start, ishraq.end)
    }

    @Test
    fun `duha starts a quarter of the way from sunrise to maghrib`() {
        val quarter = day.sunrise.time + (day.maghrib.time - day.sunrise.time) / 4
        val start = windows.getValue(VoluntaryPrayer.DUHA).start.time

        assertTrue(start <= quarter && quarter - start < minutes(1))
    }

    @Test
    fun `duha ends before zawal`() {
        val duha = windows.getValue(VoluntaryPrayer.DUHA)

        assertEquals(day.dhuhr.time - minutes(DUHA_ENDS_BEFORE_DHUHR_MINUTES), duha.end.time)
        assertTrue(duha.end.before(day.dhuhr))
    }

    @Test
    fun `awwabin runs from maghrib to isha`() {
        val awwabin = windows.getValue(VoluntaryPrayer.AWWABIN)

        assertEquals(day.maghrib, awwabin.start)
        assertEquals(day.isha, awwabin.end)
    }

    @Test
    fun `no voluntary prayer overlaps a forbidden time`() {
        day.voluntaryWindows().forEach { window ->
            day.forbiddenSlots.forEach { slot ->
                val overlaps = window.start.before(slot.end) && slot.start.before(window.end)
                assertFalse("${window.prayer} overlaps ${slot.kind}", overlaps)
            }
        }
    }

    @Test
    fun `duha never starts before ishraq on a short day`() {
        // Far north in midwinter, a quarter of the short day can come before Ishraq.
        val short = calculatePrayerDay(59.9, 10.75, PrayerMethod.MUSLIM_WORLD_LEAGUE, School.HANAFI, LocalDate.of(2026, 12, 21))
        val found = short.voluntaryWindows().associateBy { it.prayer }

        found[VoluntaryPrayer.DUHA]?.let { duha -> assertFalse(duha.start.before(short.forbiddenAfterSunrise.end)) }
        short.voluntaryWindows().forEach { assertTrue(it.prayer.name, it.start.before(it.end)) }
    }

    @Test
    fun `a window includes its start and stops at its end`() {
        val ishraq = windows.getValue(VoluntaryPrayer.ISHRAQ)

        assertTrue(ishraq.start in ishraq)
        assertFalse(ishraq.end in ishraq)
        assertFalse(Date(ishraq.start.time - 1) in ishraq)
    }

    @Test
    fun `the list is unchanged when voluntary prayers are hidden`() {
        assertEquals(day.entries, day.shownEntries(showVoluntary = false))
    }

    @Test
    fun `shown voluntary prayers slot in by time`() {
        val names = day.shownEntries(showVoluntary = true).map { it.first }

        assertEquals(
            listOf(
                R.string.prayer_fajr,
                R.string.prayer_sunrise,
                R.string.prayer_ishraq,
                R.string.prayer_duha,
                R.string.prayer_dhuhr,
                R.string.prayer_asr,
                R.string.prayer_maghrib,
                R.string.prayer_awwabin,
                R.string.prayer_isha,
                R.string.prayer_tahajjud,
            ),
            names,
        )
    }

    @Test
    fun `the setting is off by default`() {
        assertFalse(PrayerConfig().showVoluntary)
    }
}
