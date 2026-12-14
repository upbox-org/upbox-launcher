/*
 * upbox-launcher backup component-key remapping.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup.model

import org.json.JSONObject

/**
 * Remaps the profile suffix of ComponentKey strings and of the JSON map stored in
 * `pref_appNameMap` (custom app labels). A key whose profile was dropped is removed.
 */
object KeyProfileRemap {
    const val APP_NAME_MAP_KEY = "pref_appNameMap"

    /** Parses the numeric profile id after the last '#', or null when there is none. */
    fun keyProfileId(key: String): Long? {
        val separator = key.lastIndexOf('#')
        if (separator < 0 || separator == key.lastIndex) return null
        return key.substring(separator + 1).toLongOrNull()
    }

    /** Returns the remapped key, the original key when its suffix is unknown, or null to drop it. */
    fun remapComponentKey(key: String, mapping: ProfileMapping): String? {
        val separator = key.lastIndexOf('#')
        if (separator < 0 || separator == key.lastIndex) return key
        val oldProfileId = key.substring(separator + 1).toLongOrNull() ?: return key
        mapping.oldToNew[oldProfileId]?.let { newProfileId ->
            return key.substring(0, separator + 1) + newProfileId
        }
        if (oldProfileId in mapping.droppedProfiles) return null
        return key
    }

    data class RemapResult(val json: String, val dropped: Int)

    /** Remaps every key of a `pref_appNameMap` JSON object, keeping its label values. */
    fun remapAppNameMapJson(json: String, mapping: ProfileMapping): RemapResult {
        return try {
            val source = JSONObject(json)
            val target = JSONObject()
            var dropped = 0
            val keys = source.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val remapped = remapComponentKey(key, mapping)
                if (remapped == null) {
                    dropped++
                } else {
                    target.put(remapped, source.opt(key))
                }
            }
            RemapResult(target.toString(), dropped)
        } catch (_: Throwable) {
            RemapResult(json, 0)
        }
    }
}
