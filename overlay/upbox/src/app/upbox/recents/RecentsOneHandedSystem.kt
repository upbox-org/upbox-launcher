package app.upbox.recents

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.provider.Settings

/**
 * Safe bridge to Android's system One-Handed Mode setting.
 *
 * Missing settings, hidden API failures or provider exceptions all resolve to
 * false instead of crashing or blocking Recents.
 */
object RecentsOneHandedSystem {
    const val SETTING_ACTIVATED = "one_handed_mode_activated"
    const val SETTING_ENABLED = "one_handed_mode_enabled"

    @JvmStatic
    fun isActive(context: Context): Boolean {
        return try {
            val resolver = context.applicationContext.contentResolver
            val activated = readInt(resolver, SETTING_ACTIVATED)
            val enabled = readInt(resolver, SETTING_ENABLED)
            when {
                activated != null -> activated != 0
                enabled != null -> enabled != 0
                else -> false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun registerObserver(context: Context, observer: ContentObserver): Boolean {
        return try {
            val resolver = context.applicationContext.contentResolver
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(SETTING_ACTIVATED),
                false,
                observer,
            )
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(SETTING_ENABLED),
                false,
                observer,
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun unregisterObserver(context: Context, observer: ContentObserver) {
        try {
            context.applicationContext.contentResolver.unregisterContentObserver(observer)
        } catch (_: Throwable) {
            // Ignore observer cleanup failures.
        }
    }

    private fun readInt(resolver: ContentResolver, key: String): Int? {
        return try {
            Settings.Secure.getInt(resolver, key)
        } catch (_: Settings.SettingNotFoundException) {
            null
        } catch (_: Throwable) {
            null
        }
    }
}
