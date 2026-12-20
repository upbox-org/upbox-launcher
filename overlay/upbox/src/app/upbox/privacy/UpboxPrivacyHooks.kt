// upbox: privacy screen for hidden apps (secret entry, filtering hooks and vault launch).
package app.upbox.privacy

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.upbox.gestures.engine.GestureKind
import app.upbox.privacy.model.PrivacyPolicy
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.PredictedContainerInfo
import com.android.launcher3.util.ComponentKey

object UpboxPrivacyHooks {
    @Volatile
    private var appContext: Context? = null
    private var lastVaultLaunchMs = 0L

    @JvmStatic
    fun install(context: Context) {
        appContext = context.applicationContext
    }

    private fun prefs(context: Context) = LauncherPrefs.getPrefs(context)

    @JvmStatic
    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(PrivacyPolicy.KEY_ENABLED, false)

    @JvmStatic
    fun isEnabled(): Boolean = appContext?.let(::isEnabled) ?: false

    @JvmStatic
    fun keyword(context: Context): String = PrivacyPolicy.normalizeKeyword(
        prefs(context).getString(PrivacyPolicy.KEY_KEYWORD, PrivacyPolicy.DEFAULT_KEYWORD),
    )

    @JvmStatic
    fun gestureName(context: Context): String =
        prefs(context).getString(PrivacyPolicy.KEY_GESTURE, "").orEmpty()

    @JvmStatic
    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(PrivacyPolicy.KEY_ENABLED, enabled).apply()
    }

    @JvmStatic
    fun setKeyword(context: Context, keyword: String) {
        prefs(context).edit()
            .putString(PrivacyPolicy.KEY_KEYWORD, PrivacyPolicy.normalizeKeyword(keyword))
            .apply()
    }

    @JvmStatic
    fun setGesture(context: Context, gesture: GestureKind?) {
        prefs(context).edit()
            .putString(PrivacyPolicy.KEY_GESTURE, gesture?.name.orEmpty())
            .apply()
    }

    @JvmStatic
    fun secretGesture(context: Context): GestureKind? {
        if (!isEnabled(context)) return null
        val name = gestureName(context)
        if (name.isBlank()) return null
        return GestureKind.entries.firstOrNull { it.name == name }
    }

    @JvmStatic
    fun isSecretGesture(context: Context, kind: GestureKind): Boolean {
        if (!isEnabled(context)) return false
        return PrivacyPolicy.matchesSecretGesture(gestureName(context), kind.name)
    }

    /** Called from the drawer search input hook. */
    @JvmStatic
    fun onSearchQuery(context: Context, query: CharSequence?) {
        if (!isEnabled(context)) return
        if (PrivacyPolicy.matchesKeyword(query?.toString(), keyword(context))) {
            launchVault(context)
        }
    }

    @JvmStatic
    fun openVault(context: Context) {
        launchVault(context)
    }

    private fun launchVault(context: Context) {
        if (!isEnabled(context)) return
        val now = SystemClock.uptimeMillis()
        synchronized(this) {
            if (now - lastVaultLaunchMs < 800L) return
            lastVaultLaunchMs = now
        }
        val intent = Intent(context, UpboxPrivacyVaultActivity::class.java)
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        context.startActivity(intent)
    }

    private fun hiddenKeys(context: Context): Set<String> =
        PreferenceManager2.getInstance(context).hiddenApps.firstCached()

    @JvmStatic
    fun isHiddenInPrivacy(context: Context, componentKey: String): Boolean =
        PrivacyPolicy.isExcludedFromSearch(componentKey, hiddenKeys(context), isEnabled(context))

    fun hiddenKeysInPrivacy(context: Context): Set<String> =
        if (isEnabled(context)) hiddenKeys(context) else emptySet()

    /** Called by the search filter hook. */
    @JvmStatic
    fun blocksHiddenInSearch(): Boolean =
        PrivacyPolicy.blocksHiddenInSearch(appContext?.let(::isEnabled) ?: false)

    /** Applied to the drawer search sequence while privacy mode is enabled. */
    @JvmStatic
    fun filterHiddenInSearch(
        apps: Sequence<AppInfo>,
        hiddenApps: Set<String>,
    ): Sequence<AppInfo>? =
        if (!blocksHiddenInSearch()) {
            null
        } else {
            apps.filter { it.toComponentKey().toString() !in hiddenApps }
        }

    private fun keyOf(item: ItemInfo): String? {
        val component = item.targetComponent ?: return null
        val user = item.user ?: return null
        return ComponentKey(component, user).toString()
    }

    @JvmStatic
    fun filterPredictedItems(context: Context, items: List<ItemInfo>): List<ItemInfo> {
        if (!isEnabled(context)) return items
        val hidden = hiddenKeys(context)
        return items.filterNot { item ->
            val key = keyOf(item) ?: return@filterNot false
            PrivacyPolicy.isExcludedFromPrediction(key, hidden, true)
        }
    }

    @JvmStatic
    fun filterPredicted(context: Context, info: PredictedContainerInfo): PredictedContainerInfo {
        if (!isEnabled(context)) return info
        val original = info.getContents()
        val filtered = filterPredictedItems(context, original)
        return if (filtered.size == original.size) info else PredictedContainerInfo(info.id, filtered)
    }

    @JvmStatic
    fun filterDrawerApps(context: Context, apps: List<AppInfo>): List<AppInfo> {
        if (!isEnabled(context)) return apps
        val hidden = hiddenKeys(context)
        return apps.filterNot { app ->
            PrivacyPolicy.isExcludedFromSearch(app.toComponentKey().toString(), hidden, true)
        }
    }
}
