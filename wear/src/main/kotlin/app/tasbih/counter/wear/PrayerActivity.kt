package app.tasbih.counter.wear

import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import app.tasbih.counter.shared.ForbiddenSlot
import app.tasbih.counter.shared.PrayerDay
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.shownEntries
import app.tasbih.counter.shared.today
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/** Today's times, worked out from the location and school sent by the phone. */
class PrayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = (application as TasbihApplication).prayerStore
        setContent {
            TasbihWearTheme {
                AppScaffold {
                    val config by store.config.collectAsStateWithLifecycle()
                    val day = config.today()
                    val entries = day?.shownEntries(config.showVoluntary).orEmpty()
                    val rows = day?.rows(entries).orEmpty()
                    val now = Date()
                    val next = entries.firstOrNull { it.second.after(now) }
                    val timeFormat = DateFormat.getTimeFormat(LocalContext.current)
                    val listState = rememberTransformingLazyColumnState()
                    ScreenScaffold(scrollState = listState) { contentPadding ->
                        TransformingLazyColumn(state = listState, contentPadding = contentPadding) {
                            item {
                                ListHeader { Text(stringResource(SharedR.string.prayer_times)) }
                            }
                            if (entries.isEmpty()) {
                                item {
                                    Text(
                                        stringResource(SharedR.string.open_on_phone),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            items(rows) { row ->
                                when (row) {
                                    is ScheduleRow.Time -> {
                                        val color = if (row.entry == next) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                            Text(stringResource(row.entry.first), color = color, modifier = Modifier.weight(1f))
                                            Text(timeFormat.format(row.entry.second), color = color)
                                        }
                                    }
                                    is ScheduleRow.Forbidden -> {
                                        val color = if (now in row.slot) {
                                            Gold
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                            Text(
                                                stringResource(SharedR.string.prayer_forbidden),
                                                color = color,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                            Text(
                                                stringResource(
                                                    SharedR.string.prayer_forbidden_range,
                                                    timeFormat.format(row.slot.start),
                                                    timeFormat.format(row.slot.end),
                                                ),
                                                color = color,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed interface ScheduleRow {
    data class Time(val entry: Pair<Int, Date>) : ScheduleRow
    data class Forbidden(val slot: ForbiddenSlot) : ScheduleRow
}

/** [shown] times, with the forbidden times after sunrise and before Maghrib where they fall. */
private fun PrayerDay.rows(shown: List<Pair<Int, Date>>): List<ScheduleRow> = shown.flatMap { entry ->
    val time = ScheduleRow.Time(entry)
    when (entry.first) {
        SharedR.string.prayer_sunrise -> listOf(time, ScheduleRow.Forbidden(forbiddenAfterSunrise))
        SharedR.string.prayer_maghrib -> listOf(ScheduleRow.Forbidden(forbiddenBeforeMaghrib), time)
        else -> listOf(time)
    }
}
