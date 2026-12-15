// upbox: app tags model for the drawer organization feature.
// Android-free so the JVM tests can exercise normalization, merge and backup parsing.
package app.upbox.drawer.model

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tag catalog and per-app tag assignments. App keys are full ComponentKey strings
 * (`flattenedComponent#userSerial`), so work-profile apps keep separate tags from the
 * personal app with the same package.
 *
 * Tags are stored normalized (trimmed, lowercase, collapsed whitespace). The catalog keeps
 * tags even while they are not assigned to an app, so a tab can be configured before apps are
 * tagged.
 */
data class DrawerTagCatalog(
    val tags: List<String> = emptyList(),
    val assignments: Map<String, Set<String>> = emptyMap(),
) {
    fun tagsFor(appKey: String): Set<String> = assignments[appKey].orEmpty()

    fun appsWithTag(tag: String): List<String> {
        val normalized = normalizeTag(tag) ?: return emptyList()
        return assignments.filterValues { normalized in it }.keys.sorted()
    }

    fun appCount(tag: String): Int {
        val normalized = normalizeTag(tag) ?: return 0
        return assignments.values.count { normalized in it }
    }

    /** Replaces all tags of one app. Empty tags remove the assignment entry. */
    fun setAppTags(appKey: String, tags: Collection<String>): DrawerTagCatalog {
        val normalized = tags.mapNotNull(::normalizeTag).distinct()
        val newAssignments = assignments.toMutableMap()
        if (normalized.isEmpty()) {
            newAssignments.remove(appKey)
        } else {
            newAssignments[appKey] = normalized.toSet()
        }
        val newTags = this.tags.toMutableList()
        normalized.forEach { if (it !in newTags) newTags.add(it) }
        return DrawerTagCatalog(newTags, newAssignments)
    }

    fun addTagToApp(appKey: String, tag: String): DrawerTagCatalog {
        val normalized = normalizeTag(tag) ?: return this
        return setAppTags(appKey, tagsFor(appKey) + normalized)
    }

    fun removeTagFromApp(appKey: String, tag: String): DrawerTagCatalog {
        val normalized = normalizeTag(tag) ?: return this
        return setAppTags(appKey, tagsFor(appKey) - normalized)
    }

    /** Renames a tag. If the target already exists the old tag is merged into it. */
    fun renameTag(oldName: String, newName: String): DrawerTagCatalog {
        val old = normalizeTag(oldName) ?: return this
        val new = normalizeTag(newName) ?: return this
        if (old == new) return this
        if (new in tags || assignments.values.any { new in it }) {
            return mergeTag(old, new)
        }
        val newTags = tags.map { if (it == old) new else it }
        val newAssignments = assignments.mapValues { (_, values) ->
            if (old in values) (values - old + new) else values
        }
        return DrawerTagCatalog(newTags.distinct(), newAssignments)
    }

    /** Removes a tag from the catalog and from every app. */
    fun deleteTag(tag: String): DrawerTagCatalog {
        val normalized = normalizeTag(tag) ?: return this
        val newTags = tags.filter { it != normalized }
        val newAssignments = assignments.mapNotNull { (key, values) ->
            val remaining = values - normalized
            if (remaining.isEmpty()) null else key to remaining
        }.toMap()
        return DrawerTagCatalog(newTags, newAssignments)
    }

    /** Merges source into target: every app tagged source gets target too; source disappears. */
    fun mergeTag(source: String, target: String): DrawerTagCatalog {
        val from = normalizeTag(source) ?: return this
        val to = normalizeTag(target) ?: return this
        if (from == to) return this
        val newTags = tags.filter { it != from }.toMutableList()
        if (to !in newTags) newTags.add(to)
        val newAssignments = assignments.mapNotNull { (key, values) ->
            if (from !in values) {
                key to values
            } else {
                val merged = values - from + to
                if (merged.isEmpty()) null else key to merged
            }
        }.toMap()
        return DrawerTagCatalog(newTags, newAssignments)
    }

    /** Remaps app keys during backup restore; dropped keys remove those assignments. */
    fun remapAppKeys(transform: (String) -> String?): DrawerTagCatalog {
        val result = LinkedHashMap<String, MutableSet<String>>()
        for ((key, values) in assignments) {
            val mapped = transform(key) ?: continue
            result.getOrPut(mapped) { LinkedHashSet() }.addAll(values)
        }
        return DrawerTagCatalog(tags, result.mapValues { it.value.toSet() })
    }

    fun toJson(): String {
        val root = JSONObject()
        val tagArray = JSONArray()
        tags.forEach(tagArray::put)
        root.put("tags", tagArray)
        val apps = JSONObject()
        assignments.keys.sorted().forEach { key ->
            val array = JSONArray()
            assignments.getValue(key).sorted().forEach(array::put)
            apps.put(key, array)
        }
        root.put("apps", apps)
        return root.toString()
    }

    companion object {
        fun normalizeTag(raw: String?): String? {
            val trimmed = raw?.trim()?.removePrefix("#")?.trim() ?: return null
            if (trimmed.isEmpty()) return null
            val collapsed = trimmed.replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)
            return collapsed.ifEmpty { null }
        }

        fun fromJson(raw: String?): DrawerTagCatalog {
            if (raw.isNullOrBlank()) return DrawerTagCatalog()
            return try {
                val root = JSONObject(raw)
                val tags = LinkedHashSet<String>()
                root.optJSONArray("tags")?.let { array ->
                    for (i in 0 until array.length()) {
                        normalizeTag(array.optString(i))?.let(tags::add)
                    }
                }
                val apps = LinkedHashMap<String, Set<String>>()
                root.optJSONObject("apps")?.let { map ->
                    val keys = map.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val values = LinkedHashSet<String>()
                        map.optJSONArray(key)?.let { array ->
                            for (i in 0 until array.length()) {
                                normalizeTag(array.optString(i))?.let(values::add)
                            }
                        }
                        if (values.isNotEmpty()) {
                            apps[key] = values
                            tags.addAll(values)
                        }
                    }
                }
                DrawerTagCatalog(tags.toList(), apps)
            } catch (_: Throwable) {
                DrawerTagCatalog()
            }
        }
    }
}
