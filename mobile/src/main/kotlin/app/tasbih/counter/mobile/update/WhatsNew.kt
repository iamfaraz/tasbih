package app.tasbih.counter.mobile.update

import android.content.Context
import android.util.Log
import app.tasbih.counter.shared.update.ReleaseInfo
import app.tasbih.counter.shared.update.releaseFor
import app.tasbih.counter.shared.update.releasesSince
import app.tasbih.counter.shared.update.shouldShowWhatsNew
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decides when to show the one-time "What's new" sheet after the app is updated. */
object WhatsNew {
    private const val PREFS = "updates"
    private const val KEY_LAST_SEEN = "last_seen_version"
    private const val TAG = "TasbihWhatsNew"

    /**
     * The notes to show on this launch, newest first, or null when there's nothing to show.
     * Notes come from the last update check. If there are none, they're fetched once, unless
     * the person turned automatic checks off. If that fetch fails, it's tried on the next launch.
     */
    suspend fun pending(context: Context): List<ReleaseInfo>? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val current = AppUpdater.currentVersion(app)
        val lastSeen = prefs(app).getString(KEY_LAST_SEEN, null)
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        val freshInstall = info.firstInstallTime == info.lastUpdateTime
        if (!shouldShowWhatsNew(current, lastSeen, freshInstall)) {
            // Keep any notes saved by a check, because they're for an update still to come.
            if (lastSeen != current) rememberVersion(app)
            return@withContext null
        }
        var releases = AppUpdater.savedNotes(app)
        if (releaseFor(releases, current) == null) {
            if (!AppUpdater.autoCheckEnabled(app)) {
                markSeen(app)
                return@withContext null
            }
            releases = try {
                AppUpdater.fetchReleases()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't fetch the notes for $current", e)
                return@withContext null
            }
        }
        // Without a record of the old version, show only the one now installed.
        val notes = if (lastSeen == null) {
            listOfNotNull(releaseFor(releases, current))
        } else {
            releasesSince(releases, lastSeen, upTo = current)
        }
        if (notes.isEmpty()) {
            markSeen(app)
            null
        } else {
            notes
        }
    }

    /** Remembers that this version's notes were shown, so they don't come back. */
    fun markSeen(context: Context) {
        val app = context.applicationContext
        rememberVersion(app)
        AppUpdater.clearSavedNotes(app)
    }

    private fun rememberVersion(context: Context) {
        prefs(context).edit().putString(KEY_LAST_SEEN, AppUpdater.currentVersion(context)).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
