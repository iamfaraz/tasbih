package app.tasbih.counter.mobile

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.tasbih.counter.shared.Prayer
import java.time.LocalDate

/**
 * What a widget asked the app to show. Each screen takes its part and clears it, so a
 * request is acted on once, even if the screen is left and opened again.
 */
class OpenRequests {
    var tab by mutableStateOf<Tab?>(null)

    /** The day to open the prayer calendar on. */
    var calendarDay by mutableStateOf<LocalDate?>(null)

    /** The prayer whose end time to show on the Prayer tab. */
    var showEnd by mutableStateOf<Prayer?>(null)

    /**
     * Reads a request from [intent]. A new app already opens on the tab asked for, so the
     * tab is only taken when the app was open already ([includeTab]).
     */
    fun take(intent: Intent, includeTab: Boolean) {
        if (includeTab) tab = Tab.entries.firstOrNull { it.name == intent.getStringExtra(MainActivity.EXTRA_TAB) }
        calendarDay = intent.getLongExtra(MainActivity.EXTRA_CALENDAR_DAY, NONE).takeIf { it != NONE }?.let(LocalDate::ofEpochDay)
        showEnd = Prayer.entries.firstOrNull { it.name == intent.getStringExtra(MainActivity.EXTRA_SHOW_END) }
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
    }
}

val LocalOpenRequests = staticCompositionLocalOf { OpenRequests() }
