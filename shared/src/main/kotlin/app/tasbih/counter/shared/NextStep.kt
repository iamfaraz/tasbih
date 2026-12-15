package app.tasbih.counter.shared

import java.time.LocalDate
import java.util.Date

/** What kind of moment a [DayStep] is, so a screen can pick an icon for it. */
enum class StepKind {
    /** One of the five prayers starts. Dhuhr is named Jummah on Fridays. */
    PRAYER,

    /** A forbidden time starts: at sunrise, or [FORBIDDEN_BEFORE_MAGHRIB_MINUTES] before Maghrib. */
    FORBIDDEN_STARTS,

    /** The forbidden time after sunrise ends and nothing else starts then. */
    FORBIDDEN_ENDS,

    /** A voluntary prayer's time starts, shown only with [PrayerConfig.showVoluntary]. */
    VOLUNTARY,

    /** The last third of the night starts. */
    TAHAJJUD,
}

/**
 * A moment in the day that the countdown can count down to.
 *
 * @param nameRes the string naming it, such as "Asr" or "Forbidden time".
 * @param prayer the prayer that starts, for [StepKind.PRAYER] only.
 */
data class DayStep(val kind: StepKind, val nameRes: Int, val at: Date, val prayer: Prayer? = null)

/** The countdown from [since], the last step that has passed, to [next]. */
data class StepCountdown(val since: Date, val next: DayStep) {
    fun millisLeft(now: Date): Long = (next.at.time - now.time).coerceAtLeast(0)

    fun progress(now: Date): Float =
        ((now.time - since.time).toFloat() / (next.at.time - since.time)).coerceIn(0f, 1f)
}

/**
 * This day's steps, in the order of the day:
 *
 * - Fajr, then the forbidden time at sunrise.
 * - When that forbidden time ends: Ishraq (or Duha, if Ishraq has no time that day) with
 *   voluntary prayers shown, otherwise "Forbidden time ends".
 * - Duha, with voluntary prayers shown.
 * - Dhuhr (Jummah on Fridays) and Asr.
 * - The forbidden time before Maghrib, then Maghrib and Isha.
 * - Tahajjud, at the last third of the night that follows this day's Maghrib. It is
 *   always a step, as the Prayer tab always shows its time.
 *
 * When two steps fall at the same moment only the first in that list is kept, so Awwabin,
 * which starts with Maghrib, never shows: during Maghrib the next step is Isha.
 */
fun PrayerDay.steps(showVoluntary: Boolean): List<DayStep> {
    val voluntary = if (showVoluntary) voluntaryWindows() else emptyList()
    val forbiddenEnd = forbiddenAfterSunrise.end
    val afterForbidden = voluntary.firstOrNull { it.start == forbiddenEnd }
    val all = buildList {
        add(prayerStep(Prayer.FAJR))
        add(DayStep(StepKind.FORBIDDEN_STARTS, R.string.prayer_forbidden, forbiddenAfterSunrise.start))
        add(
            if (afterForbidden != null) {
                DayStep(StepKind.VOLUNTARY, afterForbidden.prayer.nameRes, forbiddenEnd)
            } else {
                DayStep(StepKind.FORBIDDEN_ENDS, R.string.prayer_forbidden_ends, forbiddenEnd)
            }
        )
        add(prayerStep(Prayer.DHUHR))
        add(prayerStep(Prayer.ASR))
        add(DayStep(StepKind.FORBIDDEN_STARTS, R.string.prayer_forbidden, forbiddenBeforeMaghrib.start))
        add(prayerStep(Prayer.MAGHRIB))
        add(prayerStep(Prayer.ISHA))
        add(DayStep(StepKind.TAHAJJUD, R.string.prayer_tahajjud, tahajjud))
        // The other voluntary prayers go last, so a prayer starting at the same moment wins.
        voluntary.filter { it != afterForbidden }.forEach { add(DayStep(StepKind.VOLUNTARY, it.prayer.nameRes, it.start)) }
    }
    return all.distinctBy { it.at.time }.sortedBy { it.at }
}

private fun PrayerDay.prayerStep(prayer: Prayer) =
    DayStep(StepKind.PRAYER, prayer.nameResOn(date), prayer.start(this), prayer)

/**
 * The countdown [now] falls in, given the days around it in any order. Pass yesterday,
 * today and tomorrow, so that before Fajr it counts from last night's Isha or Tahajjud,
 * and after Isha it reaches tonight's Tahajjud and tomorrow's Fajr.
 * Null if [days] has no step after [now].
 */
fun stepCountdown(days: List<PrayerDay>, now: Date, showVoluntary: Boolean): StepCountdown? {
    val steps = days.flatMap { it.steps(showVoluntary) }.sortedBy { it.at }
    val index = steps.indexOfFirst { it.at.after(now) }
    if (index <= 0) return null
    return StepCountdown(since = steps[index - 1].at, next = steps[index])
}

/** Yesterday, [today] and tomorrow, for [stepCountdown]. Null until a location is known. */
fun PrayerConfig.daysAround(today: LocalDate): List<PrayerDay>? {
    if (!hasLocation) return null
    return (-1L..1L).map { today(today.plusDays(it)) ?: return null }
}
