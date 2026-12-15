package app.tasbih.counter.shared

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Date

/**
 * Times are set by hand, close to a December day in Mailsi, so each step is easy to read.
 * Tahajjud is the last third of the night after that day's Maghrib, so it falls on the next date.
 */
class NextStepTest {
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

    private fun countdown(now: Date, showVoluntary: Boolean = false) =
        stepCountdown(days, now, showVoluntary)!!

    @Test
    fun `during fajr it counts down to the forbidden time at sunrise`() {
        val step = countdown(at(6, 0))

        assertEquals(StepKind.FORBIDDEN_STARTS, step.next.kind)
        assertEquals(R.string.prayer_forbidden, step.next.nameRes)
        assertEquals(day.sunrise, step.next.at)
        assertEquals(day.fajr, step.since)
    }

    @Test
    fun `during the forbidden time after sunrise it counts down to its end`() {
        val step = countdown(at(7, 5))

        assertEquals(StepKind.FORBIDDEN_ENDS, step.next.kind)
        assertEquals(R.string.prayer_forbidden_ends, step.next.nameRes)
        assertEquals(day.forbiddenAfterSunrise.end, step.next.at)
    }

    @Test
    fun `after the morning forbidden time it counts down to dhuhr`() {
        val step = countdown(at(7, 30))

        assertEquals(Prayer.DHUHR, step.next.prayer)
        assertEquals(R.string.prayer_dhuhr, step.next.nameRes)
        assertEquals(day.forbiddenAfterSunrise.end, step.since)
    }

    @Test
    fun `with voluntary prayers the forbidden time ends at ishraq`() {
        val step = countdown(at(7, 5), showVoluntary = true)

        assertEquals(StepKind.VOLUNTARY, step.next.kind)
        assertEquals(R.string.prayer_ishraq, step.next.nameRes)
        assertEquals(day.forbiddenAfterSunrise.end, step.next.at)
    }

    @Test
    fun `with voluntary prayers ishraq is followed by duha then dhuhr`() {
        val duha = day.voluntaryWindows().single { it.prayer == VoluntaryPrayer.DUHA }

        val inIshraq = countdown(at(8, 0), showVoluntary = true)
        assertEquals(R.string.prayer_duha, inIshraq.next.nameRes)
        assertEquals(duha.start, inIshraq.next.at)

        val inDuha = countdown(Date(duha.start.time + 60_000), showVoluntary = true)
        assertEquals(Prayer.DHUHR, inDuha.next.prayer)
    }

    @Test
    fun `during dhuhr it counts down to asr`() {
        val step = countdown(at(13, 0))

        assertEquals(Prayer.ASR, step.next.prayer)
        assertEquals(day.asr, step.next.at)
        assertEquals(day.dhuhr, step.since)
    }

    @Test
    fun `during asr it counts down to the forbidden time before maghrib`() {
        val step = countdown(at(16, 0))

        assertEquals(StepKind.FORBIDDEN_STARTS, step.next.kind)
        assertEquals(day.forbiddenBeforeMaghrib.start, step.next.at)
    }

    @Test
    fun `during the forbidden time before maghrib it counts down to maghrib`() {
        val step = countdown(at(17, 0))

        assertEquals(Prayer.MAGHRIB, step.next.prayer)
        assertEquals(day.forbiddenBeforeMaghrib.start, step.since)
    }

    @Test
    fun `during maghrib it counts down to isha, not awwabin`() {
        val step = countdown(at(17, 30), showVoluntary = true)

        assertEquals(Prayer.ISHA, step.next.prayer)
        assertEquals(day.maghrib, step.since)
    }

    @Test
    fun `during isha it counts down to tahajjud`() {
        val step = countdown(at(20, 0))

        assertEquals(StepKind.TAHAJJUD, step.next.kind)
        assertEquals(R.string.prayer_tahajjud, step.next.nameRes)
        assertEquals(day.tahajjud, step.next.at)
        assertEquals(day.isha, step.since)
    }

    @Test
    fun `after midnight it counts down to last night's tahajjud, then fajr`() {
        val beforeTahajjud = countdown(at(1, 0))
        assertEquals(StepKind.TAHAJJUD, beforeTahajjud.next.kind)
        assertEquals(yesterday.tahajjud, beforeTahajjud.next.at)
        assertEquals(yesterday.isha, beforeTahajjud.since)

        val afterTahajjud = countdown(at(3, 0))
        assertEquals(Prayer.FAJR, afterTahajjud.next.prayer)
        assertEquals(day.fajr, afterTahajjud.next.at)
        assertEquals(yesterday.tahajjud, afterTahajjud.since)
    }

    @Test
    fun `after tonight's tahajjud it reaches tomorrow's fajr`() {
        val step = countdown(at(today.plusDays(1), 2, 30))

        assertEquals(Prayer.FAJR, step.next.prayer)
        assertEquals(tomorrow.fajr, step.next.at)
    }

    @Test
    fun `dhuhr is named jummah on fridays`() {
        val friday = LocalDate.of(2026, 12, 18)
        val step = stepCountdown(listOf(dayOn(friday)), at(friday, 8, 0), showVoluntary = false)!!

        assertEquals(Prayer.DHUHR, step.next.prayer)
        assertEquals(R.string.prayer_jummah, step.next.nameRes)
    }

    @Test
    fun `a step that starts exactly now has passed`() {
        val step = countdown(day.asr)

        assertEquals(day.asr, step.since)
        assertEquals(day.forbiddenBeforeMaghrib.start, step.next.at)
    }

    @Test
    fun `progress and time left run from the last step to the next`() {
        val halfway = Date((day.dhuhr.time + day.asr.time) / 2)
        val step = countdown(halfway)

        assertEquals(0.5f, step.progress(halfway), 0.001f)
        assertEquals(day.asr.time - halfway.time, step.millisLeft(halfway))
        assertEquals(0L, step.millisLeft(Date(day.asr.time + 1)))
    }

    @Test
    fun `steps are in order with one step at each moment`() {
        listOf(false, true).forEach { voluntary ->
            val steps = day.steps(voluntary)
            assertEquals(steps.sortedBy { it.at }, steps)
            assertEquals(steps.size, steps.map { it.at }.distinct().size)
        }
    }

    @Test
    fun `voluntary prayers only show when turned on`() {
        assertTrue(day.steps(showVoluntary = false).none { it.kind == StepKind.VOLUNTARY })
        assertEquals(
            listOf(R.string.prayer_ishraq, R.string.prayer_duha),
            day.steps(showVoluntary = true).filter { it.kind == StepKind.VOLUNTARY }.map { it.nameRes },
        )
    }

    @Test
    fun `on a very short day without ishraq the forbidden time ends at duha`() {
        // Daylight under 80 minutes puts a quarter of it inside the forbidden time, so Ishraq has no time.
        val short = day.copy(sunrise = at(10, 0), dhuhr = at(10, 40), asr = at(10, 50), maghrib = at(11, 10))
        val afterSunrise = short.steps(showVoluntary = true).first { it.at == short.forbiddenAfterSunrise.end }

        assertEquals(StepKind.VOLUNTARY, afterSunrise.kind)
        assertEquals(R.string.prayer_duha, afterSunrise.nameRes)
    }

    @Test
    fun `no step after now gives no countdown`() {
        assertNull(stepCountdown(listOf(day), Date(day.tahajjud.time + 1), showVoluntary = false))
    }
}
