package app.tasbih.counter.mobile.widget

import android.content.Context
import android.text.format.DateFormat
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
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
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
import app.tasbih.counter.shared.Prayer
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.currentPrayerWindow
import app.tasbih.counter.shared.formatCountdown
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.today
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/**
 * M12, the time left to pray: the prayer whose time is running, when it ends, as the end
 * times in the app give it, and a bar draining as the time runs out. During Asr it warns
 * when the forbidden time before Maghrib starts. Between sunrise and Dhuhr, when no prayer
 * is due, it counts down to Dhuhr (Jummah on Fridays). Tapping it opens the Prayer tab with
 * that prayer's end time showing.
 */
class TimeLeftWidget : GlanceAppWidget() {
    // The layout follows the cell's height, so a short cell closes up rather than cutting off the bar.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        WidgetClock.tick()
        provideContent {
            WidgetTheme { TimeLeftContent(app) }
        }
    }
}

@Composable
private fun TimeLeftContent(app: TasbihApplication) {
    val context = LocalContext.current
    val config by app.prayerStore.config.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val now = Date(nowMillis)
    val date = now.localDate()
    val card = GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .cornerRadius(CardRadius)
        .background(widgetSurfaces.cardHigh)
    // Working out the times takes a moment, so it's done when the minute or the settings change.
    val window = remember(config, nowMillis / 60_000) { currentPrayerWindow(config, now, date) }
    if (window == null) {
        Box(card) { NoLocation() }
        return
    }
    val forbiddenFrom = remember(config, window.day) {
        if (window.active && window.prayer == Prayer.ASR) config.today(window.day)?.forbiddenBeforeMaghrib?.start else null
    }
    val name = context.getString(window.prayer.nameResOn(window.day))
    val time = DateFormat.getTimeFormat(context).format(window.end)
    val millisLeft = (window.end.time - now.time).coerceAtLeast(0)

    // The parts keep their spacing and sit together in the middle, as on the countdown widget.
    // Asr's warning takes about 26dp of its own under the bar.
    val fit = CountdownFit.timeLeft(LocalSize.current.height.value - if (forbiddenFrom != null) 26f else 0f)
    Column(
        verticalAlignment = Alignment.CenterVertically,
        modifier = card
            .padding(horizontal = 16.dp, vertical = fit.padV.dp)
            .clickable(actionStartActivity(WidgetLinks.endTime(context, window.prayer))),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .cornerRadius(12.dp)
                .background(GlanceTheme.colors.primaryContainer)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Image(
                provider = ImageProvider(window.prayer.icon()),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                modifier = GlanceModifier.size(14.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
            Text(
                if (window.active) name else context.getString(R.string.widget_no_prayer_due),
                style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(fit.gapAfterChip.dp))
        BigNumber(formatCountdown(millisLeft), COUNTDOWN_SP, GlanceTheme.colors.onSurface, maxWidthDp = LocalSize.current.width.value - 32f)
        Spacer(GlanceModifier.height(fit.gapAfterNumber.dp))
        Text(
            if (window.active) {
                context.getString(R.string.widget_left_ends, time)
            } else {
                context.getString(R.string.widget_until_prayer, name, time)
            },
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            maxLines = 1,
        )
        if (fit.showLower) {
            Spacer(GlanceModifier.height(fit.gapBeforeLower.dp))
            // While a prayer runs the bar drains, and before Dhuhr it fills, as the wait runs down.
            val progress = if (window.active) 1f - window.progress(now) else window.progress(now)
            LinearProgressIndicator(
                progress = progress,
                color = GlanceTheme.colors.primary,
                backgroundColor = widgetSurfaces.track,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
            )
        }
        if (forbiddenFrom != null) {
            Spacer(GlanceModifier.height(8.dp))
            ForbiddenNote(forbiddenNow = !now.before(forbiddenFrom), from = forbiddenFrom)
        }
    }
}

/** Asr's warning: when the forbidden time starts, or that it has. */
@Composable
private fun ForbiddenNote(forbiddenNow: Boolean, from: Date) {
    val context = LocalContext.current
    val ink = if (forbiddenNow) GlanceTheme.colors.onErrorContainer else GlanceTheme.colors.error
    val pill = if (forbiddenNow) {
        GlanceModifier.cornerRadius(10.dp).background(GlanceTheme.colors.errorContainer).padding(horizontal = 8.dp, vertical = 2.dp)
    } else {
        GlanceModifier
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = pill) {
        Image(
            provider = ImageProvider(R.drawable.widget_warning),
            contentDescription = null,
            colorFilter = ColorFilter.tint(ink),
            modifier = GlanceModifier.size(12.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            if (forbiddenNow) {
                context.getString(SharedR.string.prayer_forbidden)
            } else {
                context.getString(R.string.widget_forbidden_from, DateFormat.getTimeFormat(context).format(from))
            },
            style = TextStyle(color = ink, fontSize = 12.sp, fontWeight = if (forbiddenNow) FontWeight.Bold else FontWeight.Normal),
            maxLines = 1,
        )
    }
}
