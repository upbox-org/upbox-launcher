package app.upbox.screenshot

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.savedstate.SavedStateRegistry
import androidx.test.core.app.ApplicationProvider
import app.upbox.badge.UpboxBadgeController
import app.upbox.badge.badgeStore
import app.upbox.badge.model.BadgeConfig
import app.upbox.badge.model.BadgeStyle
import app.upbox.recents.RecentsIconStripView
import app.upbox.recents.RecentsInfoBarView
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsInfoBarStyle
import app.upbox.recents.model.RecentsLoadDisplay
import app.upbox.style.StyleHooks
import app.upbox.style.StyleRepository
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeMode
import app.upbox.style.model.BadgeShape
import app.upbox.style.model.BadgeStyleConfig
import app.upbox.style.model.FolderPreviewStyle
import app.upbox.style.model.FolderStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.DeviceProfile
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherSettings
import com.android.launcher3.dagger.ActivityContextComponent
import com.android.launcher3.dot.DotInfo
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.DotRenderer
import com.android.launcher3.icons.UserBadgeDrawable
import com.android.launcher3.icons.cache.CacheLookupFlag
import com.android.launcher3.model.data.FolderInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.ViewCache
import com.android.launcher3.util.WeakCleanupSet
import com.android.launcher3.views.ActivityContext
import com.android.launcher3.views.BaseDragLayer
import com.android.quickstep.views.TaskContainer
import com.android.systemui.shared.recents.model.Task
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "en-rUS-w411dp-h891dp-mdpi")
class IsolatedViewsScreenshotTest {
    private val application: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun recentsInfoBar() {
        for (language in listOf("en-US", "de-DE")) {
            val oldLocale = Locale.getDefault()
            Locale.setDefault(Locale.forLanguageTag(language))
            try {
                for (night in listOf(false, true)) {
                    val context = localizedContext(application, language, night)
                    val background = if (night) Color.rgb(28, 27, 31) else Color.rgb(246, 247, 251)
                    val container = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(background)
                        setPadding(16, 16, 16, 16)
                    }
                    val samples = listOf(
                        RecentsInfoBarView.Content(
                            style = RecentsInfoBarStyle.MINIMAL,
                            freeBytes = 3_400_000_000L,
                            totalBytes = 8_000_000_000L,
                            openCount = 7,
                            lockedCount = 2,
                            cpuLoad = RecentsLoadDisplay.Value(18),
                            gpuLoad = RecentsLoadDisplay.Value(42),
                        ),
                        RecentsInfoBarView.Content(
                            style = RecentsInfoBarStyle.ICONS_PILL,
                            freeBytes = 5_200_000_000L,
                            totalBytes = 8_000_000_000L,
                            openCount = 12,
                            lockedCount = 1,
                            cpuLoad = RecentsLoadDisplay.Value(23),
                            gpuLoad = RecentsLoadDisplay.Hidden,
                        ),
                        RecentsInfoBarView.Content(
                            style = RecentsInfoBarStyle.BAR_METER,
                            freeBytes = 6_400_000_000L,
                            totalBytes = 8_000_000_000L,
                            openCount = 4,
                            lockedCount = 0,
                            cpuLoad = RecentsLoadDisplay.Hidden,
                            gpuLoad = RecentsLoadDisplay.Value(55),
                        ),
                        RecentsInfoBarView.Content(
                            style = RecentsInfoBarStyle.DASHBOARD_MINI,
                            freeBytes = 1_100_000_000L,
                            totalBytes = 8_000_000_000L,
                            openCount = 9,
                            lockedCount = 3,
                            cpuLoad = RecentsLoadDisplay.Value(31),
                            gpuLoad = RecentsLoadDisplay.Value(61),
                        ),
                    )
                    for (content in samples) {
                        val pill = RecentsInfoBarView(context)
                        pill.setContent(content)
                        container.addView(
                            pill,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                gravity = Gravity.CENTER_HORIZONTAL
                                topMargin = 6
                                bottomMargin = 6
                            },
                        )
                    }
                    val bitmap = renderView(container, 411, null)
                    val suffix = if (language.startsWith("de")) "de" else "en"
                    val theme = if (night) "dark" else "light"
                    captureBitmap("recents_info_bar_${suffix}_${theme}", bitmap)
                }
            } finally {
                Locale.setDefault(oldLocale)
            }
        }
    }

    @Test
    fun recentsInfoBarLoadStates() {
        val oldLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            for (night in listOf(false, true)) {
                val context = localizedContext(application, "en-US", night)
                val background = if (night) Color.rgb(28, 27, 31) else Color.rgb(246, 247, 251)
                for (style in RecentsInfoBarStyle.entries) {
                    val container = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setBackgroundColor(background)
                        setPadding(16, 16, 16, 16)
                    }
                    val states = listOf(
                        RecentsLoadDisplay.Value(0),
                        RecentsLoadDisplay.Value(7),
                        RecentsLoadDisplay.Value(100),
                        RecentsLoadDisplay.Placeholder,
                    )
                    for (gpu in states) {
                        val pill = RecentsInfoBarView(context)
                        pill.setContent(
                            RecentsInfoBarView.Content(
                                style = style,
                                freeBytes = 3_400_000_000L,
                                totalBytes = 8_000_000_000L,
                                openCount = 7,
                                lockedCount = 2,
                                cpuLoad = RecentsLoadDisplay.Value(18),
                                gpuLoad = gpu,
                            ),
                        )
                        container.addView(
                            pill,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                            ).apply {
                                gravity = Gravity.CENTER_HORIZONTAL
                                topMargin = 6
                                bottomMargin = 6
                            },
                        )
                    }
                    val theme = if (night) "dark" else "light"
                    captureBitmap("recents_info_bar_gpu_${style.storageKey}_$theme", renderView(container, 411, null))
                }
            }
        } finally {
            Locale.setDefault(oldLocale)
        }
    }

    @Test
    fun recentsInfoBarLoadsKeepWidthAcrossDirectionsFontSizesAndAccessibility() {
        for (language in listOf("en-US", "ar-XB")) {
            for (fontScale in listOf(1f, 1.5f)) {
                val config = Configuration(application.resources.configuration).apply {
                    setLocale(Locale.forLanguageTag(language))
                    this.fontScale = fontScale
                }
                val context = application.createConfigurationContext(config)
                for (style in RecentsInfoBarStyle.entries) {
                    val states = listOf(
                        RecentsLoadDisplay.Value(0),
                        RecentsLoadDisplay.Value(7),
                        RecentsLoadDisplay.Value(100),
                        RecentsLoadDisplay.Placeholder,
                    )
                    val widths = states.map { gpu ->
                        val view = RecentsInfoBarView(context)
                        view.setContent(
                            RecentsInfoBarView.Content(
                                style = style,
                                freeBytes = 3_400_000_000L,
                                totalBytes = 8_000_000_000L,
                                openCount = 7,
                                lockedCount = 2,
                                cpuLoad = RecentsLoadDisplay.Value(18),
                                gpuLoad = gpu,
                            ),
                        )
                        view.measure(
                            View.MeasureSpec.makeMeasureSpec(
                                context.resources.displayMetrics.widthPixels,
                                View.MeasureSpec.AT_MOST,
                            ),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                        )
                        if (fontScale <= 1f) {
                            assertTrue(
                                "reserved width does not fit $style in $language at font $fontScale",
                                view.contentFits(),
                            )
                        }
                        view.measuredWidth
                    }
                    assertEquals(
                        "width changed for $style in $language at font $fontScale: $widths",
                        1,
                        widths.toSet().size,
                    )
                }
            }
        }
        val context = localizedContext(application, "en-US", false)
        val view = RecentsInfoBarView(context)
        view.setContent(
            RecentsInfoBarView.Content(
                style = RecentsInfoBarStyle.MINIMAL,
                freeBytes = 3_400_000_000L,
                totalBytes = 8_000_000_000L,
                openCount = 7,
                lockedCount = 2,
                cpuLoad = RecentsLoadDisplay.Value(18),
                gpuLoad = RecentsLoadDisplay.Value(7),
            ),
        )
        assertTrue(view.contentDescription.toString().contains("CPU 18%"))
        assertTrue(view.contentDescription.toString().contains("GPU 7%"))
        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, view.accessibilityLiveRegion)
        view.setContent(
            RecentsInfoBarView.Content(
                style = RecentsInfoBarStyle.MINIMAL,
                freeBytes = 3_400_000_000L,
                totalBytes = 8_000_000_000L,
                openCount = 7,
                lockedCount = 2,
                cpuLoad = RecentsLoadDisplay.Value(18),
                gpuLoad = RecentsLoadDisplay.Placeholder,
            ),
        )
        assertTrue(view.contentDescription.toString().contains("GPU --%"))
        assertFalse(view.contentDescription.toString().contains("GPU 0%"))
    }

    @Test
    fun recentsIconStrip() {
        val oldLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            for (night in listOf(false, true)) {
                val context = localizedContext(application, "en-US", night)
                val background = if (night) Color.rgb(28, 27, 31) else Color.rgb(246, 247, 251)
                val strip = RecentsIconStripView(context)
                val colors = listOf(
                    Color.rgb(59, 130, 246),
                    Color.rgb(16, 185, 129),
                    Color.rgb(245, 158, 11),
                    Color.rgb(239, 68, 68),
                )
                val entries = colors.mapIndexed { index, color ->
                    val task = Task()
                    task.icon = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 10f
                        setColor(color)
                    }
                    val container = Mockito.mock(TaskContainer::class.java)
                    Mockito.`when`(container.task).thenReturn(task)
                    RecentsIconStripView.Entry(
                        item = RecentsIconStripItem(
                            taskId = index + 1,
                            packageName = "org.upbox.dummy.p00${index + 1}",
                            contentDescription = "App ${index + 1}",
                            isFocused = index == 1,
                            isLocked = index == 2,
                        ),
                        container = container,
                    )
                }
                strip.visibility = View.VISIBLE
                strip.alpha = 1f
                strip.setInsets(Rect())
                strip.submit(entries, {}, { _, _ -> })
                val root = FrameLayout(context).apply {
                    setBackgroundColor(background)
                    setPadding(0, 24, 0, 24)
                }
                root.addView(
                    strip,
                    FrameLayout.LayoutParams(
                        411,
                        48,
                        Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL,
                    ),
                )
                val theme = if (night) "dark" else "light"
                captureBitmap("recents_icon_strip_$theme", renderView(root, 411, 96))
            }
        } finally {
            Locale.setDefault(oldLocale)
        }
    }

    @Test
    fun workProfileBadges() {
        val context = application
        UpboxBadgeController.install(context)
        val configs = listOf(
            "stock" to BadgeConfig(),
            "icon" to BadgeConfig(style = BadgeStyle.ICON),
            "dot" to BadgeConfig(
                style = BadgeStyle.DOT,
                backgroundColor = 0xFF1A73E8.toInt(),
            ),
            "ring" to BadgeConfig(
                style = BadgeStyle.RING,
                foregroundColor = 0xFFD93025.toInt(),
                backgroundColor = 0xFFFFF3E0.toInt(),
            ),
            "no-bg" to BadgeConfig(
                style = BadgeStyle.ICON,
                foregroundColor = Color.WHITE,
                drawBackground = false,
            ),
        )
        val labels = configs.map { it.first }
        val bitmap = composeBadgeSheet(context, labels) { canvas, x, y, size, label, tileDark ->
            val config = configs.first { it.first == label }.second
            badgeStore(context).write(config)
            drawSampleIcon(canvas, x, y, size, tileDark)
            drawWorkBadge(context, canvas, x, y, size)
            drawLabel(canvas, label, x, y + size + 16f, tileDark)
        }
        StyleRepository.reset(context)
        badgeStore(context).reset()
        captureBitmap("work_profile_badges", bitmap)
    }

    @Test
    fun notificationBadges() {
        val context = application
        val tiles = listOf(
            "dot" to BadgeStyleConfig(),
            "number" to BadgeStyleConfig(
                mode = BadgeMode.NUMBER,
                shape = BadgeShape.PILL,
                backgroundSource = BadgeBackgroundSource.CUSTOM,
                backgroundColor = 0xFFD93025.toInt(),
                borderEnabled = true,
                borderColor = Color.WHITE,
                numberColor = Color.WHITE,
            ),
            "rounded" to BadgeStyleConfig(
                mode = BadgeMode.NUMBER,
                shape = BadgeShape.ROUNDED_SQUARE,
                backgroundSource = BadgeBackgroundSource.APP_ICON,
            ),
            "square" to BadgeStyleConfig(
                mode = BadgeMode.DOT,
                shape = BadgeShape.SQUARE,
                backgroundSource = BadgeBackgroundSource.CUSTOM,
                backgroundColor = 0xFF188038.toInt(),
            ),
            "99+" to BadgeStyleConfig(
                mode = BadgeMode.NUMBER,
                shape = BadgeShape.CIRCLE,
                backgroundSource = BadgeBackgroundSource.STOCK,
                borderEnabled = true,
                borderColor = 0xFFFFC107.toInt(),
                numberColor = Color.WHITE,
            ),
        )
        val counts = listOf(1, 12, 5, 3, 120)
        val labels = tiles.map { it.first }
        val bitmap = composeBadgeSheet(context, labels) { canvas, x, y, size, label, tileDark ->
            val index = tiles.indexOfFirst { it.first == label }
            StyleRepository.write(
                context,
                StyleConfig(badge = tiles[index].second),
            )
            drawNotificationSample(context, canvas, x, y, size, counts[index], tileDark)
            drawLabel(canvas, label, x, y + size + 16f, tileDark)
        }
        StyleRepository.reset(context)
        captureBitmap("notification_badges", bitmap)
    }

    @Test
    fun folderIconPreviews() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val styles = listOf(
            FolderPreviewStyle.GRID to com.android.launcher3.R.string.upbox_folder_preview_grid,
            FolderPreviewStyle.STACK to com.android.launcher3.R.string.upbox_folder_preview_stack,
            FolderPreviewStyle.FIRST_APP to com.android.launcher3.R.string.upbox_folder_preview_first_app,
        )
        val cell = 120
        try {
            for (language in listOf("en-US", "de-DE")) {
                for (night in listOf(false, true)) {
                    val localized = localizedContext(application, language, night)
                    val wrapper = FolderTestContext(activity, night)
                    val background =
                        if (night) Color.rgb(28, 27, 31) else Color.rgb(246, 247, 251)
                    val bitmap = Bitmap.createBitmap(cell * styles.size, 148, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(background)
                    for ((index, entry) in styles.withIndex()) {
                        val (style, labelRes) = entry
                        StyleRepository.write(
                            wrapper,
                            StyleConfig(
                                folder = FolderStyleConfig(
                                    previewStyle = style,
                                    iconBackgroundColor = 0xFFD6E2FF.toInt(),
                                    iconBorderEnabled = true,
                                    iconBorderColor = 0xFF7C8CA8.toInt(),
                                    iconShape = "roundedSquare",
                                ),
                            ),
                        )
                        val folderInfo = FolderInfo().apply {
                            id = 7
                            title = "Folder"
                            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
                            screenId = 0
                            cellX = 0
                            cellY = 0
                            spanX = 1
                            spanY = 1
                            rank = 0
                        }
                        val colors = listOf(
                            Color.rgb(59, 130, 246),
                            Color.rgb(16, 185, 129),
                            Color.rgb(245, 158, 11),
                            Color.rgb(239, 68, 68),
                            Color.rgb(139, 92, 246),
                            Color.rgb(236, 72, 153),
                        )
                        colors.forEachIndexed { itemIndex, color ->
                            val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                            val itemCanvas = Canvas(bmp)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                this.color = color
                            }
                            itemCanvas.drawRoundRect(RectF(4f, 4f, 92f, 92f), 22f, 22f, paint)
                            paint.color = Color.WHITE
                            itemCanvas.drawCircle(48f, 48f, 16f, paint)
                            folderInfo.add(
                                TestWorkspaceItemInfo().apply {
                                    title = "App ${itemIndex + 1}"
                                    intent = android.content.Intent()
                                    this.bitmap = BitmapInfo(bmp, color)
                                },
                            )
                        }
                        val folderIcon = FolderIcon.inflateIcon(
                            com.android.launcher3.R.layout.folder_icon,
                            wrapper,
                            null,
                            folderInfo,
                        )
                        folderIcon.setTextVisible(false)
                        folderIcon.measure(
                            View.MeasureSpec.makeMeasureSpec(cell, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(148, View.MeasureSpec.AT_MOST),
                        )
                        folderIcon.layout(0, 0, cell, folderIcon.measuredHeight)
                        canvas.save()
                        canvas.translate((index * cell).toFloat(), 0f)
                        folderIcon.draw(canvas)
                        canvas.restore()
                        drawLabel(
                            canvas,
                            localized.getString(labelRes),
                            (index * cell + 8).toFloat(),
                            142f,
                            night,
                        )
                    }
                    StyleRepository.reset(wrapper)
                    val lang = if (language.startsWith("de")) "de" else "en"
                    val theme = if (night) "dark" else "light"
                    captureBitmap("folder_icon_previews_${lang}_${theme}", bitmap)
                }
            }
        } finally {
            StyleRepository.reset(application)
        }
    }

    private fun composeBadgeSheet(
        context: Context,
        labels: List<String>,
        drawTile: (Canvas, Float, Float, Float, String, Boolean) -> Unit,
    ): Bitmap {
        val size = 64f
        val padding = 24f
        val gap = 20f
        val columnWidth = size + gap * 2
        val width = (columnWidth * labels.size + padding).toInt()
        val height = (padding * 2 + (size + 44f) * 2 + gap).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        canvas.drawColor(if (dark) Color.rgb(28, 27, 33) else Color.rgb(246, 247, 251))
        for ((row, tileDark) in listOf(false, true).withIndex()) {
            val yTop = padding + row * (size + 44f + gap)
            val bandHeight = size + 36f
            canvas.drawRect(
                0f,
                yTop - 12f,
                width.toFloat(),
                yTop + bandHeight,
                Paint().apply {
                    color = if (tileDark) Color.rgb(28, 27, 33) else Color.rgb(255, 255, 255)
                },
            )
            for ((col, label) in labels.withIndex()) {
                val x = padding + col * columnWidth
                drawTile(canvas, x, yTop, size, label, tileDark)
            }
        }
        return bitmap
    }

    private fun drawLabel(canvas: Canvas, text: String, x: Float, y: Float, dark: Boolean) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.rgb(220, 222, 228) else Color.rgb(60, 64, 72)
            textSize = 12f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        canvas.drawText(text, x, y, paint)
    }

    private fun drawSampleIcon(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        dark: Boolean,
    ) {
        val radius = size * 0.24f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) Color.rgb(138, 180, 248) else Color.rgb(76, 111, 255)
        }
        canvas.drawRoundRect(RectF(x, y, x + size, y + size), radius, radius, paint)
        paint.color = Color.argb(230, 255, 255, 255)
        canvas.drawCircle(x + size / 2f, y + size / 2f, size * 0.18f, paint)
    }

    private fun drawWorkBadge(ctx: Context, canvas: Canvas, x: Float, y: Float, size: Float) {
        val badge = UserBadgeDrawable(
            ctx,
            com.android.launcher3.icons.R.drawable.ic_work_app_badge,
            com.android.launcher3.icons.R.color.badge_tint_work,
            false,
            null,
        )
        val badgeSize = size * 0.52f
        val badgeX = x + size - badgeSize * 0.9f
        val badgeY = y + size - badgeSize * 0.9f
        badge.setBounds(
            badgeX.toInt(),
            badgeY.toInt(),
            (badgeX + badgeSize).toInt(),
            (badgeY + badgeSize).toInt(),
        )
        badge.draw(canvas)
    }

    private fun drawNotificationSample(
        ctx: Context,
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        count: Int,
        dark: Boolean,
    ) {
        drawSampleIcon(canvas, x, y, size, dark)
        val iconSize = size.toInt()
        val iconBounds = Rect(x.toInt(), y.toInt(), (x + size).toInt(), (y + size).toInt())
        val shapePath = Path().apply {
            addRoundRect(
                RectF(0f, 0f, iconSize.toFloat(), iconSize.toFloat()),
                iconSize * 0.24f,
                iconSize * 0.24f,
                Path.Direction.CW,
            )
        }
        val renderer = DotRenderer(
            iconSize,
            shapePath,
            iconSize,
            true,
            Typeface.DEFAULT_BOLD,
            0,
            0,
        )
        val params = DotRenderer.DrawParams().apply {
            this.iconBounds = iconBounds
            dotColor = 0xFFE5484D.toInt()
            appColor = if (dark) Color.rgb(138, 180, 248) else Color.rgb(76, 111, 255)
            scale = 1f
            leftAlign = false
        }
        StyleHooks.drawNotificationBadge(
            context = ctx,
            canvas = canvas,
            renderer = renderer,
            params = params,
            count = count,
            iconSize = iconSize,
            appColor = params.appColor,
        )
    }
}

internal class TestWorkspaceItemInfo : WorkspaceItemInfo() {
    private val lookupFlag: CacheLookupFlag = Mockito.mock(CacheLookupFlag::class.java)

    override fun getMatchingLookupFlag(): CacheLookupFlag = lookupFlag
}

internal open class FolderTestContext(
    base: Context,
    night: Boolean,
) : ContextThemeWrapper(
    base,
    if (night) {
        com.android.launcher3.R.style.LauncherTheme_Dark
    } else {
        com.android.launcher3.R.style.LauncherTheme
    },
), ActivityContext {
    private val profile by lazy {
        InvariantDeviceProfile.INSTANCE.get(this).getDeviceProfile(this)
    }
    private val changeListeners = mutableListOf<DeviceProfile.OnDeviceProfileChangeListener>()
    private val component: ActivityContextComponent =
        Mockito.mock(ActivityContextComponent::class.java)
    private val viewCache: ViewCache = ViewCache()
    override val lifecycle: Lifecycle = Mockito.mock(Lifecycle::class.java)
    override val savedStateRegistry: SavedStateRegistry = Mockito.mock(SavedStateRegistry::class.java)
    private val ownerCleanupSet: WeakCleanupSet = Mockito.mock(WeakCleanupSet::class.java)

    override fun getActivityComponent(): ActivityContextComponent = component
    override fun getDeviceProfile(): DeviceProfile = profile
    override fun getDragLayer(): BaseDragLayer<*>? = null
    override fun getOnDeviceProfileChangeListeners(): MutableList<DeviceProfile.OnDeviceProfileChangeListener> =
        changeListeners
    override fun getViewCache(): ViewCache = viewCache
    override fun getDotInfoForItem(info: ItemInfo?): DotInfo? = null
    override fun getOwnerCleanupSet(): WeakCleanupSet = ownerCleanupSet
}
