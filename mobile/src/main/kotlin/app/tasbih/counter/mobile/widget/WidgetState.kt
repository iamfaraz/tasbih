package app.tasbih.counter.mobile.widget

import android.content.Context
import androidx.glance.GlanceId
import app.tasbih.counter.shared.DailyTally
import app.tasbih.counter.shared.observe
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth

/**
 * What a single widget is showing that the rest of the app doesn't need to know: the month
 * the month widget has been moved to, and a counter strip waiting for a second tap to reset.
 * It's kept in memory only, so after the app has been closed for a while each widget goes
 * back to this month, and nothing is left waiting to reset.
 */
object WidgetUiState {
    private val _months = MutableStateFlow<Map<GlanceId, YearMonth>>(emptyMap())
    val months: StateFlow<Map<GlanceId, YearMonth>> = _months.asStateFlow()

    private val _resetAsked = MutableStateFlow<Map<GlanceId, Long>>(emptyMap())

    /** The strips that asked to reset, each with the time it asked. */
    val resetAsked: StateFlow<Map<GlanceId, Long>> = _resetAsked.asStateFlow()

    fun moveMonth(id: GlanceId, by: Long) {
        _months.update { months ->
            val shown = months[id] ?: YearMonth.now()
            months + (id to shown.plusMonths(by))
        }
    }

    /** Asks to reset, and returns the time asked, which [clearReset] needs to clear only this ask. */
    fun askReset(id: GlanceId): Long {
        val asked = System.nanoTime()
        _resetAsked.update { it + (id to asked) }
        return asked
    }

    fun clearReset(id: GlanceId, asked: Long? = null) {
        _resetAsked.update { if (asked == null || it[id] == asked) it - id else it }
    }
}

/**
 * Today's count across every dhikr, for the sequence widget. It watches the all-time total,
 * which only grows, and saves where it stood when the day began.
 */
class DailyTotals(context: Context) {
    private val prefs = context.getSharedPreferences("daily_total", Context.MODE_PRIVATE)

    private val _tally = MutableStateFlow(
        prefs.getString(KEY_DATE, null)?.let { date ->
            DailyTally(LocalDate.parse(date), prefs.getLong(KEY_BASELINE, 0), prefs.getLong(KEY_LAST_SEEN, 0))
        }
    )
    val tally: StateFlow<DailyTally?> = _tally.asStateFlow()

    @Synchronized
    fun observe(allTime: Long, today: LocalDate = LocalDate.now()) {
        val next = _tally.value.observe(today, allTime)
        if (next == _tally.value) return
        prefs.edit()
            .putString(KEY_DATE, next.date.toString())
            .putLong(KEY_BASELINE, next.baseline)
            .putLong(KEY_LAST_SEEN, next.lastSeen)
            .apply()
        _tally.value = next
    }

    private companion object {
        const val KEY_DATE = "date"
        const val KEY_BASELINE = "baseline"
        const val KEY_LAST_SEEN = "last_seen"
    }
}
