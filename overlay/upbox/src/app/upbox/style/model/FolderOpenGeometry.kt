package app.upbox.style.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * upbox: pure geometry for opened folder shapes.
 *
 * Everything here is Android-free so the JVM tests can verify the rounded-square radius
 * resolution, the shape geometry used by the open/close reveal clip path, and the content-fit
 * geometry of circle and oval folders. Shapes are evaluated in folder-local coordinates.
 */
data class FolderOpenGeometryMetrics(
    /** Target padding of the paged content grid inside the folder view (left). */
    val contentPaddingLeft: Int,
    /** Target padding of the paged content grid inside the folder view (top). */
    val contentPaddingTop: Int,
    /** Target padding of the paged content grid inside the folder view (right). */
    val contentPaddingRight: Int,
    /** Extra bottom padding of the folder view below the footer. */
    val folderPaddingBottom: Int,
    val outerWidth: Int,
    val outerHeight: Int,
)

object FolderOpenGeometry {
    /** Fallback rounded-square radius when the theme does not expose a positive corner radius. */
    const val DEFAULT_ROUNDED_CORNER_DP = 26f

    /** Resolves the rounded-square corner radius independently of any mutated background. */
    fun defaultCornerRadiusPx(themeCornerRadiusPx: Float, density: Float): Float =
        if (themeCornerRadiusPx > 0f) {
            themeCornerRadiusPx
        } else {
            DEFAULT_ROUNDED_CORNER_DP * density.coerceAtLeast(0f)
        }

    /** Target corner radius of an opened folder shape; only rounded square has a radius. */
    fun cornerRadius(shape: FolderOpenShape, defaultRadiusPx: Float): Float = when (shape) {
        FolderOpenShape.ROUNDED_SQUARE -> defaultRadiusPx.coerceAtLeast(0f)
        FolderOpenShape.SQUARE,
        FolderOpenShape.OVAL,
        FolderOpenShape.CIRCLE,
        -> 0f
    }

    fun isElliptical(shape: FolderOpenShape): Boolean =
        shape == FolderOpenShape.OVAL || shape == FolderOpenShape.CIRCLE

    /**
     * Stock opened-folder padding for square and rounded-square folders. Circle and oval use
     * [FolderOpenFitGeometry.fit], which knows the real grid rows, labels, title and indicator.
     */
    fun metrics(
        gridWidth: Float,
        gridHeight: Float,
        titleWidth: Float,
        footerHeight: Float,
        baseContentPaddingLeft: Float,
        baseContentPaddingTop: Float,
        baseContentPaddingRight: Float,
        baseFolderPaddingBottom: Float,
        shape: FolderOpenShape,
    ): FolderOpenGeometryMetrics {
        val safeGridWidth = gridWidth.coerceAtLeast(0f)
        val safeGridHeight = gridHeight.coerceAtLeast(0f)
        val safeFooterHeight = footerHeight.coerceAtLeast(0f)
        val baseLeft = baseContentPaddingLeft.coerceAtLeast(0f)
        val baseTop = baseContentPaddingTop.coerceAtLeast(0f)
        val baseRight = baseContentPaddingRight.coerceAtLeast(0f)
        val baseBottom = baseFolderPaddingBottom.coerceAtLeast(0f)
        if (safeGridWidth > 0f && safeGridHeight > 0f && isElliptical(shape)) {
            error("circle and oval folders use FolderOpenFitGeometry.fit")
        }
        val blockHeight = safeGridHeight + safeFooterHeight
        return FolderOpenGeometryMetrics(
            contentPaddingLeft = baseLeft.roundToInt(),
            contentPaddingTop = baseTop.roundToInt(),
            contentPaddingRight = baseRight.roundToInt(),
            folderPaddingBottom = baseBottom.roundToInt(),
            outerWidth = (baseLeft + safeGridWidth + baseRight).roundToInt(),
            outerHeight = (baseTop + blockHeight + baseBottom).roundToInt(),
        )
    }

    /** True when [x], [y] in folder-local coordinates lie inside the opened shape. */
    fun contains(
        shape: FolderOpenShape,
        width: Float,
        height: Float,
        cornerRadius: Float,
        x: Float,
        y: Float,
    ): Boolean {
        if (width <= 0f || height <= 0f) return false
        if (x < 0f || x > width || y < 0f || y > height) return false
        return when (shape) {
            FolderOpenShape.SQUARE -> true
            FolderOpenShape.ROUNDED_SQUARE -> {
                val radius = cornerRadius.coerceIn(0f, minOf(width, height) / 2f)
                if (radius <= 0f) return true
                val dx = max(max(radius - x, x - (width - radius)), 0f)
                val dy = max(max(radius - y, y - (height - radius)), 0f)
                dx * dx + dy * dy <= radius * radius
            }
            FolderOpenShape.OVAL -> {
                val nx = (x - width / 2f) / (width / 2f)
                val ny = (y - height / 2f) / (height / 2f)
                nx * nx + ny * ny <= 1.0001f
            }
            FolderOpenShape.CIRCLE -> {
                val radius = minOf(width, height) / 2f
                val nx = (x - width / 2f) / radius
                val ny = (y - height / 2f) / radius
                nx * nx + ny * ny <= 1.0001f
            }
        }
    }
}

/**
 * upbox: a content rectangle in the coordinates used by [FolderOpenGeometry.fit].
 * The origin is the centre of the bottom edge of the unscaled app grid: x grows right,
 * y grows down. Grid cells are negative above the origin, the footer is below it.
 */
data class FolderOpenRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * upbox: all real content of an opened folder that an oval or circle has to contain.
 *
 * [gridContentRects] are visual content rectangles (icons with their labels) relative to the
 * centre of the bottom edge of the unscaled grid. The footer title and page indicator are laid
 * out unscaled below that origin and are measured by their visible text/dot bounds.
 */
data class FolderOpenFitRequest(
    val shape: FolderOpenShape,
    val gridLayoutWidth: Float,
    val gridLayoutHeight: Float,
    val gridContentRects: List<FolderOpenRect>,
    val titleWidth: Float,
    val titleHeight: Float,
    val footerHeight: Float,
    val pageIndicatorWidth: Float = 0f,
    val pageIndicatorHeight: Float = 0f,
    val hasPageIndicator: Boolean = pageIndicatorWidth > 0f && pageIndicatorHeight > 0f,
    val density: Float = 2.625f,
    val usableWidth: Float = Float.POSITIVE_INFINITY,
    val usableHeight: Float = Float.POSITIVE_INFINITY,
    val minTitleViewWidth: Float = 0f,
)

/** upbox: fitted opened-folder geometry in pixels, ready to be applied to a real Folder. */
data class FolderOpenFit(
    val shape: FolderOpenShape,
    val shapeWidth: Float,
    val shapeHeight: Float,
    /** Uniform scale of the app grid pages (icons and labels). The footer stays unscaled. */
    val contentScale: Float,
    /** Final empty margin from the outermost content to the shape edge. */
    val margin: Float,
    /** 0 keeps natural spacing, 1 means spacing was reduced to its minimum before scaling. */
    val spacing: Float,
    /** True when [contentScale] is below 1. */
    val scaled: Boolean,
    /**
     * Padding of the paged content view inside the folder. It holds the shape margins and the
     * horizontal centering of the grid inside the folder so that stock folder padding stays 0
     * and content animation coordinates match the stock animation.
     */
    val contentPaddingLeft: Int,
    val contentPaddingTop: Int,
    val contentPaddingRight: Int,
    val contentPaddingBottom: Int,
    /** Left, top and right folder padding stay stock 0; only bottom extends the folder bounds. */
    val folderPaddingLeft: Int,
    val folderPaddingTop: Int,
    val folderPaddingRight: Int,
    val folderPaddingBottom: Int,
    val outerWidth: Int,
    val outerHeight: Int,
    val footerHeight: Int,
    val footerTopPadding: Int,
    val titleIndicatorGap: Int,
    /** Effective visible title width; below the measured width when the title is ellipsized. */
    val titleWidth: Float,
    val titleHeight: Float,
    val titleEllipsized: Boolean,
    val indicatorWidth: Float,
    val indicatorHeight: Float,
    val shapeCenterX: Float,
    val shapeCenterY: Float,
    val footerInnerWidth: Int,
    val contentRects: List<FolderOpenRect>,
)

private data class FitPoint(val x: Double, val y: Double)
private data class FitCircle(val x: Double, val y: Double, val radius: Double)
private data class FitEllipse(val x: Double, val y: Double, val a: Double, val b: Double)
private data class ShapeSolution(
    val centerX: Double,
    val centerY: Double,
    val width: Double,
    val height: Double,
    val margin: Double,
)
private data class FitContent(
    val rects: List<FolderOpenRect>,
    val topGap: Float,
    val titleGap: Float,
    val margin: Float,
    val shape: ShapeSolution,
)

private const val FIT_EPS = 1e-4

private fun fitContains(circle: FitCircle, p: FitPoint): Boolean {
    val dx = p.x - circle.x
    val dy = p.y - circle.y
    val r = circle.radius
    return dx * dx + dy * dy <= r * r + 1e-6 * maxOf(1.0, r * r)
}

private fun fitDiameter(a: FitPoint, b: FitPoint): FitCircle {
    val cx = (a.x + b.x) / 2.0
    val cy = (a.y + b.y) / 2.0
    val dx = a.x - b.x
    val dy = a.y - b.y
    return FitCircle(cx, cy, kotlin.math.sqrt(dx * dx + dy * dy) / 2.0)
}

private fun fitCircumcircle(a: FitPoint, b: FitPoint, c: FitPoint): FitCircle {
    val d = 2.0 * (a.x * (b.y - c.y) + b.x * (c.y - a.y) + c.x * (a.y - b.y))
    if (kotlin.math.abs(d) < 1e-9) {
        val ab = fitDiameter(a, b)
        val ac = fitDiameter(a, c)
        val bc = fitDiameter(b, c)
        val candidates = listOf(ab, ac, bc)
        return candidates.firstOrNull { fitContains(it, a) && fitContains(it, b) && fitContains(it, c) }
            ?: candidates.maxByOrNull { it.radius }!!
    }
    val a2 = a.x * a.x + a.y * a.y
    val b2 = b.x * b.x + b.y * b.y
    val c2 = c.x * c.x + c.y * c.y
    val ux = (a2 * (b.y - c.y) + b2 * (c.y - a.y) + c2 * (a.y - b.y)) / d
    val uy = (a2 * (c.x - b.x) + b2 * (a.x - c.x) + c2 * (b.x - a.x)) / d
    val dx = ux - a.x
    val dy = uy - a.y
    return FitCircle(ux, uy, kotlin.math.sqrt(dx * dx + dy * dy))
}

/** Deterministic smallest enclosing circle of [points]. */
private fun smallestEnclosingCircle(points: List<FitPoint>): FitCircle {
    if (points.isEmpty()) return FitCircle(0.0, 0.0, 0.0)
    var circle = FitCircle(points[0].x, points[0].y, 0.0)
    for (i in points.indices) {
        val p = points[i]
        if (fitContains(circle, p)) continue
        circle = FitCircle(p.x, p.y, 0.0)
        for (j in 0 until i) {
            val q = points[j]
            if (fitContains(circle, q)) continue
            circle = fitDiameter(p, q)
            for (k in 0 until j) {
                val r = points[k]
                if (fitContains(circle, r)) continue
                circle = fitCircumcircle(p, q, r)
            }
        }
    }
    return circle
}

private fun fitScaledCircle(points: List<FitPoint>, ratio: Double): FitCircle {
    val transformed = ArrayList<FitPoint>(points.size)
    for (p in points) transformed.add(FitPoint(p.x / ratio, p.y))
    return smallestEnclosingCircle(transformed)
}

/**
 * Minimum-area axis-aligned ellipse containing [points]. For a fixed axis ratio
 * ratio = a / b the smallest enclosing ellipse is the smallest enclosing circle after scaling
 * x by ratio; a one-dimensional search over the log ratio finds the minimum area.
 */
private fun minimumAreaEllipse(points: List<FitPoint>): FitEllipse {
    if (points.isEmpty()) return FitEllipse(0.0, 0.0, 0.0, 0.0)
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    for (p in points) {
        minX = kotlin.math.min(minX, p.x)
        maxX = kotlin.math.max(maxX, p.x)
        minY = kotlin.math.min(minY, p.y)
        maxY = kotlin.math.max(maxY, p.y)
    }
    val width = maxX - minX
    val height = maxY - minY
    if (width < 1e-6 && height < 1e-6) return FitEllipse(minX, minY, 0.0, 0.0)
    if (height < 1e-6) return FitEllipse((minX + maxX) / 2.0, minY, width / 2.0, 0.0)
    if (width < 1e-6) return FitEllipse(minX, (minY + maxY) / 2.0, 0.0, height / 2.0)

    fun evaluate(logRatio: Double): FitCircle = fitScaledCircle(points, kotlin.math.exp(logRatio))
    fun objective(logRatio: Double): Double {
        val circle = evaluate(logRatio)
        return logRatio + 2.0 * kotlin.math.ln(kotlin.math.max(circle.radius, 1e-12))
    }

    val centerLog = kotlin.math.ln(width / height)
    var lo = centerLog - 6.0
    var hi = centerLog + 6.0
    // Bracket the minimum without relying on the initial centre being close.
    repeat(42) {
        val m1 = lo + (hi - lo) / 3.0
        val m2 = hi - (hi - lo) / 3.0
        if (objective(m1) <= objective(m2)) hi = m2 else lo = m1
    }
    val logRatio = (lo + hi) / 2.0
    val ratio = kotlin.math.exp(logRatio)
    val circle = evaluate(logRatio)
    val centerX = circle.x * ratio
    val centerY = circle.y
    val b = kotlin.math.max(0.0, circle.radius)
    val a = kotlin.math.max(0.0, ratio * b)
    return FitEllipse(centerX, centerY, a, b)
}

private fun convexHull(points: List<FitPoint>): List<FitPoint> {
    if (points.size <= 1) return points
    val sorted = points.distinct().sortedWith(compareBy<FitPoint>({ it.x }, { it.y }))
    if (sorted.size <= 2) return sorted
    fun cross(o: FitPoint, a: FitPoint, b: FitPoint): Double =
        (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val hull = ArrayList<FitPoint>(sorted.size * 2)
    for (p in sorted) {
        while (hull.size >= 2 && cross(hull[hull.size - 2], hull[hull.size - 1], p) <= 1e-9) {
            hull.removeAt(hull.size - 1)
        }
        hull.add(p)
    }
    val lowerSize = hull.size + 1
    for (i in sorted.size - 2 downTo 0) {
        val p = sorted[i]
        while (hull.size >= lowerSize && cross(hull[hull.size - 2], hull[hull.size - 1], p) <= 1e-9) {
            hull.removeAt(hull.size - 1)
        }
        hull.add(p)
    }
    if (hull.isNotEmpty()) hull.removeAt(hull.size - 1)
    return hull
}

private fun rectPoints(rects: List<FolderOpenRect>): List<FitPoint> {
    val points = ArrayList<FitPoint>(rects.size * 4)
    for (r in rects) {
        points.add(FitPoint(r.left.toDouble(), r.top.toDouble()))
        points.add(FitPoint(r.right.toDouble(), r.top.toDouble()))
        points.add(FitPoint(r.left.toDouble(), r.bottom.toDouble()))
        points.add(FitPoint(r.right.toDouble(), r.bottom.toDouble()))
    }
    return convexHull(points)
}

private fun solveShape(
    shape: FolderOpenShape,
    rects: List<FolderOpenRect>,
    margin: Double,
): ShapeSolution {
    val points = rectPoints(rects)
    if (points.isEmpty()) {
        return ShapeSolution(0.0, 0.0, 2.0 * margin, 2.0 * margin, margin)
    }
    return when (shape) {
        FolderOpenShape.CIRCLE -> {
            val circle = smallestEnclosingCircle(points)
            val radius = circle.radius + margin
            ShapeSolution(circle.x, circle.y, 2.0 * radius, 2.0 * radius, margin)
        }
        FolderOpenShape.OVAL -> {
            val ellipse = minimumAreaEllipse(points)
            val a = ellipse.a + margin
            val b = ellipse.b + margin
            ShapeSolution(ellipse.x, ellipse.y, 2.0 * a, 2.0 * b, margin)
        }
        else -> error("fit only supports circle and oval")
    }
}

private fun lerpFloat(from: Float, to: Float, amount: Float): Float =
    from + (to - from) * amount

/**
 * upbox: computes the smallest circle or oval that contains the real content of an opened folder
 * and fits the usable screen.
 *
 * Empty spacing is reduced first (outer margin and footer gaps down to their minimum). Only when
 * the content still does not fit, the app grid pages are scaled uniformly around the centre of
 * their bottom edge; the folder title and page indicator keep their size so the title can be
 * ellipsized and the page indicator stays usable.
 */
object FolderOpenFitGeometry {
    const val DEFAULT_MARGIN_DP = 10f
    const val MIN_MARGIN_DP = 4f
    const val DEFAULT_TITLE_GAP_DP = 4f
    const val MIN_TITLE_GAP_DP = 2f
    const val MIN_FOOTER_TOP_GAP_DP = 2f

    fun fit(request: FolderOpenFitRequest): FolderOpenFit {
        val shape = request.shape
        require(shape == FolderOpenShape.CIRCLE || shape == FolderOpenShape.OVAL) {
            "fit only supports circle and oval"
        }
        val density = request.density.coerceAtLeast(0.1f)
        val usableW = if (request.usableWidth.isFinite() && request.usableWidth > 0f) {
            request.usableWidth
        } else {
            Float.POSITIVE_INFINITY
        }
        val usableH = if (request.usableHeight.isFinite() && request.usableHeight > 0f) {
            request.usableHeight
        } else {
            Float.POSITIVE_INFINITY
        }

        fun valid(fit: FolderOpenFit): Boolean {
            if (usableW.isFinite() && fit.shapeWidth > usableW + FIT_EPS) return false
            if (usableH.isFinite() && fit.shapeHeight > usableH + FIT_EPS) return false
            return true
        }

        val requestedTitle = request.titleWidth.coerceAtLeast(0f)
        val upperTitle = if (usableW.isFinite()) {
            minOf(requestedTitle, usableW)
        } else {
            requestedTitle
        }
        var chosen = coreFit(request, shape, density, usableW, usableH, upperTitle)
        if (!valid(chosen) || upperTitle < requestedTitle - 0.01f) {
            var lo = 0f
            var hi = upperTitle
            repeat(16) {
                val mid = (lo + hi) / 2f
                val trial = coreFit(request, shape, density, usableW, usableH, mid)
                if (valid(trial)) lo = mid else hi = mid
            }
            chosen = coreFit(request, shape, density, usableW, usableH, lo)
        }
        val ellipsized = requestedTitle > chosen.titleWidth + 0.01f
        return chosen.copy(titleEllipsized = ellipsized)
    }

    private fun coreFit(
        request: FolderOpenFitRequest,
        shape: FolderOpenShape,
        density: Float,
        usableW: Float,
        usableH: Float,
        titleWidth: Float,
    ): FolderOpenFit {
        val gridW = request.gridLayoutWidth.coerceAtLeast(0f)
        val gridH = request.gridLayoutHeight.coerceAtLeast(0f)
        val footerH = request.footerHeight.coerceAtLeast(0f)
        val titleH = request.titleHeight.coerceAtLeast(0f)
        val indicatorW = if (request.hasPageIndicator) request.pageIndicatorWidth.coerceAtLeast(0f) else 0f
        val indicatorH = if (request.hasPageIndicator) request.pageIndicatorHeight.coerceAtLeast(0f) else 0f

        val defaultMargin = DEFAULT_MARGIN_DP * density
        val minMargin = MIN_MARGIN_DP * density
        val defaultTitleGap = if (request.hasPageIndicator) DEFAULT_TITLE_GAP_DP * density else 0f
        val minTitleGap = if (request.hasPageIndicator) MIN_TITLE_GAP_DP * density else 0f
        val minFooterTopGap = MIN_FOOTER_TOP_GAP_DP * density

        val gridRects = request.gridContentRects

        fun contentAt(scale: Float, spacing: Float): FitContent {
            val margin = lerpFloat(defaultMargin, minMargin, spacing)
            val titleGap = lerpFloat(defaultTitleGap, minTitleGap, spacing)
            val groupH = titleH + titleGap + indicatorH
            val naturalTopGap = maxOf(0f, (footerH - groupH) / 2f)
            val miniTopGap = minOf(minFooterTopGap, naturalTopGap)
            val topGap = lerpFloat(naturalTopGap, miniTopGap, spacing)
            val rects = ArrayList<FolderOpenRect>(gridRects.size + 2)
            if (scale == 1f) {
                rects.addAll(gridRects)
            } else {
                for (r in gridRects) {
                    rects.add(
                        FolderOpenRect(
                            r.left * scale,
                            r.top * scale,
                            r.right * scale,
                            r.bottom * scale,
                        ),
                    )
                }
            }
            if (titleWidth > 0f && titleH > 0f) {
                rects.add(
                    FolderOpenRect(
                        -titleWidth / 2f,
                        topGap,
                        titleWidth / 2f,
                        topGap + titleH,
                    ),
                )
            }
            if (request.hasPageIndicator && indicatorW > 0f && indicatorH > 0f) {
                val top = topGap + titleH + titleGap
                rects.add(FolderOpenRect(-indicatorW / 2f, top, indicatorW / 2f, top + indicatorH))
            }
            val solution = solveShape(shape, rects, margin.toDouble())
            return FitContent(rects, topGap, titleGap, margin, solution)
        }

        fun fits(content: FitContent): Boolean {
            val w = content.shape.width.toFloat()
            val h = content.shape.height.toFloat()
            if (usableW.isFinite() && w > usableW + FIT_EPS) return false
            if (usableH.isFinite() && h > usableH + FIT_EPS) return false
            return true
        }

        var scale = 1f
        var spacing = 0f
        var content = contentAt(scale, spacing)
        if (!fits(content)) {
            val compact = contentAt(1f, 1f)
            if (fits(compact)) {
                var lo = 0f
                var hi = 1f
                repeat(20) {
                    val mid = (lo + hi) / 2f
                    if (fits(contentAt(1f, mid))) hi = mid else lo = mid
                }
                spacing = hi
                content = contentAt(scale, spacing)
            } else {
                spacing = 1f
                val noGrid = contentAt(0f, 1f)
                if (!fits(noGrid)) {
                    scale = 0f
                    content = noGrid
                } else {
                    var lo = 0f
                    var hi = 1f
                    repeat(20) {
                        val mid = (lo + hi) / 2f
                        if (fits(contentAt(mid, 1f))) lo = mid else hi = mid
                    }
                    scale = lo
                    content = contentAt(scale, spacing)
                }
            }
        }

        val shapeW = content.shape.width.toFloat()
        val shapeH = content.shape.height.toFloat()
        val shapeCenterX = content.shape.centerX.toFloat()
        val shapeCenterY = content.shape.centerY.toFloat()

        val footerInnerWidth = maxOf(
            titleWidth,
            indicatorW,
            request.minTitleViewWidth.coerceAtLeast(0f),
        )
        val cpX = kotlin.math.ceil(maxOf(0f, (footerInnerWidth - gridW) / 2f)).toInt()
        val contentWidthLayout = 2 * cpX + kotlin.math.round(gridW).toInt()
        val contentHeightLayout = kotlin.math.round(gridH).toInt()
        val footerHeightInt = kotlin.math.ceil(footerH).toInt().coerceAtLeast(0)
        val contentWidthF = contentWidthLayout.toFloat()
        val contentHeightF = contentHeightLayout.toFloat()
        val footerHF = footerHeightInt.toFloat()

        val halfShapeW = shapeW / 2f
        val halfShapeH = shapeH / 2f
        val needL = maxOf(0f, halfShapeW - shapeCenterX - contentWidthF / 2f)
        val needR = maxOf(0f, halfShapeW + shapeCenterX - contentWidthF / 2f)
        val deltaX = 2f * shapeCenterX
        var padL = maxOf(
            kotlin.math.ceil(needL).toInt(),
            kotlin.math.ceil(needR - deltaX).toInt(),
            kotlin.math.ceil(-deltaX).toInt(),
            0,
        )
        var padR = kotlin.math.ceil(padL + deltaX).toInt().coerceAtLeast(0)
        while (padR < needR - 1e-3f) padR++
        while (padL < needL - 1e-3f) padL++
        if (padR - padL - deltaX > 1f) padL++

        val needT = maxOf(0f, halfShapeH - shapeCenterY - contentHeightF)
        val needB = maxOf(0f, halfShapeH + shapeCenterY - footerHF)
        val deltaY = contentHeightF + 2f * shapeCenterY - footerHF
        var padT = maxOf(
            kotlin.math.ceil(needT).toInt(),
            kotlin.math.ceil(needB - deltaY).toInt(),
            kotlin.math.ceil(-deltaY).toInt(),
            0,
        )
        var padB = kotlin.math.ceil(padT + deltaY).toInt().coerceAtLeast(0)
        while (padB < needB - 1e-3f) padB++
        while (padT < needT - 1e-3f) padT++
        if (padB - padT - deltaY > 1f) padT++

        val outerW = padL + contentWidthLayout + padR
        val outerH = padT + contentHeightLayout + footerHeightInt + padB
        return FolderOpenFit(
            shape = shape,
            shapeWidth = shapeW,
            shapeHeight = shapeH,
            contentScale = scale,
            margin = content.margin,
            spacing = spacing,
            scaled = scale < 1f - 1e-4f,
            contentPaddingLeft = cpX + padL,
            contentPaddingTop = padT,
            contentPaddingRight = cpX + padR,
            contentPaddingBottom = 0,
            folderPaddingLeft = 0,
            folderPaddingTop = 0,
            folderPaddingRight = 0,
            folderPaddingBottom = padB,
            outerWidth = outerW,
            outerHeight = outerH,
            footerHeight = footerHeightInt,
            footerTopPadding = kotlin.math.round(content.topGap.toDouble()).toInt().coerceAtLeast(0),
            titleIndicatorGap = kotlin.math.round(content.titleGap.toDouble()).toInt().coerceAtLeast(0),
            titleWidth = titleWidth,
            titleHeight = titleH,
            titleEllipsized = false,
            indicatorWidth = indicatorW,
            indicatorHeight = indicatorH,
            shapeCenterX = shapeCenterX,
            shapeCenterY = shapeCenterY,
            footerInnerWidth = kotlin.math.ceil(footerInnerWidth).toInt().coerceAtLeast(0),
            contentRects = content.rects,
        )
    }
}
