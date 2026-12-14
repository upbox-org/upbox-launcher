/*
 * upbox-launcher backup profile mapping.
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * and extended for manual backup restores.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.upbox.backup.model

/** One user profile that exists on this device. */
data class DeviceProfile(
    val serial: Long,
    val isMain: Boolean,
    val isManaged: Boolean,
)

/**
 * Result of mapping the profile ids stored in a backup to the profiles on this device.
 *
 * [oldToNew] contains the main profile and every non-main profile that could be matched.
 * [droppedProfiles] contains the non-main profiles that have no matching profile here.
 */
data class ProfileMapping(
    val oldMainProfileId: Long,
    val newMainProfileId: Long,
    val oldToNew: Map<Long, Long>,
    val droppedProfiles: Set<Long>,
) {
    fun mapProfile(oldProfileId: Long): Long? = oldToNew[oldProfileId]

    fun isKnown(oldProfileId: Long): Boolean =
        oldProfileId in oldToNew || oldProfileId in droppedProfiles
}

object ProfileMapper {
    /**
     * Maps each non-main backup profile id to an existing profile on this device:
     * 1. an existing non-main profile with the same serial,
     * 2. an ancestral match reported by the platform (Android backup restore),
     * 3. the only managed profile, when exactly one exists,
     * 4. otherwise the profile is dropped.
     *
     * The main backup profile always maps to the device's main profile serial.
     */
    fun resolve(
        oldMainProfileId: Long,
        oldNonMainProfileIds: Collection<Long>,
        existingProfiles: Collection<DeviceProfile>,
        ancestralMatches: Map<Long, Long> = emptyMap(),
    ): ProfileMapping {
        val existing = existingProfiles.distinctBy { it.serial }
        val newMain = existing.firstOrNull { it.isMain }?.serial ?: oldMainProfileId
        val oldToNew = LinkedHashMap<Long, Long>()
        val dropped = LinkedHashSet<Long>()
        oldToNew[oldMainProfileId] = newMain

        val nonMainProfiles = existing.filter { !it.isMain }
        val managedProfiles = nonMainProfiles.filter { it.isManaged }

        oldNonMainProfileIds
            .asSequence()
            .filter { it != oldMainProfileId }
            .distinct()
            .sorted()
            .forEach { oldId ->
                val sameSerial = nonMainProfiles.firstOrNull { it.serial == oldId }
                val ancestral = ancestralMatches[oldId]
                val mapped = when {
                    sameSerial != null -> sameSerial.serial
                    ancestral != null -> ancestral
                    managedProfiles.size == 1 -> managedProfiles.single().serial
                    else -> null
                }
                if (mapped != null) {
                    oldToNew[oldId] = mapped
                } else {
                    dropped += oldId
                }
            }

        return ProfileMapping(oldMainProfileId, newMain, oldToNew, dropped)
    }
}
