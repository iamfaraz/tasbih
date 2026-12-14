package app.tasbih.counter.shared

import app.tasbih.counter.shared.ui.HijriDay
import app.tasbih.counter.shared.ui.arabicDigits
import app.tasbih.counter.shared.ui.hijriDayAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Date

class WidgetDataTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 14)

    private fun at(hour: Int, minute: Int, on: LocalDate = date, second: Int = 0): Date =
        Date.from(on.atTime(LocalTime.of(hour, minute, second)).toInstant(zone))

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
    fun `the counter follows the after-prayer targets`() {
        val settings = Settings(afterPrayerMode = true, selected = Tasbih.ALLAHU_AKBAR)
        val snapshot = counterSnapshot(states(Tasbih.ALLAHU_AKBAR to 17), settings)
        assertEquals(Tasbih.ALLAHU_AKBAR, snapshot.tasbih)
        assertEquals(17L, snapshot.total)
        assertEquals(34L, snapshot.roundSize)
        assertEquals(17, snapshot.filled)
        assertEquals(0.5f, snapshot.progress, 0.0001f)
    }

    @Test
    fun `a single dhikr counts in rounds of 33`() {
        val settings = Settings().useSingle(Tasbih.ASTAGHFIRULLAH)
        val snapshot = counterSnapshot(states(Tasbih.ASTAGHFIRULLAH to 40), settings)
        assertEquals(40L, snapshot.total)
        assertEquals(ROUND_SIZE, snapshot.roundSize)
        assertEquals(7, snapshot.filled)
    }

    @Test
    fun `a finished round shows a full ring and nothing counted shows an empty one`() {
        val settings = Settings().useSingle(Tasbih.SALAWAT)
        assertEquals(1f, counterSnapshot(states(Tasbih.SALAWAT to 66), settings).progress, 0.0001f)
        assertEquals(0f, counterSnapshot(states(), settings).progress, 0.0001f)
    }

    @Test
    fun `before fajr nothing can be marked and fajr is highlighted`() {
        val slots = prayerSlots(day, nextDay, at(4, 0)) { false }
        assertEquals(Prayer.entries, slots.map { it.prayer })
        assertEquals(Prayer.FAJR, slots.single { it.highlighted }.prayer)
        assertTrue(slots.none { it.canMark })
    }

    @Test
    fun `the next prayer is highlighted and started prayers can be marked`() {
        val slots = prayerSlots(day, nextDay, at(14, 0)) { it == Prayer.FAJR }
        assertEquals(Prayer.ASR, slots.single { it.highlighted }.prayer)
        assertEquals(listOf(true, true, false, false, false), slots.map { it.canMark })
        assertEquals(listOf(true, false, false, false, false), slots.map { it.prayed })
    }

    @Test
    fun `an early mark can still be taken back`() {
        val slots = prayerSlots(day, nextDay, at(14, 0)) { it == Prayer.ISHA }
        assertTrue(slots.single { it.prayer == Prayer.ISHA }.canMark)
    }

    @Test
    fun `after isha starts isha stays highlighted and ends at the next fajr`() {
        val slots = prayerSlots(day, nextDay, at(21, 0)) { false }
        val isha = slots.single { it.highlighted }
        assertEquals(Prayer.ISHA, isha.prayer)
        assertEquals(nextDay.fajr, isha.end)
        assertTrue(slots.all { it.canMark })
    }

    @Test
    fun `each prayer ends where the app says it does`() {
        val ends = prayerSlots(day, nextDay, at(14, 0)) { false }.associate { it.prayer to it.end }
        assertEquals(prayerEndTimes(day, nextDay), ends)
    }

    @Test
    fun `countdowns round up to the minute`() {
        assertEquals("1:12", formatCountdown(72 * 60_000L))
        assertEquals("1:12", formatCountdown(71 * 60_000L + 1))
        assertEquals("0:01", formatCountdown(30_000L))
        assertEquals("0:00", formatCountdown(0))
        assertEquals("0:00", formatCountdown(-5_000L))
        assertEquals("12:05", formatCountdown((12 * 60 + 5) * 60_000L))
    }

    @Test
    fun `widgets refresh at the next prayer`() {
        assertEquals(day.asr, nextWidgetRefresh(at(14, 0), day, everyMinute = false, zone = zone))
    }

    @Test
    fun `widgets refresh as a forbidden time starts and ends`() {
        assertEquals(day.forbiddenAfterSunrise.start, nextWidgetRefresh(at(6, 0), day, false, zone))
        assertEquals(day.forbiddenAfterSunrise.end, nextWidgetRefresh(at(7, 15), day, false, zone))
        assertEquals(day.forbiddenBeforeMaghrib.start, nextWidgetRefresh(at(16, 0), day, false, zone))
    }

    @Test
    fun `a countdown refreshes on the next whole minute`() {
        assertEquals(at(14, 1), nextWidgetRefresh(at(14, 0, second = 25), day, everyMinute = true, zone = zone))
        assertEquals(at(14, 1), nextWidgetRefresh(at(14, 0), day, everyMinute = true, zone = zone))
    }

    @Test
    fun `after isha and with no location widgets refresh at midnight`() {
        val midnight = Date.from(date.plusDays(1).atStartOfDay(zone).toInstant())
        assertEquals(midnight, nextWidgetRefresh(at(21, 0), day, false, zone))
        assertEquals(midnight, nextWidgetRefresh(at(9, 0), null, false, zone))
    }

    @Test
    fun `hijri dates read in arabic`() {
        assertEquals("٤ رجب ١٤٤٨ هـ", HijriDay(4, 7, 1448).arabic)
        assertEquals("٢٩ ذو الحجة ١٤٤٧ هـ", HijriDay(29, 12, 1447).arabic)
        assertEquals("٠١٢٣٤٥٦٧٨٩", arabicDigits(123456789).padStart(10, '٠'))
    }

    @Test
    fun `the hijri date moves on after maghrib`() {
        val before = hijriDayAt(date, at(17, 0), day.maghrib, 0)
        val after = hijriDayAt(date, at(17, 30), day.maghrib, 0)
        assertEquals(hijriDayAt(date.plusDays(1), at(9, 0), null, 0), after)
        assertFalse(before == after)
    }

    @Test
    fun `without a maghrib time the daytime date is shown`() {
        assertEquals(hijriDayAt(date, at(9, 0), day.maghrib, 0), hijriDayAt(date, at(23, 0), null, 0))
        assertNull(hijriDayAt(LocalDate.of(1700, 1, 1), at(9, 0), null, 0))
    }
}
