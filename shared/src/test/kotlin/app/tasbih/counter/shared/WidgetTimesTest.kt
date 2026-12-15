package app.tasbih.counter.shared

import app.tasbih.counter.shared.ui.HijriDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Date

/** Times are set by hand, close to a December day in Mailsi, as in [NextStepTest]. */
class WidgetTimesTest {
    private val today = LocalDate.of(2026, 12, 15) // a Tuesday
    private val yesterday = dayOn(today.minusDays(1))
    private val day = dayOn(today)
    private val tomorrow = dayOn(today.plusDays(1))
    private val days = listOf(yesterday, day, tomorrow)

    private fun at(date: LocalDate, hour: Int, minute: Int): Date =
        Date.from(date.atTime(LocalTime.of(hour, minute)).toInstant(ZoneOffset.UTC))

    private fun at(hour: Int, minute: Int) = at(today, hour, minute)

    private fun dayOn(date: LocalDate) = PrayerDay(
        date = date,
        fajr = at(date, 5, 34),
        sunrise = at(date, 6, 59),
        dhuhr = at(date, 12, 7),
        asr = at(date, 15, 36),
        maghrib = at(date, 17, 13),
        isha = at(date, 18, 39),
        tahajjud = at(date.plusDays(1), 1, 55),
    )

    @Test
    fun `in the morning the agenda runs Ishraq, Duha, Awwabin, then tonight's Tahajjud`() {
        val agenda = voluntaryAgenda(days, at(7, 0))
        assertEquals(
            listOf(VoluntaryPrayer.ISHRAQ, VoluntaryPrayer.DUHA, VoluntaryPrayer.AWWABIN, null),
            agenda.map { it.prayer },
        )
        val tahajjud = agenda.last()
        assertTrue(tahajjud.isTahajjud)
        assertEquals(R.string.prayer_tahajjud, tahajjud.nameRes)
        assertEquals(at(today.plusDays(1), 1, 55), tahajjud.start)
        assertEquals(at(today.plusDays(1), 5, 34), tahajjud.end)
        assertEquals(listOf(false, false, true, true), agenda.map { it.isNight })
    }

    @Test
    fun `before Fajr last night's Tahajjud is running and comes first`() {
        val agenda = voluntaryAgenda(days, at(3, 0))
        val first = agenda.first()
        assertTrue(first.isTahajjud)
        assertTrue(first.isRunning(at(3, 0)))
        assertEquals(at(5, 34), first.end)
        assertEquals(4, agenda.size)
    }

    @Test
    fun `after Isha the agenda reaches tomorrow's Ishraq and Duha`() {
        val agenda = voluntaryAgenda(days, at(20, 0))
        assertEquals(listOf(null, VoluntaryPrayer.ISHRAQ, VoluntaryPrayer.DUHA, VoluntaryPrayer.AWWABIN), agenda.map { it.prayer })
        assertEquals(at(today.plusDays(1), 7, 19), agenda[1].start)
    }

    @Test
    fun `a running voluntary prayer stays on the agenda until it ends`() {
        val agenda = voluntaryAgenda(days, at(17, 30))
        val awwabin = agenda.first()
        assertEquals(VoluntaryPrayer.AWWABIN, awwabin.prayer)
        assertTrue(awwabin.isRunning(at(17, 30)))
    }

    @Test
    fun `the moon follows the Hijri day`() {
        assertEquals(MoonPhase.WAXING_CRESCENT, moonPhaseOn(1))
        assertEquals(MoonPhase.FIRST_QUARTER, moonPhaseOn(7))
        assertEquals(MoonPhase.FULL, moonPhaseOn(14))
        assertEquals(MoonPhase.LAST_QUARTER, moonPhaseOn(22))
        assertEquals(MoonPhase.WANING_CRESCENT, moonPhaseOn(29))
        assertEquals(MoonPhase.WANING_CRESCENT, moonPhaseOn(30))
        assertTrue(moonLitOn(1) < 0.02)
        assertTrue(moonLitOn(15) > 0.99)
        assertEquals(0.5, moonLitOn(8), 0.05)
        assertTrue(moonWaxingOn(10))
        assertFalse(moonWaxingOn(20))
    }

    @Test
    fun `the white days are the 13th to the 15th`() {
        assertEquals(12, daysUntilWhiteDays(1))
        assertEquals(1, daysUntilWhiteDays(12))
        assertEquals(0, daysUntilWhiteDays(13))
        assertEquals(0, daysUntilWhiteDays(15))
        assertNull(daysUntilWhiteDays(16))
    }

    @Test
    fun `month lengths come from Umm al-Qura`() {
        val length = hijriMonthLength(today, 0)!!
        assertTrue(length == 29 || length == 30)
        assertNull(hijriMonthLength(LocalDate.of(1800, 1, 1), 0))
        val month = MoonMonth(HijriDay(15, 6, 1448), 30)
        assertEquals(0.5f, month.progress, 0.0001f)
        assertEquals(MoonPhase.FULL, month.phase)
        assertEquals(0, month.daysToWhiteDays)
    }

    @Test
    fun `the timeline runs from half an hour before Fajr to half an hour after Isha`() {
        val line = dayTimeline(day, at(12, 0), showVoluntary = false)
        assertEquals(at(5, 4), line.start)
        assertEquals(at(19, 9), line.end)
        assertEquals(Prayer.entries, line.ticks.map { it.prayer })
        val length = (19 * 60 + 9) - (5 * 60 + 4)
        assertEquals(30f / length, line.ticks.first().at, 0.0001f)
        assertEquals((length - 30f) / length, line.ticks.last().at, 0.0001f)
        assertEquals((12 * 60 - (5 * 60 + 4)).toFloat() / length, line.now!!, 0.0001f)
        assertEquals(listOf(TimelineKind.FORBIDDEN, TimelineKind.FORBIDDEN), line.spans.map { it.kind })
    }

    @Test
    fun `the timeline shows the daytime voluntary prayers when they're on, and no now at night`() {
        val line = dayTimeline(day, at(22, 0), showVoluntary = true)
        assertNull(line.now)
        assertEquals(2, line.spans.count { it.kind == TimelineKind.VOLUNTARY })
        val ishraq = line.spans.first { it.kind == TimelineKind.VOLUNTARY }
        val forbidden = line.spans.first { it.kind == TimelineKind.FORBIDDEN }
        assertEquals(forbidden.to, ishraq.from, 0.0001f)
    }
}
