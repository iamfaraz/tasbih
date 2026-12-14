package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Date

class WidgetLinesTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 14)

    private fun at(hour: Int, minute: Int, on: LocalDate = date): Date =
        Date.from(on.atTime(LocalTime.of(hour, minute)).toInstant(zone))

    private fun dayOn(on: LocalDate) = PrayerDay(
        date = on,
        fajr = at(5, 52, on),
        sunrise = at(7, 10, on),
        dhuhr = at(12, 13, on),
        asr = at(15, 22, on),
        maghrib = at(17, 11, on),
        isha = at(18, 36, on),
        tahajjud = at(2, 30, on.plusDays(1)),
    )

    private val day = dayOn(date)
    private val nextDay = dayOn(date.plusDays(1))

    private fun states(vararg totals: Pair<Tasbih, Long>): Map<Tasbih, TasbihState> =
        Tasbih.entries.associateWith { tasbih ->
            val total = totals.toMap()[tasbih] ?: 0L
            TasbihState(counts = if (total > 0) mapOf("phone" to total) else emptyMap())
        }

    @Test
    fun `the round starts at 1 and a finished round stays on it`() {
        val settings = Settings().useSingle(Tasbih.ASTAGHFIRULLAH)
        assertEquals(1L, counterSnapshot(states(), settings).round)
        assertEquals(1L, counterSnapshot(states(Tasbih.ASTAGHFIRULLAH to 33), settings).round)
        assertEquals(2L, counterSnapshot(states(Tasbih.ASTAGHFIRULLAH to 34), settings).round)
        assertEquals(2L, counterSnapshot(states(Tasbih.ASTAGHFIRULLAH to 56), settings).round)
    }

    @Test
    fun `the sequence adds up the three phrases out of 100`() {
        val settings = Settings().sequenceFrom(Tasbih.ALHAMDULILLAH)
        val snapshot = sequenceSnapshot(states(Tasbih.SUBHAN_ALLAH to 33, Tasbih.ALHAMDULILLAH to 21), settings)
        assertEquals(listOf(Tasbih.SUBHAN_ALLAH, Tasbih.ALHAMDULILLAH, Tasbih.ALLAHU_AKBAR), snapshot.phrases.map { it.tasbih })
        assertEquals(listOf(33L, 33L, 34L), snapshot.phrases.map { it.target })
        assertEquals(54L, snapshot.counted)
        assertEquals(100L, snapshot.target)
        assertEquals(Tasbih.ALHAMDULILLAH, snapshot.current)
        assertEquals(0.54f, snapshot.progress, 0.0001f)
    }

    @Test
    fun `a phrase counted past its target shows as full`() {
        val snapshot = sequenceSnapshot(states(Tasbih.SUBHAN_ALLAH to 40), Settings().useSequence())
        assertEquals(33L, snapshot.phrases.first().count)
        assertEquals(33L, snapshot.counted)
    }

    @Test
    fun `no phrase is current while a single dhikr is counted`() {
        val snapshot = sequenceSnapshot(states(), Settings().useSingle(Tasbih.SALAWAT))
        assertNull(snapshot.current)
    }

    @Test
    fun `tapping a phrase counts the sequence from it, and other dhikr are ignored`() {
        val single = Settings().useSingle(Tasbih.SALAWAT)
        val moved = single.sequenceFrom(Tasbih.ALLAHU_AKBAR)
        assertTrue(moved.afterPrayerMode)
        assertEquals(Tasbih.ALLAHU_AKBAR, moved.selected)
        assertEquals(single, single.sequenceFrom(Tasbih.LA_HAWLA))
    }

    @Test
    fun `the whole day runs in time order with sunrise, forbidden times and voluntary prayers`() {
        val lines = dayLines(day, nextDay, at(9, 0), showVoluntary = true) { false }
        val kinds = lines.map {
            when (it) {
                is DayLine.Obligatory -> it.slot.prayer.name
                is DayLine.Sunrise -> "SUNRISE"
                is DayLine.Forbidden -> "FORBIDDEN_${it.slot.kind}"
                is DayLine.Voluntary -> it.window.prayer.name
            }
        }
        assertEquals(
            listOf(
                "FAJR", "SUNRISE", "FORBIDDEN_AFTER_SUNRISE", "ISHRAQ", "DUHA", "DHUHR", "ASR",
                "FORBIDDEN_BEFORE_MAGHRIB", "MAGHRIB", "AWWABIN", "ISHA",
            ),
            kinds,
        )
    }

    @Test
    fun `voluntary prayers stay out when they're turned off`() {
        val lines = dayLines(day, nextDay, at(9, 0), showVoluntary = false) { false }
        assertTrue(lines.none { it is DayLine.Voluntary })
        assertEquals(8, lines.size)
    }

    @Test
    fun `only the next prayer carries a countdown`() {
        val lines = dayLines(day, nextDay, at(11, 1), showVoluntary = false) { false }.filterIsInstance<DayLine.Obligatory>()
        val counting = lines.filter { it.nextStartsIn != null }
        assertEquals(listOf(Prayer.DHUHR), counting.map { it.slot.prayer })
        assertEquals(72 * 60_000L, counting.single().nextStartsIn)
    }

    @Test
    fun `nothing counts down once Isha has started`() {
        val lines = dayLines(day, nextDay, at(20, 0), showVoluntary = false) { false }.filterIsInstance<DayLine.Obligatory>()
        assertTrue(lines.all { it.nextStartsIn == null })
    }

    @Test
    fun `the forbidden time and the voluntary prayer under way are marked as now`() {
        val inForbidden = dayLines(day, nextDay, at(7, 15), showVoluntary = true) { false }
        val forbidden = inForbidden.filterIsInstance<DayLine.Forbidden>()
        assertEquals(listOf(true, false), forbidden.map { it.now })

        val inDuha = dayLines(day, nextDay, at(11, 0), showVoluntary = true) { false }
        assertEquals(
            listOf(VoluntaryPrayer.DUHA),
            inDuha.filterIsInstance<DayLine.Voluntary>().filter { it.now }.map { it.window.prayer },
        )
    }

    @Test
    fun `marks carry through to the whole day`() {
        val lines = dayLines(day, nextDay, at(13, 0), showVoluntary = false) { it == Prayer.FAJR }
        val fajr = lines.filterIsInstance<DayLine.Obligatory>().first()
        assertTrue(fajr.slot.prayed)
    }

    @Test
    fun `the forbidden ring empties as the time runs out`() {
        val slot = day.forbiddenAfterSunrise
        assertEquals(1f, slot.fractionLeft(at(7, 10)), 0.0001f)
        assertEquals(0.3f, slot.fractionLeft(at(7, 24)), 0.0001f)
        assertEquals(0f, slot.fractionLeft(at(7, 40)), 0.0001f)
        assertEquals(20L, slot.minutesLeft(at(7, 10)))
        assertEquals(6L, slot.minutesLeft(Date(at(7, 24).time + 30_000)))
        assertEquals(0L, slot.minutesLeft(at(7, 31)))
    }

    @Test
    fun `the week streak ends today and caps each day at five`() {
        val week = weekStreak(date) { if (it == date) 3 else if (it == date.minusDays(6)) 7 else 5 }
        assertEquals(7, week.size)
        assertEquals(date.minusDays(6), week.first().date)
        assertEquals(date, week.last().date)
        assertTrue(week.last().isToday)
        assertFalse(week.first().isToday)
        assertEquals(5, week.first().prayed)
        assertEquals(0.6f, week.last().progress, 0.0001f)
    }

    @Test
    fun `the month grid pads to whole weeks from the chosen first day`() {
        val weeks = monthGrid(YearMonth.of(2026, 12), DayOfWeek.MONDAY)
        assertTrue(weeks.all { it.size == 7 })
        // 1 December 2026 is a Tuesday.
        assertNull(weeks.first()[0])
        assertEquals(LocalDate.of(2026, 12, 1), weeks.first()[1])
        assertEquals(LocalDate.of(2026, 12, 31), weeks.last().filterNotNull().last())
        assertEquals(5, weeks.size)
        assertEquals(31, weeks.flatten().filterNotNull().size)
    }

    @Test
    fun `a Sunday start moves the first of the month along`() {
        val weeks = monthGrid(YearMonth.of(2026, 2), DayOfWeek.SUNDAY)
        // 1 February 2026 is a Sunday, so February fills exactly four weeks.
        assertEquals(LocalDate.of(2026, 2, 1), weeks.first()[0])
        assertEquals(4, weeks.size)
    }

    @Test
    fun `the daily tally counts what's been added since the day began`() {
        val first = null.observe(date, 1_000)
        assertEquals(0L, first.countOn(date, 1_000))
        val later = first.observe(date, 1_412)
        assertEquals(412L, later.countOn(date, 1_412))
        assertEquals(0L, later.countOn(date.plusDays(1), 1_412))
    }

    @Test
    fun `counts first seen after midnight belong to the new day`() {
        val evening = null.observe(date, 1_000).observe(date, 1_100)
        // The next thing seen is the first count after midnight.
        val morning = evening.observe(date.plusDays(1), 1_101)
        assertEquals(1L, morning.countOn(date.plusDays(1), 1_101))
    }

    @Test
    fun `a total that went backwards can't make today's count negative`() {
        val tally = null.observe(date, 500).observe(date, 100)
        assertEquals(0L, tally.countOn(date, 100))
        assertEquals(5L, tally.countOn(date, 105))
    }
}
