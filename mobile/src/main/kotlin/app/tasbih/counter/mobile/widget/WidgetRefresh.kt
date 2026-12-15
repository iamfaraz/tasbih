package app.tasbih.counter.mobile.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import app.tasbih.counter.mobile.MobileApplication
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.nextWidgetRefresh
import app.tasbih.counter.shared.today
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Date

/**
 * Keeps the home screen widgets current. Counts, prayed marks, settings and location redraw
 * them as they change, from the app, a widget or the watch. Time moves them on through one
 * alarm at a time: the next prayer, forbidden time, Maghrib or midnight, and the next minute
 * while a countdown is on the home screen. The alarm doesn't wake the phone, so a phone with
 * its screen off isn't kept busy redrawing widgets nobody can see.
 */
object WidgetRefresh {
    private val all: List<GlanceAppWidget>
        get() = listOf(
            CounterWidget(),
            CounterStripWidget(),
            SequenceWidget(),
            TodayPrayersWidget(),
            WholeDayWidget(),
            CountdownWidget(),
            NextPrayerWidget(),
            ForbiddenTimeWidget(),
            MonthWidget(),
            WeekStreakWidget(),
            HijriDateWidget(),
            TimeLeftWidget(),
            VoluntaryWidget(),
            MoonWidget(),
            TimelineWidget(),
        )

    /** Widgets that show minutes counting down, so need redrawing every minute. */
    private val countdowns = listOf(
        CountdownWidget::class.java,
        NextPrayerWidget::class.java,
        WholeDayWidget::class.java,
        ForbiddenTimeWidget::class.java,
        TimeLeftWidget::class.java,
        VoluntaryWidget::class.java,
        TimelineWidget::class.java,
    )

    /** Watches what the widgets show, and redraws them a moment after it changes. */
    fun start(app: MobileApplication) {
        app.scope.launch {
            combine(
                app.repository.states,
                app.settings.values,
                app.prayerStore.config,
                app.prayerStore.prayed,
            ) { states, settings, config, prayed -> listOf(states, settings, config, prayed) }
                .drop(1)
                .collectLatest {
                    // Counting quickly in the app changes the count many times a second.
                    delay(UPDATE_DELAY_MS)
                    update(app)
                }
        }
        app.scope.launch {
            app.repository.states.collect { states -> app.dailyTotals.observe(states.values.sumOf { it.allTime }) }
        }
        app.scope.launch { schedule(app) }
    }

    /** Redraws every widget for the current time, then sets the next alarm. */
    suspend fun update(context: Context) {
        val app = context.applicationContext as MobileApplication
        // Starts a new day for today's total, even if nothing has been counted yet.
        app.dailyTotals.observe(app.repository.states.value.values.sumOf { it.allTime })
        WidgetClock.tick()
        all.forEach { it.updateAll(context) }
        schedule(context)
    }

    /** Asks for [update] from code that can't wait for it, such as a receiver. */
    fun updateSoon(context: Context) {
        val app = context.applicationContext as MobileApplication
        app.scope.launch { update(app) }
    }

    private suspend fun schedule(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        val placed = all.filter { manager.getGlanceIds(it.javaClass).isNotEmpty() }.map { it.javaClass }
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetRefreshReceiver::class.java).setAction(WidgetRefreshReceiver.ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (placed.isEmpty()) {
            alarms.cancel(pending)
            return
        }
        val config = (context.applicationContext as TasbihApplication).prayerStore.config.value
        val at = nextWidgetRefresh(Date(), config.today(), everyMinute = placed.any { it in countdowns })
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
            alarms.setExact(AlarmManager.RTC, at.time, pending)
        } else {
            alarms.set(AlarmManager.RTC, at.time, pending)
        }
    }

    private const val UPDATE_DELAY_MS = 300L
}

/** Redraws the widgets when their alarm fires, and when the clock, time zone or language changes. */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MobileApplication
        val result = goAsync()
        app.scope.launch {
            try {
                WidgetRefresh.update(app)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.tasbih.counter.action.REFRESH_WIDGETS"
    }
}

/** Sets the widgets' next alarm whenever one is added or removed. */
abstract class TasbihWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        WidgetRefresh.updateSoon(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetRefresh.updateSoon(context)
    }
}

class CounterWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CounterWidget()
}

class TodayPrayersWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayPrayersWidget()
}

class CountdownWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}

class NextPrayerWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget()
}

class CounterStripWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CounterStripWidget()
}

class SequenceWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SequenceWidget()
}

class WholeDayWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WholeDayWidget()
}

class ForbiddenTimeWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ForbiddenTimeWidget()
}

class MonthWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthWidget()
}

class WeekStreakWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekStreakWidget()
}

class HijriDateWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HijriDateWidget()
}

class TimeLeftWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimeLeftWidget()
}

class VoluntaryWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VoluntaryWidget()
}

class MoonWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MoonWidget()
}

class TimelineWidgetReceiver : TasbihWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TimelineWidget()
}
