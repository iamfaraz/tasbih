package app.tasbih.counter.mobile

import android.content.Context
import app.tasbih.counter.shared.toEnumOr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The tabs the app can be set to open on. Settings isn't one of them. */
val START_TABS = listOf(Tab.TASBIH, Tab.PRAYER)

/** Reads a saved start tab, falling back to Tasbih for anything that isn't one of [START_TABS]. */
fun parseStartTab(saved: String?): Tab = saved.toEnumOr(Tab.TASBIH).takeIf { it in START_TABS } ?: Tab.TASBIH

/**
 * The tab to open on. A tab that a notification asked for wins, so tapping a prayer alert
 * still opens the prayer times. Otherwise it's the one chosen in settings.
 */
fun chooseStartTab(requested: String?, preferred: Tab): Tab =
    Tab.entries.firstOrNull { it.name == requested } ?: preferred

/**
 * Which tab the phone app opens on. It stays on the phone and isn't synced, because the
 * watch app has no tabs.
 */
class StartTabStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    private val _tab = MutableStateFlow(parseStartTab(prefs.getString(KEY_START_TAB, null)))
    val tab: StateFlow<Tab> = _tab.asStateFlow()

    fun set(tab: Tab) {
        require(tab in START_TABS) { "Can't open on $tab" }
        prefs.edit().putString(KEY_START_TAB, tab.name).apply()
        _tab.value = tab
    }

    companion object {
        private const val KEY_START_TAB = "start_tab"

        @Volatile
        private var instance: StartTabStore? = null

        fun get(context: Context): StartTabStore =
            instance ?: synchronized(this) {
                instance ?: StartTabStore(context.applicationContext).also { instance = it }
            }
    }
}
