package app.upbox.badge

import android.content.Context
import app.upbox.badge.model.BadgeConfig
import app.upbox.badge.model.BadgeKeyValue
import app.upbox.badge.model.BadgeStore
import com.android.launcher3.LauncherFiles

/** upbox: SharedPreferences adapter for the plain-Kotlin [BadgeStore]. */
private class SharedPreferencesBadgeKeyValue(context: Context) : BadgeKeyValue {
    private val prefs = context.getSharedPreferences(
        LauncherFiles.SHARED_PREFERENCES_KEY,
        Context.MODE_PRIVATE,
    )

    override fun contains(key: String): Boolean = prefs.contains(key)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInt(key, defaultValue)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

fun badgeStore(context: Context): BadgeStore =
    BadgeStore(SharedPreferencesBadgeKeyValue(context.applicationContext))

fun readBadgeConfig(context: Context): BadgeConfig = badgeStore(context).read()
