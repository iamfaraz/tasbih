package app.tasbih.counter.mobile

import app.tasbih.counter.mobile.widget.WidgetRefresh
import app.tasbih.counter.shared.TasbihApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The phone app. It adds the home screen widgets to what the phone and watch share. */
class MobileApplication : TasbihApplication() {
    /** For work that outlives a screen or a broadcast, such as redrawing widgets. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        WidgetRefresh.start(this)
    }
}
