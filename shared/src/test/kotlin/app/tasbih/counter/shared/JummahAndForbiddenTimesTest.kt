package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date

class JummahNameTest {
    private val thursday = LocalDate.of(2026, 11, 5)
    private val friday = LocalDate.of(2026, 11, 6)
    private val karachi = ZoneId.of("Asia/Karachi")

    private fun dayOf(date: LocalDate) =
        calculatePrayerDay(24.8607, 67.0011, PrayerMethod.KARACHI, School.HANAFI, date)

    @Test
    fun `dhuhr reads as jummah on friday`() {
        assertEquals(R.string.prayer_jummah, Prayer.DHUHR.nameResOn(friday))
    }

    @Test
    fun `dhuhr keeps its name on other days`() {
        (0L..6L).map { friday.plusDays(it) }.filter { it != friday }.forEach { day ->
            assertEquals(R.string.prayer_dhuhr, Prayer.DHUHR.nameResOn(day))
        }
    }

    @Test
    fun `other prayers keep their names on friday`() {
        Prayer.entries.filter { it != Prayer.DHUHR }.forEach { prayer ->
            assertEquals(prayer.nameRes, prayer.nameResOn(friday))
        }
    }

    @Test
    fun `the name follows the local date of the prayer`() {
        // Half past midnight on Friday in Karachi is still Thursday evening in UTC.
        val start = Date.from(ZonedDateTime.of(2026, 11, 6, 0, 30, 0, 0, karachi).toInstant())

        assertEquals(R.string.prayer_jummah, Prayer.DHUHR.nameResAt(start, karachi))
        assertEquals(R.string.prayer_dhuhr, Prayer.DHUHR.nameResAt(start, ZoneId.of("UTC")))
    }

    @Test
    fun `the day's list names jummah on friday and dhuhr otherwise`() {
        val fridayNames = dayOf(friday).entries.map { it.first }
        val thursdayNames = dayOf(thursday).entries.map { it.first }

        assertTrue(R.string.prayer_jummah in fridayNames)
        assertFalse(R.string.prayer_dhuhr in fridayNames)
        assertTrue(R.string.prayer_dhuhr in thursdayNames)
        assertFalse(R.string.prayer_jummah in thursdayNames)
    }

    @Test
    fun `jummah keeps dhuhr's time`() {
        val day = dayOf(friday)
        val jummah = day.entries.single { it.first == R.string.prayer_jummah }

        assertEquals(day.dhuhr, jummah.second)
    }
}

class ForbiddenTimesTest {
    private val date = LocalDate.of(2026, 11, 5)
    private val config = PrayerConfig(latitude = 24.8607, longitude = 67.0011)
    private val day = calculatePrayerDay(24.8607, 67.0011, config.method, config.school, date)

    private fun minutes(n: Long) = n * 60_000

    @Test
    fun `the morning slot runs from sunrise for the set length`() {
        val slot = day.forbiddenAfterSunrise

        assertEquals(ForbiddenTime.AFTER_SUNRISE, slot.kind)
        assertEquals(day.sunrise, slot.start)
        assertEquals(day.sunrise.time + minutes(FORBIDDEN_AFTER_SUNRISE_MINUTES.toLong()), slot.end.time)
    }

    @Test
    fun `the evening slot runs for the set length up to maghrib`() {
        val slot = day.forbiddenBeforeMaghrib

        assertEquals(ForbiddenTime.BEFORE_MAGHRIB, slot.kind)
        assertEquals(day.maghrib.time - minutes(FORBIDDEN_BEFORE_MAGHRIB_MINUTES.toLong()), slot.start.time)
        assertEquals(day.maghrib, slot.end)
    }

    @Test
    fun `the slots sit after fajr and inside asr`() {
        assertTrue(day.forbiddenAfterSunrise.end.before(day.dhuhr))
        assertTrue(day.forbiddenBeforeMaghrib.start.after(day.asr))
    }

    @Test
    fun `a slot includes its start and stops at its end`() {
        val slot = day.forbiddenAfterSunrise

        assertTrue(slot.start in slot)
        assertTrue(Date(slot.end.time - 1) in slot)
        assertFalse(slot.end in slot)
        assertFalse(Date(slot.start.time - 1) in slot)
    }

    @Test
    fun `finds the slot a time falls in`() {
        assertEquals(day.forbiddenAfterSunrise, day.forbiddenSlotAt(Date(day.sunrise.time + minutes(5))))
        assertEquals(day.forbiddenBeforeMaghrib, day.forbiddenSlotAt(Date(day.maghrib.time - minutes(5))))
        assertNull(day.forbiddenSlotAt(day.dhuhr))
        assertNull(day.forbiddenSlotAt(day.maghrib))
        assertNull(day.forbiddenSlotAt(day.fajr))
    }

    @Test
    fun `no prayer starts inside a forbidden slot`() {
        Prayer.entries.forEach { prayer ->
            assertNull(prayer.name, day.forbiddenSlotAt(prayer.start(day)))
        }
    }

    @Test
    fun `the default asr reminder comes before the evening slot`() {
        val event = nextPrayerEvent(config, Date(day.asr.time + minutes(1)), date) { _, _ -> false }!!

        assertEquals(Prayer.ASR, event.prayer)
        assertTrue(event.isReminder)
        assertTrue(event.time.before(day.forbiddenBeforeMaghrib.start))
    }

    @Test
    fun `the forbidden slots leave asr's time and countdown alone`() {
        val inSlot = Date(day.maghrib.time - minutes(5))
        val window = currentPrayerWindow(config, inSlot, date)!!

        assertEquals(Prayer.ASR, window.prayer)
        assertTrue(window.active)
        assertEquals(day.maghrib, window.end)
    }
}
