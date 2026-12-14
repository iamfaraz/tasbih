package app.tasbih.counter.shared

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Date

/** What the counter widgets show for the dhikr being counted. */
data class CounterSnapshot(val tasbih: Tasbih, val total: Long, val roundSize: Long, val filled: Int) {
    /** How far round the ring is, from 0 to 1. A finished round shows a full ring, as the beads do. */
    val progress: Float
        get() = filled.toFloat() / roundSize

    /** Which round the count is on, starting at 1. A finished round still counts as that round. */
    val round: Long
        get() = if (total == 0L) 1 else (total - 1) / roundSize + 1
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

/** One phrase of the after-prayer sequence, with its count kept within its target. */
data class SequencePhrase(val tasbih: Tasbih, val count: Long, val target: Long, val current: Boolean) {
    val progress: Float
        get() = count.toFloat() / target
}

/**
 * The 33, 33, 34 sequence as the sequence widget shows it: each phrase, the count across all
 * three out of 100, and whether the sequence is what's being counted. [current] is the phrase
 * the next count goes to when it is, and null when a single dhikr is being counted instead.
 */
data class SequenceSnapshot(val phrases: List<SequencePhrase>, val counted: Long, val target: Long) {
    val progress: Float
        get() = counted.toFloat() / target

    val current: Tasbih?
        get() = phrases.firstOrNull { it.current }?.tasbih
}

fun sequenceSnapshot(states: Map<Tasbih, TasbihState>, settings: Settings): SequenceSnapshot {
    val sequence = Tasbih.entries.filter { it.afterPrayerTarget != null }
    val phrases = sequence.map { tasbih ->
        val target = tasbih.afterPrayerTarget ?: 0L
        SequencePhrase(
            tasbih = tasbih,
            count = states.getValue(tasbih).total.coerceIn(0, target),
            target = target,
            current = settings.afterPrayerMode && settings.selected == tasbih,
        )
    }
    return SequenceSnapshot(phrases, phrases.sumOf { it.count }, phrases.sumOf { it.target })
}

/** Settings that count the sequence from [tasbih], as tapping a phrase on the sequence widget does. */
fun Settings.sequenceFrom(tasbih: Tasbih): Settings =
    if (tasbih.afterPrayerTarget == null) this else copy(afterPrayerMode = true, selected = tasbih)

/** A line of the whole-day widget, in the order of the day. */
sealed interface DayLine {
    val start: Date

    data class Obligatory(val slot: PrayerSlot, val nextStartsIn: Long?) : DayLine {
        override val start: Date
            get() = slot.start
    }

    data class Sunrise(override val start: Date) : DayLine

    data class Forbidden(val slot: ForbiddenSlot, val now: Boolean) : DayLine {
        override val start: Date
            get() = slot.start
    }

    data class Voluntary(val window: VoluntaryWindow, val now: Boolean) : DayLine {
        override val start: Date
            get() = window.start
    }
}

/**
 * Everything the Prayer tab shows for [day]: the five prayers with their marks, sunrise, the
 * two forbidden times and, with [showVoluntary], the voluntary prayers. The next prayer to
 * start carries the milliseconds until it does. On a tie the obligatory prayer comes first,
 * then the forbidden time, then a voluntary prayer, so Awwabin follows Maghrib.
 */
fun dayLines(
    day: PrayerDay,
    nextDay: PrayerDay,
    now: Date,
    showVoluntary: Boolean,
    hasPrayed: (Prayer) -> Boolean,
): List<DayLine> {
    val slots = prayerSlots(day, nextDay, now, hasPrayed)
    val lines = buildList<DayLine> {
        slots.forEach { slot ->
            val startsIn = (slot.start.time - now.time).takeIf { slot.highlighted && it > 0 }
            add(DayLine.Obligatory(slot, startsIn))
        }
        add(DayLine.Sunrise(day.sunrise))
        day.forbiddenSlots.forEach { add(DayLine.Forbidden(it, now in it)) }
        if (showVoluntary) day.voluntaryWindows().forEach { add(DayLine.Voluntary(it, now in it)) }
    }
    // sortedBy is stable, so the order above settles ties.
    return lines.sortedBy { it.start }
}

/** How much of this forbidden time is still to come at [now], from 1 at its start to 0 at its end. */
fun ForbiddenSlot.fractionLeft(now: Date): Float {
    val length = end.time - start.time
    if (length <= 0) return 0f
    return ((end.time - now.time).toFloat() / length).coerceIn(0f, 1f)
}

/** Whole minutes left of this forbidden time at [now], rounded up, so it reads 1m until it ends. */
fun ForbiddenSlot.minutesLeft(now: Date): Long = ((end.time - now.time).coerceAtLeast(0) + 59_999) / 60_000

/** A day on the week streak, with how many of its five prayers are marked. */
data class StreakDay(val date: LocalDate, val prayed: Int, val isToday: Boolean) {
    val progress: Float
        get() = prayed / Prayer.entries.size.toFloat()
}

/** The seven days ending [today], oldest first, with [prayedOn] counting each day's marks. */
fun weekStreak(today: LocalDate, prayedOn: (LocalDate) -> Int): List<StreakDay> =
    (6L downTo 0L).map { back ->
        val date = today.minusDays(back)
        StreakDay(date, prayedOn(date).coerceIn(0, Prayer.entries.size), back == 0L)
    }

/**
 * The days of [month] laid out in weeks starting on [firstDayOfWeek], with nulls filling the
 * days before the 1st and after the last so each week has seven.
 */
fun monthGrid(month: YearMonth, firstDayOfWeek: DayOfWeek): List<List<LocalDate?>> {
    val first = month.atDay(1)
    val gridStart = first.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
    val last = month.atEndOfMonth()
    val gridEnd = last.with(TemporalAdjusters.nextOrSame(firstDayOfWeek.plus(6)))
    return generateSequence(gridStart) { it.plusDays(1) }
        .takeWhile { !it.isAfter(gridEnd) }
        .map { date -> date.takeIf { YearMonth.from(it) == month } }
        .chunked(7)
        .toList()
}

/**
 * Today's count across every dhikr. Counts only ever grow, so the tally keeps the all-time
 * total as the day began ([baseline]), and today's count is what's been added since. It also
 * keeps the last total it saw, so counts made after midnight but seen later still count for
 * the new day rather than vanishing into its baseline.
 */
data class DailyTally(val date: LocalDate, val baseline: Long, val lastSeen: Long) {
    /** Today's count, or 0 if this tally is from another day. */
    fun countOn(day: LocalDate, allTime: Long): Long = if (day == date) (allTime - baseline).coerceAtLeast(0) else 0
}

/** The tally after seeing [allTime] on [today]. A new day starts from the last total seen on the old one. */
fun DailyTally?.observe(today: LocalDate, allTime: Long): DailyTally = when {
    this == null -> DailyTally(today, allTime, allTime)
    date != today -> DailyTally(today, minOf(lastSeen, allTime), allTime)
    else -> DailyTally(date, minOf(baseline, allTime), allTime)
}
