package app.upbox.nogoogle

import app.upbox.nogoogle.model.NoGoogleDefaults
import app.upbox.nogoogle.model.NoGoogleModes
import app.upbox.nogoogle.model.NoGoogleStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoGooglePolicyTest {
    @Test
    fun searchDefaultIsBraveAndRemoteGoogleIsIgnored() {
        assertEquals("brave", NoGoogleDefaults.resolveDefault(null, "brave"))
        assertEquals("brave", NoGoogleDefaults.resolveDefault("google", "brave"))
        assertEquals("brave", NoGoogleDefaults.resolveDefault("", ""))
        assertEquals("duckduckgo", NoGoogleDefaults.resolveDefault("duckduckgo", "brave"))
    }

    @Test
    fun braveSearchUrlEncodesQuery() {
        assertEquals(
            "https://search.brave.com/search?q=hello%20world",
            NoGoogleDefaults.braveSearchUrl("hello world"),
        )
        assertEquals(
            "https://search.brave.com/search?q=a%26b",
            NoGoogleDefaults.braveSearchUrl("a&b"),
        )
    }

    @Test
    fun marketUriUsesDetailsIdAndAnyInstalledStore() {
        assertEquals("market://details?id=org.fdroid.fdroid", NoGoogleStore.marketDetailsUri("org.fdroid.fdroid"))
        assertEquals(
            "org.fdroid.fdroid",
            NoGoogleStore.resolveMarketHandler("org.fdroid.fdroid") { uri ->
                if (uri == "market://details?id=org.fdroid.fdroid") "org.fdroid.fdroid" else null
            },
        )
        assertEquals(
            "com.aurora.store",
            NoGoogleStore.resolveMarketHandler("com.example.app") { "com.aurora.store" },
        )
        assertNull(NoGoogleStore.resolveMarketHandler("com.example.app") { null })
    }

    @Test
    fun storeActionsAreHiddenWithoutMarketHandler() {
        assertTrue(NoGoogleStore.canOpenMarket("org.fdroid.fdroid"))
        assertFalse(NoGoogleStore.canOpenMarket(null))
        assertFalse(NoGoogleStore.canOpenMarket(""))

        assertTrue(NoGoogleStore.showDownloadAction(downloadable = true, appInstalled = false, marketAvailable = true))
        assertFalse(NoGoogleStore.showDownloadAction(downloadable = true, appInstalled = false, marketAvailable = false))
        assertFalse(NoGoogleStore.showDownloadAction(downloadable = true, appInstalled = true, marketAvailable = true))
        assertFalse(NoGoogleStore.showDownloadAction(downloadable = false, appInstalled = false, marketAvailable = true))

        assertFalse(NoGoogleStore.showProvider(isAppOnly = true, appInstalled = false, marketAvailable = false))
        assertTrue(NoGoogleStore.showProvider(isAppOnly = true, appInstalled = false, marketAvailable = true))
        assertTrue(NoGoogleStore.showProvider(isAppOnly = true, appInstalled = true, marketAvailable = false))
        assertTrue(NoGoogleStore.showProvider(isAppOnly = false, appInstalled = false, marketAvailable = false))
    }

    @Test
    fun googleModesAndLensAreHiddenWithoutTheirApp() {
        assertTrue(NoGoogleModes.showGoogleMode(requiredAppInstalled = true))
        assertFalse(NoGoogleModes.showGoogleMode(requiredAppInstalled = false))
        assertTrue(NoGoogleModes.showLens(lensInstalled = true))
        assertFalse(NoGoogleModes.showLens(lensInstalled = false))
    }
}
