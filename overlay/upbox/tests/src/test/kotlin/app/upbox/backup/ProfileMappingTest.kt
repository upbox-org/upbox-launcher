package app.upbox.backup

import app.upbox.backup.model.DeviceProfile
import app.upbox.backup.model.ProfileMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileMappingTest {
    private val main = DeviceProfile(serial = 0, isMain = true, isManaged = false)

    @Test
    fun sameSerialProfileExists() {
        val work = DeviceProfile(serial = 11, isMain = false, isManaged = true)
        val mapping = ProfileMapper.resolve(0, listOf(11), listOf(main, work))

        assertEquals(11L, mapping.oldToNew[11L])
        assertTrue(mapping.droppedProfiles.isEmpty())
    }

    @Test
    fun singleManagedProfileFallback() {
        val work = DeviceProfile(serial = 20, isMain = false, isManaged = true)
        val mapping = ProfileMapper.resolve(0, listOf(11), listOf(main, work))

        assertEquals(20L, mapping.oldToNew[11L])
        assertTrue(mapping.droppedProfiles.isEmpty())
    }

    @Test
    fun noManagedProfileDropsWorkProfile() {
        val mapping = ProfileMapper.resolve(0, listOf(11), listOf(main))

        assertFalse(11L in mapping.oldToNew)
        assertEquals(setOf(11L), mapping.droppedProfiles)
    }

    @Test
    fun multipleManagedProfilesNeedSameSerial() {
        val workA = DeviceProfile(serial = 20, isMain = false, isManaged = true)
        val workB = DeviceProfile(serial = 21, isMain = false, isManaged = true)
        val mapping = ProfileMapper.resolve(0, listOf(11, 21), listOf(main, workA, workB))

        assertEquals(21L, mapping.oldToNew[21L])
        assertFalse(11L in mapping.oldToNew)
        assertEquals(setOf(11L), mapping.droppedProfiles)
    }

    @Test
    fun mainProfileMapsToDeviceMainAndAncestralMatchIsKept() {
        val mapping = ProfileMapper.resolve(
            oldMainProfileId = 5,
            oldNonMainProfileIds = listOf(12),
            existingProfiles = listOf(DeviceProfile(serial = 3, isMain = true, isManaged = false)),
            ancestralMatches = mapOf(12L to 30L),
        )

        assertEquals(3L, mapping.oldToNew[5L])
        assertEquals(30L, mapping.oldToNew[12L])
        assertTrue(mapping.droppedProfiles.isEmpty())
    }
}
