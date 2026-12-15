package app.tasbih.counter.mobile.widget

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tasbih.counter.mobile.R
import app.tasbih.counter.mobile.Tab
import app.tasbih.counter.shared.TasbihApplication
import app.tasbih.counter.shared.counterSnapshot
import app.tasbih.counter.shared.vibrateMilestone
import app.tasbih.counter.shared.R as SharedR

/**
 * M1, the tap-to-count ring. Tapping the ring adds one to the current dhikr, with a bead
 * tick, and tapping its Arabic name opens the counter.
 */
class CounterWidget : GlanceAppWidget() {
    // Exact, so the ring fills whatever size the widget is given.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as TasbihApplication
        provideContent {
            WidgetTheme { CounterContent(app) }
        }
    }
}

@Composable
private fun CounterContent(app: TasbihApplication) {
    val context = LocalContext.current
    val states by app.repository.states.collectAsState()
    val settings by app.settings.values.collectAsState()
    val snapshot = counterSnapshot(states, settings)
    val name = settings.customNames[snapshot.tasbih] ?: context.getString(snapshot.tasbih.nameRes)
    val size = LocalSize.current
    val ring: Dp = (min(size.width - 24.dp, size.height - 52.dp)).coerceAtLeast(56.dp)
    val ringPx = (ring.value * context.resources.displayMetrics.density).toInt()
    val countLabel = context.getString(R.string.widget_count_one)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(CardRadius)
            .background(GlanceTheme.colors.primaryContainer)
            .padding(12.dp)
            .clickable(actionRunCallback<CountAction>())
            .semantics { contentDescription = countLabel },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = GlanceModifier.size(ring)) {
            Image(
                provider = ImageProvider(R.drawable.widget_ring_track),
                contentDescription = null,
                colorFilter = ColorFilter.tint(widgetSurfaces.track),
                modifier = GlanceModifier.size(ring),
            )
            Image(
                provider = ImageProvider(ringArc(snapshot.progress, ringPx)),
                contentDescription = null,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.size(ring),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // DM Sans, a little lighter and looser than the countdowns, as in the design.
                BigNumber(
                    snapshot.total.toString(),
                    (ring.value * 0.3f).coerceIn(20f, 52f),
                    GlanceTheme.colors.onPrimaryContainer,
                    weight = 600,
                    spacing = -0.02f,
                    maxWidthDp = ring.value * 0.7f,
                )
                Text(
                    context.getString(SharedR.string.of_round, snapshot.roundSize),
                    style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp),
                    maxLines = 1,
                )
            }
        }
        val openCounter = GlanceModifier
            .padding(horizontal = 8.dp)
            .clickable(actionStartActivity(WidgetLinks.tab(context, Tab.TASBIH)))
        if (name.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.ARABIC }) {
            // The design sets the dhikr in Amiri, as the app does.
            ArabicText(
                name,
                (ring.value * 0.17f).coerceIn(16f, 24f),
                GlanceTheme.colors.onPrimaryContainer,
                modifier = openCounter,
                maxWidthDp = size.width.value - 40f,
            )
        } else {
            Text(
                name,
                style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 18.sp),
                maxLines = 1,
                modifier = openCounter.padding(vertical = 2.dp),
            )
        }
    }
}

/** Adds one to the current dhikr, as a tap on the counter in the app does, and ticks like a bead. */
class CountAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as TasbihApplication
        val reached = app.repository.count()
        if (reached) context.vibrateMilestone() else context.beadTick()
    }
}

/**
 * The short tick of a bead. Like the milestone, it uses the alarm usage, because a widget
 * tap reaches the app in the background, where other vibrations are dropped.
 */
internal fun Context.beadTick() {
    val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
    } else {
        VibrationEffect.createOneShot(15, VibrationEffect.DEFAULT_AMPLITUDE)
    }
    getSystemService(Vibrator::class.java).vibrate(
        effect,
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
    )
}
