package app.upbox.screenshot

import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.core.app.ApplicationProvider
import app.upbox.search.UpboxCalendarEvent
import app.upbox.search.UpboxResultTargets
import app.upbox.search.model.NextcloudSearchEntry
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.LauncherIcons
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SearchResultTargetsIconTest {
    @Test
    fun nextcloudAndCalendarResultIconsHaveReadableGlyphs() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val targets = listOf(
            "nextcloud" to UpboxResultTargets.createNextcloudTarget(
                context,
                NextcloudSearchEntry(
                    id = "1",
                    title = "Trip plan 2027.ods",
                    subline = "cloud.example.org",
                    resourceUrl = "https://cloud.example.org/index.php/f/1",
                    path = "/Trip plan 2027.ods",
                ),
            ),
            "calendar" to UpboxResultTargets.createCalendarTarget(
                context,
                UpboxCalendarEvent(
                    id = 1L,
                    title = "Made up planning event",
                    start = 1_800_000_000_000L,
                    end = 1_800_003_600_000L,
                    allDay = false,
                    location = "Room 1",
                ),
            ),
        )
        for ((name, target) in targets) {
            val icon = checkNotNull(target.searchAction?.icon) { "$name result has no icon" }
            val drawable = checkNotNull(icon.loadDrawable(context)) { "$name icon does not load" }
            val bitmap = LauncherIcons.obtain(context).use { icons ->
                icons.createBadgedIconBitmap(drawable, BaseIconFactory.IconOptions()).icon
            }
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val opaque = pixels.filter { Color.alpha(it) == 255 }
            val background = opaque.groupingBy { it }.eachCount().maxBy { it.value }.key
            val glyphPixels = opaque.count { contrast(it, background) >= 4.5f }
            assertTrue(
                "$name glyph/background differ (background=${Integer.toHexString(background)}, glyph pixels=$glyphPixels)",
                glyphPixels > 100,
            )
            assertTrue("$name icon is ${drawable.javaClass.name}, not adaptive", drawable is AdaptiveIconDrawable)
        }
    }

    private fun contrast(first: Int, second: Int): Float {
        val a = luminance(first)
        val b = luminance(second)
        return (max(a, b) + 0.05f) / (min(a, b) + 0.05f)
    }

    private fun luminance(color: Int): Float {
        fun channel(value: Int): Float {
            val s = value / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * channel(Color.red(color)) +
            0.7152f * channel(Color.green(color)) +
            0.0722f * channel(Color.blue(color))
    }
}
