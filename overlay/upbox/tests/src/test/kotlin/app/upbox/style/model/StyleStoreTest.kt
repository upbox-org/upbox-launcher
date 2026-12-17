package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StyleStoreTest {

    private class FakeKeyValue : StyleKeyValue {
        val values = mutableMapOf<String, Any>()

        override fun contains(key: String): Boolean = values.containsKey(key)
        override fun getString(key: String): String? = values[key] as? String
        override fun getInt(key: String, defaultValue: Int): Int =
            values[key] as? Int ?: defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float =
            values[key] as? Float ?: defaultValue

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] as? Boolean ?: defaultValue

        override fun putString(key: String, value: String) {
            values[key] = value
        }

        override fun putInt(key: String, value: Int) {
            values[key] = value
        }

        override fun putFloat(key: String, value: Float) {
            values[key] = value
        }

        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    @Test
    fun `empty preferences are stock defaults`() {
        val config = StyleStore(FakeKeyValue()).read()

        assertEquals(StyleConfig.DEFAULT, config)
        // Folder icon: no colour override, no border, stock shape and grid preview.
        assertNull(config.folder.iconBackgroundColor)
        assertFalse(config.folder.iconBorderEnabled)
        assertEquals(FolderIconShapeKeys.DEFAULT, config.folder.iconShape)
        assertEquals(FolderPreviewStyle.GRID, config.folder.previewStyle)
        assertNull(config.folder.openBackgroundColor)
        assertFalse(config.folder.openBorderEnabled)
        assertEquals(FolderOpenShape.ROUNDED_SQUARE, config.folder.openShape)
        assertNull(config.folder.openTextColor)
        // Labels: dock labels keep the existing Lawnchair toggle; no hidden folders.
        assertFalse(config.labels.hideDockLabels)
        assertTrue(config.labels.hiddenFolderIds.isEmpty())
        // Badge: default is the stock Lawnchair dot; circle shape, colours/border stay stock.
        assertEquals(BadgeMode.DOT, config.badge.mode)
        assertEquals(BadgeShape.CIRCLE, config.badge.shape)
        assertEquals(BadgeBackgroundSource.STOCK, config.badge.backgroundSource)
        assertFalse(config.badge.borderEnabled)
        assertNull(config.badge.numberColor)
    }

    @Test
    fun `all styling fields survive a round trip`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        val config = StyleConfig(
            folder = FolderStyleConfig(
                iconBackgroundColor = 0x00000000,
                iconBorderEnabled = true,
                iconBorderColor = 0xFF00E5FF.toInt(),
                iconBorderWidthDp = 3.5f,
                iconShape = "teardrop",
                previewStyle = FolderPreviewStyle.STACK,
                openBackgroundColor = 0x80112233.toInt(),
                openBorderEnabled = true,
                openBorderColor = 0xFFFF00AA.toInt(),
                openBorderWidthDp = 2.5f,
                openShape = FolderOpenShape.OVAL,
                openTextColor = 0xFF102030.toInt(),
            ),
            labels = LabelStyleConfig(
                hideDockLabels = true,
                hiddenFolderIds = setOf(4, 17),
            ),
            badge = BadgeStyleConfig(
                mode = BadgeMode.NUMBER,
                shape = BadgeShape.PILL,
                backgroundSource = BadgeBackgroundSource.APP_ICON,
                backgroundColor = 0x7F112233,
                borderEnabled = true,
                borderColor = 0xFFFFFF00.toInt(),
                borderWidthDp = 4f,
                numberColor = 0xFFCCFF00.toInt(),
            ),
        )

        store.write(config)

        assertEquals(config, store.read())
        assertTrue(backend.values.keys.all { it.startsWith("upbox_") })
    }

    @Test
    fun `transparent colour is a real override and stock reset removes it`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        store.write(
            StyleConfig(
                folder = FolderStyleConfig(iconBackgroundColor = 0x00000000),
                badge = BadgeStyleConfig(
                    backgroundSource = BadgeBackgroundSource.CUSTOM,
                    backgroundColor = 0x00000000,
                ),
            ),
        )
        val transparent = store.read()
        assertEquals(0, transparent.folder.iconBackgroundColor)
        assertEquals(0, transparent.badge.backgroundColor)

        store.reset()

        val stock = store.read()
        assertNull(stock.folder.iconBackgroundColor)
        assertEquals(StyleConfig.DEFAULT, stock)
        assertTrue(backend.values.isEmpty())
    }

    @Test
    fun `unknown stored enum values fall back to stock`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_FOLDER_SHAPE, "triangle")
        backend.putString(StyleStore.KEY_FOLDER_ICON_SHAPE, "triangle")
        backend.putString(StyleStore.KEY_FOLDER_OPEN_SHAPE, "hexagon")
        backend.putString(StyleStore.KEY_FOLDER_PREVIEW_STYLE, "carousel")
        backend.putString(StyleStore.KEY_BADGE_CONTENT, "star")
        backend.putString(StyleStore.KEY_BADGE_SHAPE, "triangle")
        backend.putString(StyleStore.KEY_BADGE_BG_SOURCE, "rainbow")

        val config = StyleStore(backend).read()

        assertEquals(FolderIconShapeKeys.DEFAULT, config.folder.iconShape)
        assertEquals(FolderOpenShape.ROUNDED_SQUARE, config.folder.openShape)
        assertEquals(FolderPreviewStyle.GRID, config.folder.previewStyle)
        assertEquals(BadgeMode.DOT, config.badge.mode)
        assertEquals(BadgeShape.CIRCLE, config.badge.shape)
        assertEquals(BadgeBackgroundSource.STOCK, config.badge.backgroundSource)
    }

    @Test
    fun `closed and opened folder shapes resolve independently`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        store.write(
            StyleConfig(
                folder = FolderStyleConfig(
                    iconShape = FolderIconShapeKeys.FOLLOW_APP_ICON,
                    openShape = FolderOpenShape.CIRCLE,
                ),
            ),
        )
        assertEquals(FolderIconShapeKeys.FOLLOW_APP_ICON, store.read().folder.iconShape)
        assertEquals(FolderOpenShape.CIRCLE, store.read().folder.openShape)

        store.write(StyleConfig(folder = FolderStyleConfig(iconShape = "sharpSquare")))
        val next = store.read().folder
        assertEquals("sharpSquare", next.iconShape)
        assertEquals(FolderOpenShape.ROUNDED_SQUARE, next.openShape)
        assertEquals("sharpSquare", backend.getString(StyleStore.KEY_FOLDER_ICON_SHAPE))
        assertEquals("rounded_square", backend.getString(StyleStore.KEY_FOLDER_OPEN_SHAPE))
    }

    @Test
    fun `legacy folder shape values migrate into closed and opened shapes`() {
        val cases = listOf(
            Triple("circle", "circle", FolderOpenShape.CIRCLE),
            Triple("rounded_square", "roundedSquare", FolderOpenShape.ROUNDED_SQUARE),
            Triple("square", "sharpSquare", FolderOpenShape.SQUARE),
            Triple("follow_icon", FolderIconShapeKeys.FOLLOW_APP_ICON, FolderOpenShape.ROUNDED_SQUARE),
            Triple("stock", "system", FolderOpenShape.ROUNDED_SQUARE),
        )
        for ((legacy, expectedClosed, expectedOpen) in cases) {
            val backend = FakeKeyValue()
            backend.putString(StyleStore.KEY_FOLDER_SHAPE, legacy)
            val store = StyleStore(backend)

            assertTrue(store.migrateFolderStyle(null, null, null))
            val folder = store.read().folder
            assertEquals(expectedClosed, folder.iconShape, "closed for $legacy")
            assertEquals(expectedOpen, folder.openShape, "opened for $legacy")
            assertTrue(backend.getBoolean(StyleStore.KEY_FOLDER_STYLE_MIGRATED, false))
            assertEquals(legacy, backend.getString(StyleStore.KEY_FOLDER_SHAPE))
        }
    }

    @Test
    fun `migration respects legacy upbox shape over Lawnchair shape and maps open shape`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_FOLDER_SHAPE, "circle")
        val store = StyleStore(backend)

        assertTrue(store.migrateFolderStyle(legacyLawnchairShape = "teardrop", null, null))
        val folder = store.read().folder
        assertEquals("circle", folder.iconShape)
        assertEquals(FolderOpenShape.CIRCLE, folder.openShape)
    }

    @Test
    fun `migration imports Lawnchair folder shape and custom shape when no upbox shape exists`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)

        assertTrue(store.migrateFolderStyle(legacyLawnchairShape = "teardrop", null, null))
        assertEquals("teardrop", store.read().folder.iconShape)
        assertEquals(FolderOpenShape.ROUNDED_SQUARE, store.read().folder.openShape)

        val custom = FakeKeyValue()
        val customStore = StyleStore(custom)
        val customShape = "v1|arc,0.5,0.5|arc,0.5,0.5|arc,0.5,0.5|arc,0.5,0.5"
        assertTrue(customStore.migrateFolderStyle(customShape, null, null))
        assertEquals(customShape, customStore.read().folder.iconShape)
        assertEquals("v1|", customStore.read().folder.iconShape.substring(0, 3))
    }

    @Test
    fun `migration does not overwrite new keys and keeps Lawnchair colours separate`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_FOLDER_SHAPE, "square")
        backend.putString(StyleStore.KEY_FOLDER_ICON_SHAPE, "heart")
        backend.putString(StyleStore.KEY_FOLDER_OPEN_SHAPE, "oval")
        backend.putInt(StyleStore.KEY_FOLDER_ICON_BG_COLOR, 0xFF112233.toInt())
        val store = StyleStore(backend)

        assertTrue(
            store.migrateFolderStyle(
                legacyLawnchairShape = "circle",
                legacyLawnchairIconColor = 0xAA445566.toInt(),
                legacyLawnchairOpenColor = 0xBB778899.toInt(),
            ),
        )
        val folder = store.read().folder
        assertEquals("heart", folder.iconShape)
        assertEquals(FolderOpenShape.OVAL, folder.openShape)
        assertEquals(0xFF112233.toInt(), folder.iconBackgroundColor)
        assertEquals(0xBB778899.toInt(), folder.openBackgroundColor)
    }

    @Test
    fun `migration fills missing background colours with Lawnchair values and runs once`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)

        assertTrue(
            store.migrateFolderStyle(
                legacyLawnchairShape = "squircle",
                legacyLawnchairIconColor = 0x80123456.toInt(),
                legacyLawnchairOpenColor = 0xCC654321.toInt(),
            ),
        )
        val folder = store.read().folder
        assertEquals("squircle", folder.iconShape)
        assertEquals(0x80123456.toInt(), folder.iconBackgroundColor)
        assertEquals(0xCC654321.toInt(), folder.openBackgroundColor)

        assertFalse(store.migrateFolderStyle("circle", 0xFF000000.toInt(), 0xFF000000.toInt()))
        assertEquals("squircle", store.read().folder.iconShape)
    }

    @Test
    fun `folder reset stays reset and does not re-run legacy migration`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_FOLDER_SHAPE, "square")
        val store = StyleStore(backend)
        assertTrue(store.migrateFolderStyle("teardrop", null, null))

        store.reset()
        assertFalse(store.migrateFolderStyle("teardrop", null, null))
        val folder = store.read().folder
        assertEquals(FolderIconShapeKeys.DEFAULT, folder.iconShape)
        assertEquals(FolderOpenShape.ROUNDED_SQUARE, folder.openShape)
    }

    @Test
    fun `shape key validation accepts built-ins and custom shapes`() {
        assertTrue(FolderIconShapeKeys.isValid(FolderIconShapeKeys.FOLLOW_APP_ICON))
        assertTrue(FolderIconShapeKeys.isValid("sharpSquare"))
        assertTrue(FolderIconShapeKeys.isValid("teardrop"))
        assertTrue(FolderIconShapeKeys.isValid("v1|arc,0.5,0.5|arc,0.5,0.5|arc,0.5,0.5|arc,0.5,0.5"))
        assertFalse(FolderIconShapeKeys.isValid(null))
        assertFalse(FolderIconShapeKeys.isValid("triangle"))
        assertEquals(FolderIconShapeKeys.DEFAULT, FolderIconShapeKeys.sanitize("triangle"))
        assertEquals("sharpSquare", FolderStyleMigration.mapLegacyClosedShape("square", "circle"))
        assertEquals(FolderOpenShape.SQUARE, FolderStyleMigration.mapLegacyOpenShape("square"))
    }

    @Test
    fun `per folder hidden labels are persisted and toggled independently`() {
        val store = StyleStore(FakeKeyValue())

        store.setFolderLabelHidden(12, true)
        store.setFolderLabelHidden(7, true)
        assertTrue(store.isFolderLabelHidden(12))
        assertTrue(store.isFolderLabelHidden(7))
        assertFalse(store.isFolderLabelHidden(9))

        store.setFolderLabelHidden(12, false)
        assertFalse(store.isFolderLabelHidden(12))
        assertEquals(setOf(7), store.readHiddenFolderIds())
    }

    @Test
    fun `invalid hidden folder ids are ignored`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_HIDDEN_FOLDER_IDS, "0,-3,4,bad, 4,8")

        assertEquals(setOf(4, 8), StyleStore(backend).readHiddenFolderIds())
    }

    @Test
    fun `border colours persist for folder icon and opened folder`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        val initial = FolderStyleConfig(
            iconBorderEnabled = true,
            iconBorderColor = FolderStyleConfig.DEFAULT_BORDER_COLOR,
            openBorderEnabled = true,
            openBorderColor = FolderStyleConfig.DEFAULT_BORDER_COLOR,
        )
        store.write(StyleConfig(folder = initial))

        val iconColor = 0xFF00E5FF.toInt()
        val openColor = 0xFFFF00AA.toInt()
        store.write(
            StyleConfig(
                folder = initial.copy(
                    iconBorderColor = iconColor,
                    openBorderColor = openColor,
                ),
            ),
        )

        val read = store.read().folder
        assertEquals(iconColor, read.iconBorderColor)
        assertEquals(openColor, read.openBorderColor)
        assertEquals(iconColor, backend.getInt(StyleStore.KEY_FOLDER_ICON_BORDER_COLOR, 0))
        assertEquals(openColor, backend.getInt(StyleStore.KEY_FOLDER_OPEN_BORDER_COLOR, 0))
    }

    @Test
    fun `per folder preview styles resolve with global fallback`() {
        val folder = FolderStyleConfig(
            previewStyle = FolderPreviewStyle.STACK,
            previewStyleOverrides = mapOf(
                10 to FolderPreviewStyle.GRID,
                11 to FolderPreviewStyle.FIRST_APP,
            ),
        )

        assertEquals(FolderPreviewStyle.GRID, folder.previewStyleFor(10))
        assertEquals(FolderPreviewStyle.FIRST_APP, folder.previewStyleFor(11))
        assertEquals(FolderPreviewStyle.STACK, folder.previewStyleFor(12))
        assertEquals(FolderPreviewStyle.STACK, folder.previewStyleFor(0))

        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        store.write(StyleConfig(folder = folder))
        assertEquals(folder.previewStyleOverrides, store.read().folder.previewStyleOverrides)
        assertEquals(
            "10:grid,11:first_app",
            backend.getString(StyleStore.KEY_FOLDER_PREVIEW_STYLE_OVERRIDES),
        )

        val resetToGlobal = folder.withPreviewStyle(10, null)
        assertNull(resetToGlobal.previewStyleOverrides[10])
        assertEquals(FolderPreviewStyle.STACK, resetToGlobal.previewStyleFor(10))
        assertEquals(FolderPreviewStyle.GRID, resetToGlobal.withPreviewStyle(12, FolderPreviewStyle.GRID)
            .previewStyleFor(12))
    }

    @Test
    fun `invalid per folder preview overrides are ignored`() {
        val backend = FakeKeyValue()
        backend.putString(
            StyleStore.KEY_FOLDER_PREVIEW_STYLE_OVERRIDES,
            "0:grid,-3:stack,4:first_app,5:unknown,bad,7:stack",
        )

        val overrides = StyleStore(backend).read().folder.previewStyleOverrides
        assertEquals(
            mapOf(4 to FolderPreviewStyle.FIRST_APP, 7 to FolderPreviewStyle.STACK),
            overrides,
        )
    }

    @Test
    fun `preview style changes propagate to resolved layout immediately`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        fun placementFor(folderId: Int = 7) =
            FolderPreviewLayout.placement(
                style = store.read().folder.previewStyleFor(folderId),
                index = 0,
                count = 3,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            )

        store.write(StyleConfig(folder = FolderStyleConfig(previewStyle = FolderPreviewStyle.GRID)))
        assertNull(placementFor(7))

        store.write(StyleConfig(folder = FolderStyleConfig(previewStyle = FolderPreviewStyle.STACK)))
        val stack = assertNotNull(placementFor(7))
        assertEquals(0.68f, stack.scale, 0.001f)

        store.write(
            StyleConfig(
                folder = FolderStyleConfig(
                    previewStyle = FolderPreviewStyle.STACK,
                    previewStyleOverrides = mapOf(7 to FolderPreviewStyle.FIRST_APP),
                ),
            ),
        )
        val firstApp = assertNotNull(placementFor(7))
        assertEquals(0.78f, firstApp.scale, 0.001f)
        assertEquals(11f, firstApp.transX, 0.001f)

        store.write(StyleConfig(folder = FolderStyleConfig(previewStyle = FolderPreviewStyle.GRID)))
        assertNull(placementFor(7))
    }

    @Test
    fun `grid preview delegates to stock layout`() {
        assertNull(
            FolderPreviewLayout.placement(
                style = FolderPreviewStyle.GRID,
                index = 0,
                count = 4,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            ),
        )
    }

    @Test
    fun `first app only draws one centered icon`() {
        val first = assertNotNull(
            FolderPreviewLayout.placement(
                style = FolderPreviewStyle.FIRST_APP,
                index = 0,
                count = 4,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            ),
        )
        assertFalse(first.hidden)
        assertEquals(first.transX, first.transY)
        assertEquals(11f, first.transX, 0.001f) // (100 - 78) / 2
        assertEquals(0.78f, first.scale, 0.001f)

        val second = assertNotNull(
            FolderPreviewLayout.placement(
                style = FolderPreviewStyle.FIRST_APP,
                index = 1,
                count = 4,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            ),
        )
        assertTrue(second.hidden)
        assertEquals(50f, second.transX + second.scale * 50f, 0.001f)
        assertEquals(50f, second.transY + second.scale * 50f, 0.001f)
    }

    @Test
    fun `hidden preview items beyond maxNumItems stay hidden and centered`() {
        for (styleAndMax in listOf(
            FolderPreviewStyle.STACK to 3,
            FolderPreviewStyle.FIRST_APP to 1,
        )) {
            val (style, maxVisible) = styleAndMax
            for (index in 0 until 4) {
                val placement = assertNotNull(
                    FolderPreviewLayout.placement(
                        style = style,
                        index = index,
                        count = 4,
                        availableSpace = 200f,
                        intrinsicIconSize = 100f,
                        rtl = false,
                    ),
                )
                assertEquals(index >= maxVisible, placement.hidden)
                if (placement.hidden) {
                    // Hidden items are not drawn and their animation anchor is the preview center.
                    assertEquals(100f, placement.transX + placement.scale * 50f, 0.001f)
                    assertEquals(100f, placement.transY + placement.scale * 50f, 0.001f)
                    assertEquals(0.88f, placement.scale, 0.001f)
                }
            }
        }
        for (index in 1 until 4) {
            val hidden = assertNotNull(
                FolderPreviewLayout.placement(
                    style = FolderPreviewStyle.FIRST_APP,
                    index = index,
                    count = 2,
                    availableSpace = 100f,
                    intrinsicIconSize = 100f,
                    rtl = false,
                ),
            )
            assertTrue(hidden.hidden)
            assertEquals(50f, hidden.transX + hidden.scale * 50f, 0.001f)
            assertEquals(0.51f, hidden.scale, 0.001f)
        }
    }

    @Test
    fun `stack preview offsets icons and hides items past three`() {
        val placements = (0 until 4).map { index ->
            assertNotNull(
                FolderPreviewLayout.placement(
                    style = FolderPreviewStyle.STACK,
                    index = index,
                    count = 4,
                    availableSpace = 100f,
                    intrinsicIconSize = 100f,
                    rtl = false,
                ),
            )
        }
        assertFalse(placements[0].hidden)
        assertFalse(placements[1].hidden)
        assertFalse(placements[2].hidden)
        assertTrue(placements[3].hidden)
        assertNotEquals(placements[0].transX, placements[1].transX)
        assertNotEquals(placements[1].transY, placements[2].transY)
        // Larger stack preview scales than the previous 0.54/0.50/0.48 set.
        assertEquals(0.68f, placements[0].scale, 0.001f)
        assertEquals(0.62f, placements[1].scale, 0.001f)
        assertEquals(0.56f, placements[2].scale, 0.001f)
        assertTrue(placements[0].scale > placements[1].scale)
        assertTrue(placements[1].scale > placements[2].scale)
        val centers = placements.take(3).map { it.transX + it.scale * 50f }
        assertTrue(centers[1] - centers[0] >= 18.9f)
        assertTrue(centers[2] - centers[1] >= 18.9f)
        val twoApps = (0 until 2).map { index ->
            assertNotNull(
                FolderPreviewLayout.placement(
                    style = FolderPreviewStyle.STACK,
                    index = index,
                    count = 2,
                    availableSpace = 100f,
                    intrinsicIconSize = 100f,
                    rtl = false,
                ),
            )
        }
        assertEquals(0.72f, twoApps[0].scale, 0.001f)
        assertEquals(0.64f, twoApps[1].scale, 0.001f)
        val oneApp = assertNotNull(
            FolderPreviewLayout.placement(
                style = FolderPreviewStyle.STACK,
                index = 0,
                count = 1,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            ),
        )
        assertEquals(0.74f, oneApp.scale, 0.001f)

        val rtl = assertNotNull(
            FolderPreviewLayout.placement(
                style = FolderPreviewStyle.STACK,
                index = 0,
                count = 4,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = true,
            ),
        )
        assertNotEquals(placements[0].transX, rtl.transX)
    }

    @Test
    fun `open and close animation anchors use preview centers and valid positions`() {
        for (style in listOf(FolderPreviewStyle.STACK, FolderPreviewStyle.FIRST_APP)) {
            for (index in 0 until 4) {
                val placement = assertNotNull(
                    FolderPreviewLayout.placement(
                        style = style,
                        index = index,
                        count = 4,
                        availableSpace = 100f,
                        intrinsicIconSize = 100f,
                        rtl = false,
                    ),
                )
                val anchor = assertNotNull(
                    FolderPreviewLayout.animationAnchor(
                        style = style,
                        index = index,
                        count = 4,
                        availableSpace = 100f,
                        intrinsicIconSize = 100f,
                        rtl = false,
                    ),
                )
                assertEquals(placement, anchor)
                val centerX = anchor.transX + anchor.scale * 50f
                val centerY = anchor.transY + anchor.scale * 50f
                if (anchor.hidden) {
                    assertEquals(50f, centerX, 0.001f)
                    assertEquals(50f, centerY, 0.001f)
                } else {
                    assertTrue(centerX in 0f..100f)
                    assertTrue(centerY in 0f..100f)
                    assertEquals(centerX - 50f, centerY - 50f, 0.001f)
                }
            }
        }
        assertNull(
            FolderPreviewLayout.animationAnchor(
                style = FolderPreviewStyle.GRID,
                index = 0,
                count = 4,
                availableSpace = 100f,
                intrinsicIconSize = 100f,
                rtl = false,
            ),
        )
    }

    @Test
    fun `badge content migration maps every combination of both old preferences`() {
        val oldUpboxValues = listOf(null, "dot", "number", "garbage")
        val oldLawnchairValues = listOf(null, false, true)

        for (oldUpbox in oldUpboxValues) {
            for (oldLawnchair in oldLawnchairValues) {
                val expected = when (oldUpbox) {
                    "dot" -> BadgeMode.DOT
                    "number" -> BadgeMode.NUMBER
                    else -> when (oldLawnchair) {
                        true -> BadgeMode.NUMBER
                        false -> BadgeMode.DOT
                        null -> BadgeMode.DOT
                    }
                }
                val hasLegacy = oldUpbox == "dot" || oldUpbox == "number" ||
                    oldLawnchair != null

                val backend = FakeKeyValue()
                if (oldUpbox != null) {
                    backend.putString(StyleStore.KEY_BADGE_MODE, oldUpbox)
                }
                val store = StyleStore(backend)
                val label = "upbox=$oldUpbox lawnchair=$oldLawnchair"
                assertEquals(expected, store.read(oldLawnchair).badge.mode, "read $label")

                assertEquals(
                    hasLegacy,
                    store.migrateBadgeContent(oldLawnchair),
                    "migrate $label",
                )
                assertEquals(expected, store.read().badge.mode, "after migrate $label")
                assertEquals(
                    if (hasLegacy) expected.key else null,
                    backend.getString(StyleStore.KEY_BADGE_CONTENT),
                    "written $label",
                )
                assertEquals(
                    hasLegacy,
                    backend.getBoolean(StyleStore.KEY_BADGE_CONTENT_MIGRATED, false),
                    "marker $label",
                )
            }
        }
    }

    @Test
    fun `new badge content wins over legacy values and reset keeps stock default`() {
        val backend = FakeKeyValue()
        backend.putString(StyleStore.KEY_BADGE_MODE, "dot")
        backend.putString(StyleStore.KEY_BADGE_CONTENT, "number")
        val store = StyleStore(backend)

        assertFalse(store.migrateBadgeContent(true))
        assertEquals(BadgeMode.NUMBER, store.read(true).badge.mode)
        assertEquals("number", backend.getString(StyleStore.KEY_BADGE_CONTENT))

        val legacyOnly = FakeKeyValue()
        legacyOnly.putString(StyleStore.KEY_BADGE_MODE, "number")
        val legacyStore = StyleStore(legacyOnly)
        assertTrue(legacyStore.migrateBadgeContent(true))
        assertEquals(BadgeMode.NUMBER, legacyStore.read().badge.mode)

        legacyStore.reset()
        assertNull(legacyOnly.getString(StyleStore.KEY_BADGE_CONTENT))
        assertTrue(legacyOnly.getBoolean(StyleStore.KEY_BADGE_CONTENT_MIGRATED, false))
        // Even with Lawnchair's old switch still stored, reset stays at stock dot only.
        assertEquals(BadgeMode.DOT, legacyStore.read(true).badge.mode)
    }

    @Test
    fun `badge shape persists and resets to circle`() {
        val backend = FakeKeyValue()
        val store = StyleStore(backend)
        store.write(
            StyleConfig(
                badge = BadgeStyleConfig(mode = BadgeMode.NUMBER, shape = BadgeShape.PILL),
            ),
        )

        assertEquals(BadgeShape.PILL, store.read().badge.shape)
        assertEquals("pill", backend.getString(StyleStore.KEY_BADGE_SHAPE))

        store.reset()
        assertEquals(BadgeShape.CIRCLE, store.read().badge.shape)
    }
}
