package app.upbox.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import app.upbox.recents.RecentsIconStripView
import app.upbox.recents.RecentsPowerPrefs
import app.upbox.recents.model.RecentsIconStripItem
import app.upbox.recents.model.RecentsStripBadgeMode
import app.upbox.recents.model.RecentsStripBadgeSize
import app.upbox.style.StyleRepository
import app.upbox.style.model.BadgeBackgroundSource
import app.upbox.style.model.BadgeShape
import app.upbox.style.model.BadgeStyleConfig
import app.upbox.style.model.StyleConfig
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.FastBitmapDrawable
import com.android.quickstep.views.TaskContainer
import com.android.systemui.shared.recents.model.Task
import java.util.Locale
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.robolectric.Shadows.shadowOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RuntimeEnvironment

/** Quick strip pictures with the home badge style, profile counts and lock mark. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class RecentsIconStripScreenshotTest {

    private val badgeStyle = BadgeStyleConfig(
        shape = BadgeShape.PILL,
        backgroundSource = BadgeBackgroundSource.CUSTOM,
        backgroundColor = 0xFFE5484D.toInt(),
        borderEnabled = true,
        borderColor = 0xFFFFFFFF.toInt(),
        borderWidthDp = 1.5f,
        numberColor = 0xFFFFFFFF.toInt(),
    )

    @Test
    fun badgesDotLightAndDark() = captureBadges(
        "recents_icon_strip_badge_dot",
        RecentsStripBadgeMode.DOT,
        RecentsStripBadgeSize.SMALL,
    )

    @Test
    fun badgesNumberLightAndDark() = captureBadges(
        "recents_icon_strip_badge_number",
        RecentsStripBadgeMode.NUMBER,
        RecentsStripBadgeSize.SMALL,
    )

    @Test
    fun badgesNumberLargeLightAndDark() = captureBadges(
        "recents_icon_strip_badge_number_large",
        RecentsStripBadgeMode.NUMBER,
        RecentsStripBadgeSize.LARGE,
    )

    @Test
    fun lockedWorkAppWithNumberTwelve() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = RecentsPowerPrefs.get(app)
        val oldStyle = StyleRepository.config(app)
        try {
            StyleRepository.write(app, StyleConfig(badge = badgeStyle))
            prefs.setIconStripBadgeMode(RecentsStripBadgeMode.NUMBER)
            prefs.setIconStripBadgeSize(RecentsStripBadgeSize.SMALL)
            val oldLocale = Locale.getDefault()
            Locale.setDefault(Locale.US)
            try {
                val context = localizedContext(app, "en-US", false)
                val strip = RecentsIconStripView(context)
                strip.setBadgeOptions(RecentsStripBadgeMode.NUMBER, RecentsStripBadgeSize.SMALL)
                val colors = listOf(
                    Color.rgb(59, 130, 246),
                    Color.rgb(16, 185, 129),
                    Color.rgb(245, 158, 11),
                    Color.rgb(239, 68, 68),
                )
                val entries = colors.mapIndexed { index, color ->
                    val work = index == 1 || index == 3
                    val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { setColor(color) }
                    Canvas(bitmap).drawRoundRect(RectF(4f, 4f, 92f, 92f), 20f, 20f, paint)
                    val info = BitmapInfo.of(bitmap, color).apply {
                        if (work) flags = BitmapInfo.FLAG_WORK
                    }
                    val icon: FastBitmapDrawable = info.newIcon(context)
                    val task = Task().apply {
                        this.icon = icon
                        colorPrimary = color
                    }
                    val container = Mockito.mock(TaskContainer::class.java)
                    Mockito.`when`(container.task).thenReturn(task)
                    RecentsIconStripView.Entry(
                        item = RecentsIconStripItem(
                            taskId = index + 1,
                            packageName = "org.upbox.dummy.p00${index + 1}",
                            contentDescription = "App ${index + 1}",
                            isFocused = index == 1,
                            isLocked = index == 1 || index == 2,
                            notificationCount = listOf(1, 12, 120, 0)[index],
                        ),
                        container = container,
                    )
                }
                strip.visibility = View.VISIBLE
                strip.alpha = 1f
                strip.setInsets(android.graphics.Rect())
                strip.submit(entries, {}, { _, _ -> })
                val root = FrameLayout(context).apply {
                    setBackgroundColor(Color.rgb(246, 247, 251))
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
                captureBitmap("recents_icon_strip_badge_work_lock", renderView(root, 411, 96))
            } finally {
                Locale.setDefault(oldLocale)
            }
        } finally {
            prefs.setIconStripBadgeMode(RecentsStripBadgeMode.OFF)
            prefs.setIconStripBadgeSize(RecentsStripBadgeSize.SMALL)
            StyleRepository.write(app, oldStyle)
        }
    }

    @Test
    fun fadesWithFourteenEntriesInTheMiddle() {
        val app = RuntimeEnvironment.getApplication()
        val oldLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val context = localizedContext(app, "en-US", false)
            val strip = RecentsIconStripView(context)
            val colors = (0 until 14).map { index ->
                Color.HSVToColor(floatArrayOf((index * 360f / 14f) % 360f, 0.72f, 0.9f))
            }
            val entries = colors.mapIndexed { index, color ->
                val task = Task()
                task.icon = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 10f
                    setColor(color)
                }
                task.colorPrimary = color
                val container = Mockito.mock(TaskContainer::class.java)
                Mockito.`when`(container.task).thenReturn(task)
                RecentsIconStripView.Entry(
                    item = RecentsIconStripItem(
                        taskId = index + 1,
                        packageName = "org.upbox.dummy.p0${index + 1}",
                        contentDescription = "App ${index + 1}",
                        isFocused = index == 6,
                        isLocked = false,
                    ),
                    container = container,
                )
            }
            strip.visibility = View.VISIBLE
            strip.alpha = 1f
            strip.setInsets(android.graphics.Rect())
            strip.submit(entries, {}, { _, _ -> })
            strip.centerOn(6, smooth = false)
            val root = FrameLayout(context).apply {
                setBackgroundColor(Color.rgb(246, 247, 251))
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
            val widthSpec = View.MeasureSpec.makeMeasureSpec(411, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(96, View.MeasureSpec.EXACTLY)
            repeat(4) {
                shadowOf(Looper.getMainLooper()).idle()
                root.measure(widthSpec, heightSpec)
                root.layout(0, 0, 411, 96)
                shadowOf(Looper.getMainLooper()).idle()
            }
            val bitmap = Bitmap.createBitmap(411, 96, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            captureBitmap("recents_icon_strip_fades", bitmap)
        } finally {
            Locale.setDefault(oldLocale)
        }
    }

    @Test
    fun legacyLockDotIsClipped() {
        val bitmap = Bitmap.createBitmap(360, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(246, 247, 251))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val size = 160f
        val left = 40f
        val top = 40f
        val clip = Path().apply {
            addCircle(left + size / 2f, top + size / 2f, size / 2f, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(clip)
        paint.color = Color.rgb(76, 111, 255)
        canvas.drawRoundRect(RectF(left + 16f, top + 16f, left + size - 16f, top + size - 16f), 32f, 32f, paint)
        // Old lock dot: 9 dp at TOP|END with a 2 dp margin inside the 40 dp item.
        val scale = size / 40f
        val dot = 9f * scale
        val dotLeft = left + (40f - 2f) * scale - dot
        val dotTop = top + 2f * scale
        paint.color = Color.rgb(255, 193, 7)
        canvas.drawOval(RectF(dotLeft, dotTop, dotLeft + dot, dotTop + dot), paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.color = Color.rgb(255, 255, 255)
        canvas.drawCircle(left + size / 2f, top + size / 2f, size / 2f - 2f, paint)
        canvas.restore()
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(50, 54, 62)
        paint.textSize = 14f
        canvas.drawText("old lock dot at TOP|END: cut by the round item", 18f, 24f, paint)
        captureBitmap("recents_icon_strip_legacy_dot", bitmap)
    }

    private fun captureBadges(prefix: String, mode: RecentsStripBadgeMode, size: RecentsStripBadgeSize) {
        val app = RuntimeEnvironment.getApplication()
        val prefs = RecentsPowerPrefs.get(app)
        val oldStyle = StyleRepository.config(app)
        try {
            StyleRepository.write(app, StyleConfig(badge = badgeStyle))
            prefs.setIconStripBadgeMode(mode)
            prefs.setIconStripBadgeSize(size)
            val oldLocale = Locale.getDefault()
            Locale.setDefault(Locale.US)
            try {
                for (night in listOf(false, true)) {
                    val context = localizedContext(app, "en-US", night)
                    val background = if (night) Color.rgb(28, 27, 31) else Color.rgb(246, 247, 251)
                    val strip = RecentsIconStripView(context)
                    strip.setBadgeOptions(mode, size)
                    val colors = listOf(
                        Color.rgb(59, 130, 246),
                        Color.rgb(16, 185, 129),
                        Color.rgb(245, 158, 11),
                        Color.rgb(239, 68, 68),
                        Color.rgb(139, 92, 246),
                    )
                    val counts = listOf(1, 12, 120, 3, 0)
                    val entries = colors.mapIndexed { index, color ->
                        val task = Task()
                        task.icon = GradientDrawable().apply {
                            shape = GradientDrawable.RECTANGLE
                            cornerRadius = 10f
                            setColor(color)
                        }
                        task.colorPrimary = color
                        val container = Mockito.mock(TaskContainer::class.java)
                        Mockito.`when`(container.task).thenReturn(task)
                        RecentsIconStripView.Entry(
                            item = RecentsIconStripItem(
                                taskId = index + 1,
                                packageName = "org.upbox.dummy.p00${index + 1}",
                                contentDescription = "App ${index + 1}",
                                isFocused = index == 1,
                                isLocked = index == 2,
                                notificationCount = counts[index],
                            ),
                            container = container,
                        )
                    }
                    strip.visibility = View.VISIBLE
                    strip.alpha = 1f
                    strip.setInsets(android.graphics.Rect())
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
                    captureBitmap("${prefix}_$theme", renderView(root, 411, 96))
                }
            } finally {
                Locale.setDefault(oldLocale)
            }
        } finally {
            prefs.setIconStripBadgeMode(RecentsStripBadgeMode.OFF)
            prefs.setIconStripBadgeSize(RecentsStripBadgeSize.SMALL)
            StyleRepository.write(app, oldStyle)
        }
    }
}
