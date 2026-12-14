package app.tasbih.counter.shared

import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** What the counter widgets show for the dhikr being counted. */
data class CounterSnapshot(val tasbih: Tasbih, val total: Long, val roundSize: Long, val filled: Int) {
    /** How far round the ring is, from 0 to 1. A finished round shows a full ring, as the beads do. */
    val progress: Float
        get() = filled.toFloat() / roundSize
}

/** The current dhikr's count, on the same round as the beads in the app. */
fun counterSnapshot(states: Map<Tasbih, TasbihState>, settings: Settings): CounterSnapshot {
    val tasbih = settings.selected
    val state = states.getValue(tasbih)
    val roundSize = tasbih.afterPrayerTarget?.takeIf { settings.afterPrayerMode } ?: ROUND_SIZE
    return CounterSnapshot(tasbih, state.total, roundSize, state.beadsFilled(roundSize))
}

/**
 * One of today's five prayers as the prayer widgets show it.
 *
 * @param canMark whether its circle can be tapped. As in the app, a prayer can't be marked
 *   before its time starts, but an early mark can still be taken back.
 * @param highlighted the prayer that sits in the highlighted pill: the next one to start,
 *   or Isha once every prayer of the day has started.
 */
data class PrayerSlot(
    val prayer: Prayer,
    val start: Date,
    val end: Date,
    val prayed: Boolean,
    val canMark: Boolean,
    val highlighted: Boolean,
)

/** Today's five prayers, with [hasPrayed] saying which are already marked. */
fun prayerSlots(day: PrayerDay, nextDay: PrayerDay, now: Date, hasPrayed: (Prayer) -> Boolean): List<PrayerSlot> {
    val highlighted = Prayer.entries.firstOrNull { it.start(day).after(now) } ?: Prayer.ISHA
    return Prayer.entries.map { prayer ->
        val prayed = hasPrayed(prayer)
        PrayerSlot(
            prayer = prayer,
            start = prayer.start(day),
            end = prayer.end(day, nextDay),
            prayed = prayed,
            canMark = prayed || !prayer.start(day).after(now),
            highlighted = prayer == highlighted,
        )
    }
}

/**
 * A countdown in hours and minutes, such as "1:12" or "0:05". Minutes round up, so it
 * reads 0:00 only once the time has come, like [formatTimeLeft].
 */
fun formatCountdown(millis: Long): String {
    val minutes = (millis.coerceAtLeast(0) + 59_999) / 60_000
    return "%d:%02d".format(minutes / 60, minutes % 60)
}

/**
 * When the widgets next need redrawing on their own, without a count or a tap: the next
 * prayer, forbidden time or Maghrib (when the Hijri date moves on), or midnight. With
 * [everyMinute], which a widget showing a countdown needs, it's the next whole minute.
 * [day] is null until a location is known, and then only midnight and the minutes count.
 */
fun nextWidgetRefresh(now: Date, day: PrayerDay?, everyMinute: Boolean, zone: ZoneId = ZoneId.systemDefault()): Date {
    val today = now.localDate(zone)
    val midnight = Date.from(today.plusDays(1).atStartOfDay(zone).toInstant())
    val moments = buildList {
        add(midnight)
        if (day != null) {
            addAll(Prayer.entries.map { it.start(day) })
            day.forbiddenSlots.forEach { add(it.start); add(it.end) }
        }
        if (everyMinute) add(Date((now.time / 60_000 + 1) * 60_000))
    }
    return moments.filter { it.after(now) }.min()
}

/** The day a [Date] falls on in [zone]. */
fun Date.localDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = toInstant().atZone(zone).toLocalDate()
