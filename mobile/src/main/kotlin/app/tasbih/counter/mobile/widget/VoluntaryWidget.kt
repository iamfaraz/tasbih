package app.tasbih.counter.mobile.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.VoluntaryItem
import app.tasbih.counter.shared.daysAround
import app.tasbih.counter.shared.formatTimeLeft
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.voluntaryAgenda
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/**
 * M13, the voluntary prayers: Tahajjud, Ishraq, Duha and Awwabin, each at its next time, in
 * the order they come. The one that can be prayed now is highlighted, and the next one says
 * how long until it starts. It shows them whether or not they're turned on for the Prayer
 * tab, since that's what the widget is for. Tapping it opens the Prayer tab.
 */
class VoluntaryWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { VoluntaryContent(app) }
        }
    }
}

@Composable
private fun VoluntaryContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(24.dp)
        .background(GlanceTheme.colors.surface)
    val days = remember(config, date) { config.daysAround(date) }
    if (days == null) {
        Box(card) { NoLocation() }
        return
    }
    val agenda = voluntaryAgenda(days, now)
    val next = agenda.firstOrNull { !it.isRunning(now) }

    Column(
        modifier = card
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.PRAYER))),
    ) {
        Text(
            context.getString(R.string.widget_voluntary_name),
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = GlanceModifier.padding(horizontal = 4.dp),
        )
        Spacer(GlanceModifier.height(4.dp))
        agenda.forEach { item ->
            VoluntaryRow(item, now, date, isNext = item == next, modifier = GlanceModifier.defaultWeight())
        }
    }
}

@Composable
private fun VoluntaryRow(item: VoluntaryItem, now: Date, today: java.time.LocalDate, isNext: Boolean, modifier: GlanceModifier) {
    val context = LocalContext.current
    val running = item.isRunning(now)
    val ink = if (running) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface
    val row = GlanceModifier.fillMaxSize().cornerRadius(10.dp)
    val note = when {
        running -> context.getString(R.string.widget_now)
        isNext -> context.getString(R.string.widget_in, formatTimeLeft(item.start.time - now.time))
        // Tahajjud late tonight falls on tomorrow's date, but it's still tonight.
        !item.isTahajjud && item.start.localDate() != today -> context.getString(R.string.widget_tomorrow)
        else -> null
    }
    Box(modifier = modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = (if (running) row.background(GlanceTheme.colors.primaryContainer) else row)
                .padding(horizontal = 8.dp),
        ) {
            Image(
                provider = ImageProvider(if (item.isNight) SharedR.drawable.ic_crescent else SharedR.drawable.ic_sun),
                contentDescription = null,
                colorFilter = ColorFilter.tint(if (running) ink else GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                context.getString(item.nameRes),
                style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = if (running) FontWeight.Bold else FontWeight.Normal),
                maxLines = 1,
            )
            if (note != null) {
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(if (running) GlanceTheme.colors.primary else GlanceTheme.colors.secondaryContainer)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                ) {
                    Text(
                        note,
                        style = TextStyle(
                            color = if (running) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSecondaryContainer,
                            fontSize = 10.sp,
                        ),
                        maxLines = 1,
                    )
                }
            }
            Spacer(GlanceModifier.defaultWeight().fillMaxHeight())
            Text(
                context.getString(
                    SharedR.string.voluntary_range,
                    shortTime(context, item.start),
                    shortTime(context, item.end),
                ),
                style = TextStyle(color = if (running) ink else GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 1,
            )
        }
    }
}
