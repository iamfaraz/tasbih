package app.tasbih.counter.shared

import app.tasbih.counter.shared.ui.HijriDay
import java.time.DateTimeException
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoUnit
import java.util.Date
import kotlin.math.PI
import kotlin.math.cos

/*
 * What the newer widgets show, kept free of Android so it can be tested on the JVM.
 */

/**
 * One voluntary prayer on the voluntary prayers widget, with when it can be prayed.
 * [prayer] is null for Tahajjud, which runs from the last third of the night until Fajr.
 */
data class VoluntaryItem(val prayer: VoluntaryPrayer?, val start: Date, val end: Date) {
    val isTahajjud: Boolean
        get() = prayer == null

    val nameRes: Int
        get() = prayer?.nameRes ?: R.string.prayer_tahajjud

    /** Tahajjud and Awwabin are prayed at night, Ishraq and Duha by day. */
    val isNight: Boolean
        get() = prayer == null || prayer == VoluntaryPrayer.AWWABIN

    fun isRunning(now: Date): Boolean = !now.before(start) && now.before(end)
}

/**
 * Tahajjud, Ishraq, Duha and Awwabin, each at its next time that hasn't ended yet, in the order
 * they come. [days] are yesterday, today and tomorrow, as [PrayerConfig.daysAround] gives them, so that last
 * night's Tahajjud still shows before Fajr. A prayer with no time in [days], as can happen far
 * from the equator, is left out.
 */
fun voluntaryAgenda(days: List<PrayerDay>, now: Date): List<VoluntaryItem> {
    // Tahajjud ends at the next day's Fajr, so the last day has none, but its daytime prayers still count.
    val daytime = days.flatMap { day -> day.voluntaryWindows().map { VoluntaryItem(it.prayer, it.start, it.end) } }
    val night = days.zipWithNext().map { (day, nextDay) -> VoluntaryItem(null, day.tahajjud, nextDay.fajr) }
    val all = (daytime + night).filter { it.start.before(it.end) }
    return all
        .filter { it.end.after(now) }
        .groupBy { it.prayer }
        .map { (_, items) -> items.minBy { it.start } }
        .sortedBy { it.start }
}

/** The moon's look through the Hijri month, which starts with the first evening crescent. */
enum class MoonPhase {
    WAXING_CRESCENT,
    FIRST_QUARTER,
    WAXING_GIBBOUS,
    FULL,
    WANING_GIBBOUS,
    LAST_QUARTER,
    WANING_CRESCENT,
}

private const val SYNODIC_MONTH = 29.530589

/** The moon's phase on Hijri day [hijriDay]. It follows the date, not the sky, so it can be a day out. */
fun moonPhaseOn(hijriDay: Int): MoonPhase = when (hijriDay) {
    in 1..6 -> MoonPhase.WAXING_CRESCENT
    in 7..8 -> MoonPhase.FIRST_QUARTER
    in 9..12 -> MoonPhase.WAXING_GIBBOUS
    in 13..16 -> MoonPhase.FULL
    in 17..21 -> MoonPhase.WANING_GIBBOUS
    in 22..23 -> MoonPhase.LAST_QUARTER
    else -> MoonPhase.WANING_CRESCENT
}

/**
 * How much of the moon's face is lit on Hijri day [hijriDay], from 0 to 1. The crescent that
 * starts the month is about a day old, so day 1 is a thin sliver and day 15 is about full.
 */
fun moonLitOn(hijriDay: Int): Double = (1 - cos(2 * PI * (hijriDay - 0.5) / SYNODIC_MONTH)) / 2

/** Whether the lit side grows through the first half of the month, and shrinks after the full moon. */
fun moonWaxingOn(hijriDay: Int): Boolean = hijriDay <= 15

/** The white days, the 13th, 14th and 15th of each Hijri month, when many fast. */
val WHITE_DAYS = 13..15

/** Days from Hijri day [hijriDay] until the white days: 0 during them, and null once they've passed this month. */
fun daysUntilWhiteDays(hijriDay: Int): Int? = when {
    hijriDay in WHITE_DAYS -> 0
    hijriDay < WHITE_DAYS.first -> WHITE_DAYS.first - hijriDay
    else -> null
}

/**
 * How many days the Hijri month that [date] falls in has, 29 or 30, from the Umm al-Qura
 * calendar moved by [adjustment] days, as [app.tasbih.counter.shared.ui.hijriDayOf] does.
 * Null outside the years that calendar covers.
 */
fun hijriMonthLength(date: LocalDate, adjustment: Int): Int? = try {
    HijrahDate.from(date).plus(adjustment.toLong(), ChronoUnit.DAYS).lengthOfMonth()
} catch (_: DateTimeException) {
    null
}

/** What the moon widget shows for a Hijri date. [length] is null when the month's length isn't known. */
data class MoonMonth(val hijri: HijriDay, val length: Int?) {
    val phase: MoonPhase
        get() = moonPhaseOn(hijri.day)

    val lit: Double
        get() = moonLitOn(hijri.day)

    val waxing: Boolean
        get() = moonWaxingOn(hijri.day)

    val daysToWhiteDays: Int?
        get() = daysUntilWhiteDays(hijri.day)

    /** How far through the month the date is, from just above 0 on the 1st to 1 on the last day. */
    val progress: Float
        get() = (hijri.day.toFloat() / (length ?: 30)).coerceIn(0f, 1f)
}

/** What a stretch of the day timeline marks. */
enum class TimelineKind { FORBIDDEN, VOLUNTARY }

/** A stretch of the day timeline, from [from] to [to] along it, each from 0 to 1. */
data class TimelineSpan(val from: Float, val to: Float, val kind: TimelineKind)

/** A prayer's start on the day timeline, [at] from 0 to 1 along it. */
data class TimelineTick(val at: Float, val prayer: Prayer)

/**
 * The day timeline, from [TIMELINE_MARGIN_MINUTES] before Fajr to as long after Isha: each
 * prayer's start, the forbidden times, the voluntary prayers with [showVoluntary], and where
 * [now] is. [now] is null when it falls outside the line, at night.
 */
data class DayTimeline(
    val start: Date,
    val end: Date,
    val ticks: List<TimelineTick>,
    val spans: List<TimelineSpan>,
    val now: Float?,
)

/** How far the day timeline reaches before Fajr and after Isha, in minutes. */
const val TIMELINE_MARGIN_MINUTES = 30L

fun dayTimeline(day: PrayerDay, now: Date, showVoluntary: Boolean): DayTimeline {
    val start = Date(day.fajr.time - TIMELINE_MARGIN_MINUTES * 60_000)
    val end = Date(day.isha.time + TIMELINE_MARGIN_MINUTES * 60_000)
    val length = (end.time - start.time).toFloat()
    fun along(time: Date): Float = ((time.time - start.time) / length).coerceIn(0f, 1f)
    val forbidden = day.forbiddenSlots.map { TimelineSpan(along(it.start), along(it.end), TimelineKind.FORBIDDEN) }
    val voluntary = if (showVoluntary) {
        // Awwabin runs from Maghrib to Isha, which the ticks already mark, so only the daytime ones show.
        day.voluntaryWindows()
            .filter { it.prayer != VoluntaryPrayer.AWWABIN }
            .map { TimelineSpan(along(it.start), along(it.end), TimelineKind.VOLUNTARY) }
    } else {
        emptyList()
    }
    val nowAlong = if (now.before(start) || now.after(end)) null else along(now)
    return DayTimeline(
        start = start,
        end = end,
        ticks = Prayer.entries.map { TimelineTick(along(it.start(day)), it) },
        spans = forbidden + voluntary,
        now = nowAlong,
    )
}
