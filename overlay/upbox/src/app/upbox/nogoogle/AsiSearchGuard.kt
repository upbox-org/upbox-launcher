// upbox: guarded Android AppSearch session access for devices without the service.
package app.upbox.nogoogle

import android.app.search.Query
import android.app.search.SearchContext
import android.app.search.SearchSession
import android.app.search.SearchUiManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.util.requireSystemService
import com.android.launcher3.util.Executors
import java.util.concurrent.atomic.AtomicBoolean

object AsiSearchGuard {
    /** Always lets the overlay own the ASI service availability check. */
    fun takeOverCompatibility(): Boolean = true

    fun isServiceAvailable(context: Context): Boolean =
        context.getSystemService(SearchUiManager::class.java) != null

    fun createSession(context: Context, searchContext: SearchContext): SearchSession? {
        val manager = context.getSystemService(SearchUiManager::class.java) ?: return null
        return runCatching { manager.createSearchSession(searchContext) }.getOrNull()
    }

    fun takeOverAndCheckCompatibility(context: Context): Boolean {
        if (!takeOverCompatibility()) return false
        checkCompatibility(context)
        return true
    }

    fun checkCompatibility(context: Context) {
        Executors.UI_HELPER_EXECUTOR.execute {
            runCatching {
                val searchContext = SearchContext(1 or 2, 200, Bundle())
                val searchManager = context.requireSystemService<SearchUiManager>()
                val searchSession: SearchSession = searchManager.createSearchSession(searchContext)
                val searchQuery = Query("dummy", System.currentTimeMillis())
                val prefs = PreferenceManager.getInstance(context)
                val checkDone = AtomicBoolean(false)
                searchSession.query(searchQuery, Executors.MAIN_EXECUTOR) { targets ->
                    checkDone.set(true)
                    finishCompatibilityCheck(prefs, searchSession, targets.isNotEmpty())
                }
                Handler(Executors.UI_HELPER_EXECUTOR.looper).postDelayed(
                    {
                        if (!checkDone.get()) {
                            finishCompatibilityCheck(prefs, searchSession, false)
                        }
                    },
                    300,
                )
            }.onFailure {
                Executors.MAIN_EXECUTOR.execute {
                    PreferenceManager.getInstance(context).deviceSearch.set(false)
                }
            }
        }
    }

    private fun finishCompatibilityCheck(
        prefs: PreferenceManager,
        session: SearchSession,
        isCompatible: Boolean,
    ) {
        Executors.MAIN_EXECUTOR.execute { prefs.deviceSearch.set(isCompatible) }
        try {
            session.destroy()
        } catch (_: Exception) {
        }
    }
}
