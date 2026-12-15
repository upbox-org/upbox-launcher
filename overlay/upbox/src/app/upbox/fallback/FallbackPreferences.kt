package app.upbox.fallback

import android.content.Context
import app.upbox.fallback.model.FallbackConfig
import app.upbox.fallback.model.FallbackKeyValue
import app.upbox.fallback.model.FallbackStore
import com.android.launcher3.LauncherFiles

/** upbox: SharedPreferences adapter for the fallback icon settings. */
private class SharedPreferencesFallbackKeyValue(context: Context) : FallbackKeyValue {
    private val prefs = context.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

fun fallbackStore(context: Context): FallbackStore =
    FallbackStore(SharedPreferencesFallbackKeyValue(context.applicationContext))

fun readFallbackConfig(context: Context): FallbackConfig = fallbackStore(context).read()

/** The active third-party icon pack package, or "" for stock system icons. */
fun activeIconPackPackage(context: Context): String =
    context.applicationContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    ).getString("pref_iconPackPackage", null).orEmpty()

fun launcherPrefs(context: Context) =
    context.applicationContext.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )
