package app.tasbih.counter.mobile.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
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
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.MobileApplication
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.SequencePhrase
import app.tasbih.counter.shared.Tasbih
import app.tasbih.counter.shared.sequenceFrom
import app.tasbih.counter.shared.sequenceSnapshot
import app.tasbih.counter.shared.localDate
import app.tasbih.counter.shared.toEnumOr
import app.tasbih.counter.shared.vibrateMilestone
import java.util.Date
import app.tasbih.counter.shared.R as SharedR

/**
 * M11, the Tasbih Fatimah sequence: progress out of 100 in the ring, each phrase with its
 * own bar, and today's total. +1 counts the sequence, a phrase moves the count to it, and
 * the ring opens the counter. While a single dhikr is being counted, both +1 and a phrase
 * switch the counter back to the sequence, as this widget is only about the sequence.
 */
class SequenceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as MobileApplication
        provideContent {
            WidgetTheme { SequenceContent(app) }
        }
    }
}

@Composable
private fun SequenceContent(app: MobileApplication) {
    val context = LocalContext.current
    val states by app.repository.states.collectAsState()
    val settings by app.settings.values.collectAsState()
    val tally by app.dailyTotals.tally.collectAsState()
    val nowMillis by WidgetClock.now.collectAsState()
    val snapshot = sequenceSnapshot(states, settings)
    val allTime = states.values.sumOf { it.allTime }
    // Read through the clock, so the total goes back to 0 when the midnight refresh comes.
    val today = tally?.countOn(Date(nowMillis).localDate(), allTime) ?: 0L
    val size = LocalSize.current
    val ring: Dp = (size.height - 32.dp).coerceIn(64.dp, 120.dp)
    val ringPx = (ring.value * context.resources.displayMetrics.density).toInt()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(24.dp)
            .background(GlanceTheme.colors.surface)
            .padding(14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier
                .size(ring)
                .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.TASBIH))),
        ) {
            Image(
                provider = ImageProvider(R.drawable.widget_ring_track),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.surfaceVariant),
                modifier = GlanceModifier.size(ring),
            )
            Image(
                provider = ImageProvider(ringArc(snapshot.progress, ringPx)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(ring),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    snapshot.counted.toString(),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = (ring.value * 0.28f).coerceIn(20f, 34f).sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                )
                Text(
                    context.getString(SharedR.string.of_round, snapshot.target),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                    maxLines = 1,
                )
            }
        }
        Spacer(GlanceModifier.width(14.dp))
        Column(modifier = GlanceModifier.defaultWeight()) {
            snapshot.phrases.forEach { phrase ->
                PhraseRow(phrase, context.dhikrLatinName(phrase.tasbih, settings))
                Spacer(GlanceModifier.height(6.dp))
            }
            Spacer(GlanceModifier.defaultWeight())
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
                Box(
                    modifier = GlanceModifier
                        .cornerRadius(12.dp)
                        .background(GlanceTheme.colors.secondaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        context.getString(R.string.widget_today_total, today),
                        style = TextStyle(color = GlanceTheme.colors.onSecondaryContainer, fontSize = 12.sp),
                        maxLines = 1,
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = GlanceModifier
                        .height(32.dp)
                        .width(56.dp)
                        .cornerRadius(16.dp)
                        .background(GlanceTheme.colors.primary)
                        .clickable(actionRunCallback<SequenceCountAction>())
                        .semantics { contentDescription = context.getString(R.string.widget_count_one) },
                ) {
                    Text(
                        "+1",
                        style = TextStyle(color = GlanceTheme.colors.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhraseRow(phrase: SequencePhrase, name: String) {
    val weight = if (phrase.current) FontWeight.Bold else FontWeight.Normal
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .clickable(
                actionRunCallback<SelectPhraseAction>(actionParametersOf(SelectPhraseAction.TASBIH to phrase.tasbih.name))
            ),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                name,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp, fontWeight = weight),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )
            Text(
                "${phrase.count}/${phrase.target}",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.height(3.dp))
        LinearProgressIndicator(
            progress = phrase.progress,
            color = GlanceTheme.colors.primary,
            backgroundColor = GlanceTheme.colors.surfaceVariant,
            modifier = GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp),
        )
    }
}

/** Counts one on the sequence, switching the counter to it first if a single dhikr was chosen. */
class SequenceCountAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as MobileApplication
        if (!app.settings.values.value.afterPrayerMode) app.settings.update { it.useSequence() }
        val reached = app.repository.count()
        if (reached) context.vibrateMilestone() else context.beadTick()
    }
}

/** Moves the sequence's count to the phrase that was tapped, as choosing it in the app does. */
class SelectPhraseAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as MobileApplication
        val tasbih = parameters[TASBIH].toEnumOr(Tasbih.SUBHAN_ALLAH)
        app.settings.update { it.sequenceFrom(tasbih) }
    }

    companion object {
        val TASBIH = ActionParameters.Key<String>("tasbih")
    }
}
