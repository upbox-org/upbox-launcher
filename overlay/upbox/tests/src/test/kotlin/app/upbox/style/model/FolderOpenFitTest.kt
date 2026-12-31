package app.upbox.style.model

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FolderOpenFitTest {
    private val density = 2.625f
    private fun dp(value: Float): Float = value * density

    private data class Case(
        val apps: Int,
        val maxColumns: Int,
        val maxRows: Int = 3,
        val fontScale: Float = 1f,
        val title: String = "Folder",
        val screenWidthDp: Float = 411f,
        val screenHeightDp: Float = 891f,
        val shape: FolderOpenShape = FolderOpenShape.CIRCLE,
    )

    private fun titleWidth(text: String, fontScale: Float): Float {
        val base = when {
            text.length <= 2 -> 20f
            text == "System" -> 62f
            text.length > 24 -> 420f
            else -> text.length * 8.5f
        }
        return dp(base * fontScale)
    }

    private fun gridFor(apps: Int, maxColumns: Int, maxRows: Int): Triple<Int, Int, Int> {
        val maxItems = maxColumns * maxRows
        var countX = 0
        var countY = 0
        if (apps >= maxItems) {
            countX = maxColumns
            countY = maxRows
        } else {
            var done = false
            while (!done) {
                val oldX = countX
                val oldY = countY
                if (countX * countY < apps) {
                    if ((countX <= countY || countY == maxRows) && countX < maxColumns) {
                        countX++
                    } else if (countY < maxRows) {
                        countY++
                    }
                    if (countY == 0) countY++
                } else if ((countY - 1) * countX >= apps && countY >= countX) {
                    countY = max(0, countY - 1)
                } else if ((countX - 1) * countY >= apps) {
                    countX = max(0, countX - 1)
                }
                done = countX == oldX && countY == oldY
            }
            if (apps == 1 && maxColumns >= 2) countX = 2
        }
        val pages = ceil(apps.toDouble() / maxItems).toInt().coerceAtLeast(1)
        return Triple(countX, countY, pages)
    }

    private fun request(case: Case): FolderOpenFitRequest {
        val cellW = dp(83.43f)
        val cellH = dp(94.86f)
        val icon = dp(65.14f)
        val drawablePad = dp(1.14f)
        val labelLine = dp(14.6f) * case.fontScale
        val labelText = dp(95f) * case.fontScale
        val horizontalPadding = dp(10.77f) / 2f
        val contentW = min(cellW, max(icon, min(labelText, cellW - 2f * horizontalPadding)))
        val contentH = min(cellH, icon + drawablePad + labelLine)
        val (cols, rows, pages) = gridFor(case.apps, case.maxColumns, case.maxRows)
        val gridW = cols * cellW
        val gridH = rows * cellH
        val maxItems = case.maxColumns * case.maxRows
        val rects = mutableListOf<FolderOpenRect>()
        val firstPageItems = min(case.apps, maxItems)
        val layouts = mutableListOf(firstPageItems)
        if (case.apps > maxItems) layouts.add(case.apps - maxItems)
        for (items in layouts) {
            for (i in 0 until items) {
                val col = i % cols
                val row = i / cols
                val cellLeft = -gridW / 2f + col * cellW
                val cellTop = -gridH + row * cellH
                val left = cellLeft + (cellW - contentW) / 2f
                val top = cellTop + (cellH - contentH) / 2f
                rects.add(FolderOpenRect(left, top, left + contentW, top + contentH))
            }
        }
        val usableW = dp(case.screenWidthDp) - dp(10.77f) * 2f
        val usableH = dp(case.screenHeightDp) - dp(80f)
        val indicatorW = if (pages > 1) dp(32f + 12f * pages) else 0f
        val indicatorH = if (pages > 1) dp(12f) else 0f
        return FolderOpenFitRequest(
            shape = case.shape,
            gridLayoutWidth = gridW,
            gridLayoutHeight = gridH,
            gridContentRects = rects,
            titleWidth = titleWidth(case.title, case.fontScale),
            titleHeight = dp(18f) * case.fontScale,
            footerHeight = dp(56f),
            pageIndicatorWidth = indicatorW,
            pageIndicatorHeight = indicatorH,
            hasPageIndicator = pages > 1,
            density = density,
            usableWidth = usableW,
            usableHeight = usableH,
            minTitleViewWidth = dp(100f),
        )
    }

    private fun assertFitValid(case: Case, fit: FolderOpenFit) {
        val req = request(case)
        val label = "apps=${case.apps} cols=${case.maxColumns} font=${case.fontScale} " +
            "title=${case.title.length} screen=${case.screenWidthDp} shape=${case.shape}"
        val shapeW = fit.shapeWidth
        val shapeH = fit.shapeHeight
        assertTrue(shapeW > 0f && shapeH > 0f, "$label: empty shape")
        assertTrue(shapeW <= req.usableWidth + 0.5f, "$label: width $shapeW > ${req.usableWidth}")
        assertTrue(shapeH <= req.usableHeight + 0.5f, "$label: height $shapeH > ${req.usableHeight}")
        if (case.shape == FolderOpenShape.CIRCLE) {
            assertEquals(shapeW, shapeH, 0.05f, "$label: circle not round")
        }
        // All content lies inside the shape, relative to its centre.
        val cx = fit.shapeCenterX
        val cy = fit.shapeCenterY
        for (rect in fit.contentRects) {
            for ((x, y) in listOf(
                rect.left to rect.top,
                rect.right to rect.top,
                rect.left to rect.bottom,
                rect.right to rect.bottom,
            )) {
                val nx = (x - cx) / (shapeW / 2f)
                val ny = (y - cy) / (shapeH / 2f)
                assertTrue(
                    nx * nx + ny * ny <= 1.001f,
                    "$label: content corner ($x,$y) outside shape",
                )
            }
        }
        // The outer margin is small, and at the default spacing it matches 8 to 12 dp.
        val minMargin = FolderOpenFitGeometry.MIN_MARGIN_DP * density
        val maxMargin = FolderOpenFitGeometry.DEFAULT_MARGIN_DP * density
        assertTrue(fit.margin >= minMargin - 0.01f, "$label: margin too small ${fit.margin}")
        assertTrue(fit.margin <= maxMargin + 0.01f, "$label: margin too large ${fit.margin}")
        if (fit.spacing == 0f && !fit.scaled) {
            assertEquals(FolderOpenFitGeometry.DEFAULT_MARGIN_DP * density, fit.margin, 0.01f)
        }
        assertTrue(FolderOpenFitGeometry.DEFAULT_MARGIN_DP in 8f..12f)
        // Shape is tight around the content: shrinking its half axes by the margin leaves a
        // boundary point on the content (within numerical tolerance).
        if (case.shape == FolderOpenShape.CIRCLE) {
            var maxRadius = 0f
            for (rect in fit.contentRects) {
                for ((x, y) in listOf(
                    rect.left to rect.top,
                    rect.right to rect.top,
                    rect.left to rect.bottom,
                    rect.right to rect.bottom,
                )) {
                    maxRadius = max(maxRadius, hypot(x - cx, y - cy))
                }
            }
            assertEquals(shapeW / 2f - fit.margin, maxRadius, 0.15f, "$label: circle margin not tight")
        } else {
            val a0 = max(1e-3f, shapeW / 2f - fit.margin)
            val b0 = max(1e-3f, shapeH / 2f - fit.margin)
            var maxNorm = 0f
            for (rect in fit.contentRects) {
                for ((x, y) in listOf(
                    rect.left to rect.top,
                    rect.right to rect.top,
                    rect.left to rect.bottom,
                    rect.right to rect.bottom,
                )) {
                    val nx = (x - cx) / a0
                    val ny = (y - cy) / b0
                    maxNorm = max(maxNorm, nx * nx + ny * ny)
                }
            }
            assertTrue(maxNorm <= 1.002f, "$label: base oval does not contain content ($maxNorm)")
            assertTrue(maxNorm >= 0.97f, "$label: oval is not tight around content ($maxNorm)")
        }
        // Shape margins stay inside the content so the folder keeps stock animation padding.
        assertEquals(0, fit.folderPaddingLeft, "$label: folder padding left")
        assertEquals(0, fit.folderPaddingTop, "$label: folder padding top")
        assertEquals(0, fit.folderPaddingRight, "$label: folder padding right")
        assertEquals(0, fit.contentPaddingBottom, "$label: content padding bottom")
        assertEquals(
            fit.outerWidth,
            fit.contentPaddingLeft + kotlin.math.round(req.gridLayoutWidth).toInt() +
                fit.contentPaddingRight,
            "$label: outer width",
        )
        assertEquals(
            fit.outerHeight,
            fit.contentPaddingTop + kotlin.math.round(req.gridLayoutHeight).toInt() +
                fit.footerHeight + fit.folderPaddingBottom,
            "$label: outer height",
        )
        // Layout bounds contain the content and the shape.
        if (!fit.scaled && fit.spacing == 0f) {
            assertEquals(1f, fit.contentScale, 0f, "$label: unexpected scale")
        } else if (fit.scaled) {
            assertTrue(fit.contentScale in 0f..1f, "$label: content scale out of range")
            assertTrue(fit.spacing >= 0.999f, "$label: scaled without reducing spacing first")
        }
    }

    @Test
    fun `circle and oval fit every content case inside the shape and screen`() {
        val names = listOf("Ab", "System", "A very long folder name that does not fit at all")
        val screens = listOf(320f to 640f, 411f to 891f, 600f to 900f)
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            for (apps in listOf(1, 3, 5, 9, 12, 16)) {
                for (columns in listOf(3, 4)) {
                    for (fontScale in listOf(1f, 1.5f)) {
                        for (title in names) {
                            for ((w, h) in screens) {
                                val case = Case(
                                    apps = apps,
                                    maxColumns = columns,
                                    fontScale = fontScale,
                                    title = title,
                                    screenWidthDp = w,
                                    screenHeightDp = h,
                                    shape = shape,
                                )
                                val fit = FolderOpenFitGeometry.fit(request(case))
                                assertFitValid(case, fit)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `more than nine apps keeps a page indicator inside the shape`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            val case = Case(
                apps = 12,
                maxColumns = 3,
                shape = shape,
                title = "System",
            )
            val req = request(case)
            assertTrue(req.hasPageIndicator)
            val fit = FolderOpenFitGeometry.fit(req)
            assertFitValid(case, fit)
            assertTrue(fit.indicatorWidth > 0f && fit.indicatorHeight > 0f)
            val indicatorTop = fit.footerTopPadding + fit.titleHeight + fit.titleIndicatorGap
            assertTrue(
                fit.contentRects.any {
                    kotlin.math.abs(it.top - indicatorTop) < 1.1f &&
                        kotlin.math.abs(it.right - it.left - fit.indicatorWidth) < 0.01f
                },
                "indicator rectangle missing",
            )
        }
    }

    @Test
    fun `short name is complete and a really long name is ellipsized inside the screen`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            val shortCase = Case(apps = 5, maxColumns = 3, title = "Ab", shape = shape)
            val shortFit = FolderOpenFitGeometry.fit(request(shortCase))
            assertFalse(shortFit.titleEllipsized)
            assertEquals(titleWidth("Ab", 1f), shortFit.titleWidth, 0.01f)
            assertFitValid(shortCase, shortFit)

            val longCase = Case(
                apps = 5,
                maxColumns = 3,
                title = "A very long folder name that does not fit at all",
                screenWidthDp = 320f,
                shape = shape,
            )
            val longFit = FolderOpenFitGeometry.fit(request(longCase))
            assertTrue(longFit.titleEllipsized)
            val maxAllowed = dp(320f) - dp(10.77f) * 2f -
                2f * FolderOpenFitGeometry.MIN_MARGIN_DP * density
            assertTrue(longFit.titleWidth <= maxAllowed + 0.01f)
            assertFitValid(longCase, longFit)
        }
    }

    @Test
    fun `scaling happens only after spacing is reduced and keeps all content inside`() {
        val scaledCases = mutableListOf<String>()
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            for (apps in listOf(3, 9, 12, 16)) {
                for (columns in listOf(3, 4)) {
                    for (fontScale in listOf(1f, 1.5f)) {
                        val case = Case(
                            apps = apps,
                            maxColumns = columns,
                            fontScale = fontScale,
                            title = "System",
                            screenWidthDp = 360f,
                            screenHeightDp = 740f,
                            shape = shape,
                        )
                        val fit = FolderOpenFitGeometry.fit(request(case))
                        assertFitValid(case, fit)
                        if (fit.scaled) {
                            scaledCases += "${shape} apps=$apps cols=$columns font=$fontScale " +
                                "scale=${fit.contentScale}"
                        }
                    }
                }
            }
        }
        assertTrue(scaledCases.any { "apps=16" in it || "cols=4" in it }, "no case needed scaling")
    }

    @Test
    fun `small folders need no scaling and use the natural margin`() {
        for (shape in listOf(FolderOpenShape.CIRCLE, FolderOpenShape.OVAL)) {
            val case = Case(apps = 3, maxColumns = 3, shape = shape, title = "System")
            val fit = FolderOpenFitGeometry.fit(request(case))
            assertFalse(fit.scaled)
            assertEquals(0f, fit.spacing, 0f)
            assertEquals(FolderOpenFitGeometry.DEFAULT_MARGIN_DP * density, fit.margin, 0.01f)
            assertFitValid(case, fit)
        }
    }
}
