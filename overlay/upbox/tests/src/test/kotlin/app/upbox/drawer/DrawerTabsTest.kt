// upbox: JVM tests for custom drawer tabs, filtering and the mixed personal/work list.
package app.upbox.drawer

import app.upbox.drawer.model.CustomTab
import app.upbox.drawer.model.DrawerApp
import app.upbox.drawer.model.DrawerTabFilter
import app.upbox.drawer.model.DrawerTabKind
import app.upbox.drawer.model.DrawerTagCatalog
import app.upbox.drawer.model.DrawerTabs
import app.upbox.drawer.model.DrawerTabsConfig
import app.upbox.drawer.model.TabMatchMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DrawerTabsTest {
    private val personalBank = "com.example.bank/.Main#0"
    private val personalTools = "com.example.tools/.Main#0"
    private val workMail = "com.example.mail/.Main#10"
    private val workTools = "com.example.tools/.Main#10"
    private val privateApp = "com.example.private/.Main#11"

    private val apps = listOf(
        DrawerApp(personalBank),
        DrawerApp(personalTools),
        DrawerApp(workMail, isWork = true),
        DrawerApp(workTools, isWork = true),
        DrawerApp(privateApp, isPrivate = true),
    )

    private val tags = DrawerTagCatalog()
        .addTagToApp(personalBank, "bank")
        .addTagToApp(personalBank, "finance")
        .addTagToApp(personalTools, "tools")
        .addTagToApp(workMail, "work")
        .addTagToApp(workTools, "tools")
        .addTagToApp(workTools, "work")

    private val toolsByAny = CustomTab(
        id = "tools",
        title = "Tools",
        mode = TabMatchMode.TAGS_ANY,
        tags = listOf("tools"),
    )
    private val financeAndBank = CustomTab(
        id = "banking-tools",
        title = "Banking",
        mode = TabMatchMode.TAGS_ALL,
        tags = listOf("bank", "finance"),
    )
    private val manual = CustomTab(
        id = "manual",
        title = "Picked",
        mode = TabMatchMode.MANUAL,
        appKeys = listOf(personalBank, workMail),
    )

    @Test
    fun stockWithoutWorkProfileHasNoTabsAndWorkingProfileHasPersonalAndWork() {
        assertTrue(DrawerTabs.activeTabs(DrawerTabsConfig(), hasWorkProfile = false).isEmpty())
        assertFalse(DrawerTabs.isDynamicMode(DrawerTabsConfig(), hasWorkProfile = false))

        val tabs = DrawerTabs.activeTabs(DrawerTabsConfig(), hasWorkProfile = true)
        assertEquals(listOf(DrawerTabKind.PERSONAL, DrawerTabKind.WORK), tabs.map { it.kind })
        assertFalse(DrawerTabs.isDynamicMode(DrawerTabsConfig(), hasWorkProfile = true))
    }

    @Test
    fun customTabsAddAllAndKeepPersonalWorkWhenAWorkProfileExists() {
        val config = DrawerTabsConfig(customTabs = listOf(toolsByAny))
        val tabs = DrawerTabs.activeTabs(config, hasWorkProfile = true)

        assertEquals(
            listOf(DrawerTabKind.ALL, DrawerTabKind.PERSONAL, DrawerTabKind.WORK, DrawerTabKind.CUSTOM),
            tabs.map { it.kind },
        )
        assertEquals("All", tabs.first().title)
        assertEquals("Tools", tabs.last().title)
        assertTrue(DrawerTabs.isDynamicMode(config, hasWorkProfile = true))
    }

    @Test
    fun customTabsWithoutWorkProfileShowAllAndTheCustomTabsInOrder() {
        val config = DrawerTabsConfig(
            customTabs = listOf(
                manual,
                toolsByAny.copy(enabled = false),
                financeAndBank,
            ),
        )
        val tabs = DrawerTabs.activeTabs(config, hasWorkProfile = false)

        assertEquals(listOf("all", "manual", "banking-tools"), tabs.map { it.id })
        assertEquals(DrawerTabKind.ALL, tabs.first().kind)
    }

    @Test
    fun allTabIsAlwaysAvailableInMixedAndCustomModes() {
        val mixed = DrawerTabsConfig(mixedList = true)
        assertEquals(listOf(DrawerTabKind.ALL), DrawerTabs.activeTabs(mixed, true).map { it.kind })
        assertTrue(DrawerTabs.isDynamicMode(mixed, hasWorkProfile = true))

        val withCustom = mixed.copy(customTabs = listOf(toolsByAny))
        assertEquals(
            listOf("all", "tools"),
            DrawerTabs.activeTabs(withCustom, hasWorkProfile = true).map { it.id },
        )
        // The mixed switch does not create a tab bar without a work profile.
        assertTrue(DrawerTabs.activeTabs(mixed, hasWorkProfile = false).isEmpty())
    }

    @Test
    fun mixedListReplacesPersonalAndWorkTabsAndKeepsThePauseButtonAvailable() {
        val config = DrawerTabsConfig(mixedList = true)
        val all = DrawerTabs.activeTabs(config, hasWorkProfile = true).single()

        assertTrue(DrawerTabs.showsWorkUtility(all, hasWorkProfile = true))
        assertTrue(DrawerTabs.tabIncludesWorkApps(all, hasWorkProfile = true))
        assertTrue(DrawerTabs.showsWorkBadge(all))

        val personal = DrawerTabs.personalTab()
        val work = DrawerTabs.workTab()
        assertFalse(DrawerTabs.showsWorkUtility(personal, hasWorkProfile = true))
        assertTrue(DrawerTabs.showsWorkUtility(work, hasWorkProfile = true))
        assertFalse(DrawerTabs.showsWorkUtility(all, hasWorkProfile = false))
        assertFalse(DrawerTabs.showsWorkBadge(work))
        assertTrue(DrawerTabs.showsWorkBadge(toolsByAny.let { DrawerTabs.activeTabs(DrawerTabsConfig(listOf(it)), true).last() }))
    }

    @Test
    fun mixedAllListContainsBothProfilesAndMarksWorkAppsForBadges() {
        val all = DrawerTabs.activeTabs(DrawerTabsConfig(mixedList = true), true).single()
        val result = DrawerTabFilter.filter(all, apps, tags, hasWorkProfile = true)

        assertEquals(
            listOf(personalBank, personalTools, workMail, workTools),
            result.map { it.key },
        )
        assertTrue(result.any { it.isWork })
        assertTrue(DrawerTabs.showsWorkBadge(all))
    }

    @Test
    fun mixedListHidesWorkAppsWhileTheWorkProfileIsPaused() {
        val all = DrawerTabs.activeTabs(DrawerTabsConfig(mixedList = true), true).single()
        val result = DrawerTabFilter.filter(
            all,
            apps,
            tags,
            hasWorkProfile = true,
            workAppsVisible = false,
        )

        assertEquals(listOf(personalBank, personalTools), result.map { it.key })
    }

    @Test
    fun personalAndWorkTabsKeepProfilesSeparate() {
        val personal = DrawerTabs.personalTab()
        val work = DrawerTabs.workTab()

        assertEquals(
            listOf(personalBank, personalTools),
            DrawerTabFilter.filter(personal, apps, tags, true).map { it.key },
        )
        assertEquals(
            listOf(workMail, workTools),
            DrawerTabFilter.filter(work, apps, tags, true).map { it.key },
        )
    }

    @Test
    fun tagAnyMatchesOneTagAndTagAllRequiresEveryTag() {
        val any = DrawerTabs.activeTabs(
            DrawerTabsConfig(customTabs = listOf(toolsByAny)),
            hasWorkProfile = true,
        ).last()
        assertEquals(
            listOf(personalTools, workTools),
            DrawerTabFilter.filter(any, apps, tags, true).map { it.key },
        )

        val all = DrawerTabs.activeTabs(
            DrawerTabsConfig(customTabs = listOf(financeAndBank)),
            hasWorkProfile = true,
        ).last()
        assertEquals(
            listOf(personalBank),
            DrawerTabFilter.filter(all, apps, tags, true).map { it.key },
        )
    }

    @Test
    fun tagTabsWithoutTagsMatchNothing() {
        val empty = CustomTab(id = "empty", title = "Empty", mode = TabMatchMode.TAGS_ANY)
        val tab = DrawerTabs.activeTabs(DrawerTabsConfig(customTabs = listOf(empty)), false).last()

        assertTrue(DrawerTabFilter.filter(tab, apps, tags, false).isEmpty())
    }

    @Test
    fun customTabsCombineBothProfilesAndWorkAppsKeepTheirBadge() {
        val tab = DrawerTabs.activeTabs(
            DrawerTabsConfig(customTabs = listOf(toolsByAny)),
            hasWorkProfile = true,
        ).last()
        val result = DrawerTabFilter.filter(tab, apps, tags, hasWorkProfile = true)

        assertEquals(listOf(personalTools, workTools), result.map { it.key })
        assertTrue(result.any { it.isWork })
        assertTrue(DrawerTabs.showsWorkBadge(tab))
    }

    @Test
    fun manualAppListMatchesExactComponentKeysFromBothProfiles() {
        val tab = DrawerTabs.activeTabs(
            DrawerTabsConfig(customTabs = listOf(manual)),
            hasWorkProfile = true,
        ).last()
        val result = DrawerTabFilter.filter(tab, apps, tags, hasWorkProfile = true)

        assertEquals(listOf(personalBank, workMail), result.map { it.key })
    }

    @Test
    fun tabBarIsHiddenForZeroOrOneVisibleTabsAndShownForTwoOrMore() {
        val mixed = DrawerTabsConfig(mixedList = true)
        // Mixed list with no custom tabs has only the All tab.
        assertFalse(DrawerTabs.shouldShowTabBar(mixed, hasWorkProfile = true, hasWorkApps = true))
        // Single-profile device without custom tabs has no tabs.
        assertFalse(DrawerTabs.shouldShowTabBar(DrawerTabsConfig(), hasWorkProfile = false, hasWorkApps = false))
        // Disabled custom tabs do not add a visible tab.
        val disabled = DrawerTabsConfig(
            mixedList = true,
            customTabs = listOf(toolsByAny.copy(enabled = false)),
        )
        assertFalse(DrawerTabs.shouldShowTabBar(disabled, hasWorkProfile = true, hasWorkApps = true))
        assertFalse(
            DrawerTabs.shouldShowTabBar(
                DrawerTabsConfig(customTabs = listOf(toolsByAny.copy(enabled = false))),
                hasWorkProfile = false,
                hasWorkApps = false,
            ),
        )
        // Stock work profile keeps its two Personal/Work tabs.
        assertTrue(DrawerTabs.shouldShowTabBar(DrawerTabsConfig(), hasWorkProfile = true, hasWorkApps = true))
        // Mixed or single-profile lists with one enabled custom tab have All plus the custom tab.
        val withCustom = mixed.copy(customTabs = listOf(toolsByAny))
        assertTrue(DrawerTabs.shouldShowTabBar(withCustom, hasWorkProfile = true, hasWorkApps = true))
        assertTrue(
            DrawerTabs.shouldShowTabBar(
                DrawerTabsConfig(customTabs = listOf(toolsByAny)),
                hasWorkProfile = false,
                hasWorkApps = false,
            ),
        )
        // Stock work profile without work apps keeps the stock hidden tab bar.
        assertFalse(DrawerTabs.shouldShowTabBar(DrawerTabsConfig(), hasWorkProfile = true, hasWorkApps = false))
    }

    @Test
    fun hiddenTabsAreExcludedButStayInConfig() {
        val config = DrawerTabsConfig(
            customTabs = listOf(toolsByAny.copy(enabled = false)),
        )
        val tabs = DrawerTabs.activeTabs(config, hasWorkProfile = true)

        assertEquals(listOf(DrawerTabKind.PERSONAL, DrawerTabKind.WORK), tabs.map { it.kind })
        assertFalse(DrawerTabs.isDynamicMode(config, hasWorkProfile = true))
    }

    @Test
    fun tagRenameDeleteAndMergeUpdateTabReferences() {
        val config = app.upbox.drawer.model.DrawerOrgConfig(
            tags = DrawerTagCatalog().addTagToApp(personalTools, "tools"),
            tabs = DrawerTabsConfig(customTabs = listOf(toolsByAny)),
        )
        val renamed = config.renameTag("tools", "utilities")
        assertEquals(listOf("utilities"), renamed.tabs.customTabs.single().tags)
        assertEquals(setOf("utilities"), renamed.tags.tagsFor(personalTools))

        val merged = renamed.mergeTag("utilities", "work")
        assertEquals(listOf("work"), merged.tabs.customTabs.single().tags)

        val deleted = config.deleteTag("tools")
        assertTrue(deleted.tabs.customTabs.single().tags.isEmpty())
    }

    @Test
    fun tabsJsonRoundTripKeepsModeOrderVisibilityAndManualKeys() {
        val config = DrawerTabsConfig(
            customTabs = listOf(toolsByAny, financeAndBank, manual.copy(enabled = false)),
            mixedList = true,
        )
        val restored = DrawerTabsConfig.fromJson(config.toJson(), mixedList = true)

        assertEquals(config, restored)
    }
}
