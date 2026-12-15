// upbox: Android snapshot and apply layer for the readable settings JSON export/import.
package app.upbox.data

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.lawnchair.preferences2.PreferenceManager2
import app.upbox.data.model.SettingValue
import app.upbox.data.model.SettingsImport
import app.upbox.data.model.SettingsJson
import app.upbox.data.model.SettingsSnapshot
import com.android.launcher3.LauncherPrefs
import kotlinx.coroutines.flow.first

object SettingsTransfer {
    suspend fun currentSnapshot(context: Context): SettingsSnapshot {
        val preferences = LinkedHashMap<String, SettingValue>()
        LauncherPrefs.getPrefs(context).all.forEach { (key, value) ->
            when (value) {
                is String -> preferences[key] = SettingValue.StringValue(value)
                is Boolean -> preferences[key] = SettingValue.BooleanValue(value)
                is Int -> preferences[key] = SettingValue.IntValue(value)
                is Long -> preferences[key] = SettingValue.LongValue(value)
                is Float -> preferences[key] = SettingValue.FloatValue(value)
                is Set<*> -> preferences[key] = SettingValue.StringSetValue(
                    value.mapNotNull { it as? String ?: it?.toString() }.toSet(),
                )
            }
        }
        val datastore = LinkedHashMap<String, SettingValue>()
        PreferenceManager2.getInstance(context).preferencesDataStore.data.first()
            .asMap()
            .forEach { (preferenceKey, value) ->
                val key = preferenceKey.name
                when (value) {
                    is String -> datastore[key] = SettingValue.StringValue(value)
                    is Boolean -> datastore[key] = SettingValue.BooleanValue(value)
                    is Int -> datastore[key] = SettingValue.IntValue(value)
                    is Long -> datastore[key] = SettingValue.LongValue(value)
                    is Float -> datastore[key] = SettingValue.FloatValue(value)
                    is Double -> datastore[key] = SettingValue.DoubleValue(value)
                    is Set<*> -> datastore[key] = SettingValue.StringSetValue(
                        value.mapNotNull { it as? String ?: it?.toString() }.toSet(),
                    )
                }
            }
        return SettingsSnapshot(preferences, datastore)
    }

    suspend fun exportJson(context: Context): String =
        SettingsJson.encode(SettingsJson.filterSensitive(currentSnapshot(context)))

    suspend fun parseImport(context: Context, json: String): SettingsImport =
        SettingsJson.decodeAndValidate(json, currentSnapshot(context))

    suspend fun applyImport(context: Context, imported: SettingsImport) {
        val snapshot = imported.snapshot
        val editor = LauncherPrefs.getPrefs(context).edit().clear()
        snapshot.preferences.forEach { (key, value) -> putPreference(editor, key, value) }
        if (!editor.commit()) {
            throw IllegalStateException("Could not write launcher preferences")
        }
        val dataStore = PreferenceManager2.getInstance(context).preferencesDataStore
        dataStore.edit { prefs ->
            prefs.clear()
            snapshot.datastore.forEach { (key, value) ->
                when (value) {
                    is SettingValue.StringValue -> prefs[stringPreferencesKey(key)] = value.value
                    is SettingValue.BooleanValue -> prefs[booleanPreferencesKey(key)] = value.value
                    is SettingValue.IntValue -> prefs[intPreferencesKey(key)] = value.value
                    is SettingValue.LongValue -> prefs[longPreferencesKey(key)] = value.value
                    is SettingValue.FloatValue -> prefs[floatPreferencesKey(key)] = value.value
                    is SettingValue.DoubleValue -> prefs[doublePreferencesKey(key)] = value.value
                    is SettingValue.StringSetValue ->
                        prefs[stringSetPreferencesKey(key)] = value.value
                }
            }
        }
    }

    private fun putPreference(
        editor: SharedPreferences.Editor,
        key: String,
        value: SettingValue,
    ) {
        when (value) {
            is SettingValue.StringValue -> editor.putString(key, value.value)
            is SettingValue.BooleanValue -> editor.putBoolean(key, value.value)
            is SettingValue.IntValue -> editor.putInt(key, value.value)
            is SettingValue.LongValue -> editor.putLong(key, value.value)
            is SettingValue.FloatValue -> editor.putFloat(key, value.value)
            is SettingValue.DoubleValue -> editor.putFloat(key, value.value.toFloat())
            is SettingValue.StringSetValue -> editor.putStringSet(key, value.value)
        }
    }
}
