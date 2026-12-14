package app.tasbih.counter.mobile.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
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
import app.tasbih.counter.shared.Settings
import app.tasbih.counter.shared.Tasbih
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.counterSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.tasbih.counter.shared.R as SharedR

/** A dhikr's name in Latin letters, such as Subhan Allah, which fits the narrow widgets. */
fun Context.dhikrLatinName(tasbih: Tasbih, settings: Settings): String =
    settings.customNames[tasbih]
        ?: getString(if (tasbih.transliterationRes != 0) tasbih.transliterationRes else tasbih.nameRes)

/**
 * M2, a slim counter for the dock row: the dhikr, its count in this round, which round it's
 * on and a progress bar. + adds one, the reset button clears the count after a second tap
 * to confirm, and the name opens the counter.
 */
class CounterStripWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        provideContent {
            WidgetTheme { CounterStripContent(app) }
        }
    }
}

@Composable
private fun CounterStripContent(app: TasbihApplication) {
    val context = LocalContext.current
    val id = LocalGlanceId.current
    val states by app.repository.states.collectAsState()
    val settings by app.settings.values.collectAsState()
    val resetAsked by WidgetUiState.resetAsked.collectAsState()
    val confirming = id in resetAsked
    val snapshot = counterSnapshot(states, settings)
    val name = context.dhikrLatinName(snapshot.tasbih, settings)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(36.dp)
            .background(GlanceTheme.colors.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier
                .size(48.dp)
                .cornerRadius(24.dp)
                .background(GlanceTheme.colors.primary)
                .clickable(actionRunCallback<CountAction>())
                .semantics { contentDescription = context.getString(R.string.widget_count_one) },
        ) {
            Image(
                provider = ImageProvider(R.drawable.widget_plus),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                modifier = GlanceModifier.size(24.dp),
            )
        }
        Spacer(GlanceModifier.width(12.dp))
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.TASBIH))),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    name,
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    "${snapshot.filled} / ${snapshot.roundSize}",
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                    maxLines = 1,
                )
                // The sequence starts again after each 100, so only a single dhikr has rounds.
                if (!settings.afterPrayerMode) {
                    Text(
                        " · " + context.getString(R.string.widget_round, snapshot.round),
                        style = TextStyle(color = GlanceTheme.colors.outline, fontSize = 12.sp),
                        maxLines = 1,
                    )
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            LinearProgressIndicator(
                progress = snapshot.progress,
                color = GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surface,
                modifier = GlanceModifier.fillMaxWidth().height(6.dp).cornerRadius(3.dp),
            )
        }
        Spacer(GlanceModifier.width(10.dp))
        if (confirming) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier
                    .height(36.dp)
                    .cornerRadius(18.dp)
                    .background(GlanceTheme.colors.errorContainer)
                    .padding(horizontal = 10.dp)
                    .clickable(actionRunCallback<ResetTapAction>()),
            ) {
                Text(
                    context.getString(R.string.widget_reset_confirm),
                    style = TextStyle(color = GlanceTheme.colors.onErrorContainer, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = GlanceModifier
                    .size(36.dp)
                    .cornerRadius(18.dp)
                    .background(GlanceTheme.colors.secondaryContainer)
                    .clickable(actionRunCallback<ResetTapAction>())
                    .semantics { contentDescription = context.getString(SharedR.string.reset) },
            ) {
                Image(
                    provider = ImageProvider(R.drawable.widget_reset),
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
                    modifier = GlanceModifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * The first tap asks for a second, which resets the current dhikr's count as Reset in the
 * app does. A widget can't show a dialog, so the button itself asks, for a few seconds.
 */
class ResetTapAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as MobileApplication
        if (glanceId in WidgetUiState.resetAsked.value) {
            WidgetUiState.clearReset(glanceId)
            app.repository.reset(app.settings.values.value.selected)
            CounterStripWidget().update(context, glanceId)
            return
        }
        val asked = WidgetUiState.askReset(glanceId)
        CounterStripWidget().update(context, glanceId)
        app.scope.launch {
            delay(RESET_CONFIRM_MS)
            WidgetUiState.clearReset(glanceId, asked)
            CounterStripWidget().update(context, glanceId)
        }
    }

    private companion object {
        const val RESET_CONFIRM_MS = 5_000L
    }
}
