package app.upbox.privacy

import app.upbox.privacy.model.PrivacyPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PrivacyPolicyTest {
    private val apps = listOf("com.bank/.Main#0", "com.maps/.Main#0", "com.notes/.Main#0")
    private val hidden = setOf("com.bank/.Main#0")

    @Test
    fun `hidden app is absent from drawer in all modes`() {
        assertEquals(
            listOf("com.maps/.Main#0", "com.notes/.Main#0"),
            PrivacyPolicy.filterDrawer(apps, hidden),
        )
    }

    @Test
    fun `hidden app is absent from search when privacy screen is enabled`() {
        assertTrue(PrivacyPolicy.blocksHiddenInSearch(true))
        assertFalse(PrivacyPolicy.blocksHiddenInSearch(false))
        assertEquals(
            listOf("com.maps/.Main#0", "com.notes/.Main#0"),
            PrivacyPolicy.filterSearch(apps, hidden, privacyEnabled = true),
        )
        // Without the privacy screen, stock Lawnchair semantics stay untouched.
        assertEquals(apps, PrivacyPolicy.filterSearch(apps, hidden, privacyEnabled = false))
        assertTrue(PrivacyPolicy.isExcludedFromSearch("com.bank/.Main#0", hidden, true))
        assertFalse(PrivacyPolicy.isExcludedFromSearch("com.bank/.Main#0", hidden, false))
    }

    @Test
    fun `hidden app is absent from recents row and suggestions when enabled`() {
        assertEquals(
            listOf("com.maps/.Main#0", "com.notes/.Main#0"),
            PrivacyPolicy.filterPredicted(apps, hidden, privacyEnabled = true),
        )
        assertEquals(apps, PrivacyPolicy.filterPredicted(apps, hidden, privacyEnabled = false))
        assertTrue(PrivacyPolicy.isExcludedFromPrediction("com.bank/.Main#0", hidden, true))
        assertFalse(PrivacyPolicy.isExcludedFromPrediction("com.bank/.Main#0", hidden, false))
        assertFalse(PrivacyPolicy.isExcludedFromPrediction("com.maps/.Main#0", hidden, true))
    }

    @Test
    fun `secret keyword matches trimmed and case insensitive but empty disables it`() {
        assertTrue(PrivacyPolicy.matchesKeyword(" vault ", "Vault"))
        assertTrue(PrivacyPolicy.matchesKeyword("VAULT", "vault"))
        assertFalse(PrivacyPolicy.matchesKeyword("vault2", "vault"))
        assertFalse(PrivacyPolicy.matchesKeyword("anything", ""))
        assertFalse(PrivacyPolicy.matchesKeyword("anything", "   "))
        assertEquals("", PrivacyPolicy.normalizeKeyword(null))
        assertEquals("hidden", PrivacyPolicy.normalizeKeyword("  hidden  "))
    }

    @Test
    fun `secret gesture matches exact configured gesture`() {
        assertTrue(PrivacyPolicy.matchesSecretGesture("SWIPE_DOWN", "SWIPE_DOWN"))
        assertFalse(PrivacyPolicy.matchesSecretGesture("SWIPE_DOWN", "SWIPE_UP"))
        assertFalse(PrivacyPolicy.matchesSecretGesture("", "SWIPE_DOWN"))
        assertFalse(PrivacyPolicy.matchesSecretGesture(null, "SWIPE_DOWN"))
    }
}
