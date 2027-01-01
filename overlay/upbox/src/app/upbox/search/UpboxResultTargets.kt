// upbox: search targets for Nextcloud files and calendar events plus their open intents.
package app.upbox.search

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Process
import android.provider.CalendarContract
import androidx.core.net.toUri
import app.lawnchair.search.adapter.SETTINGS
import app.lawnchair.search.adapter.SearchActionCompat
import app.lawnchair.search.adapter.SearchTargetCompat
import app.lawnchair.search.adapter.SearchTargetFactory
import app.upbox.search.model.NextcloudSearchEntry
import com.android.app.search.LayoutType
import com.android.launcher3.R
import java.text.DateFormat
import java.util.Date

data class UpboxCalendarEvent(
    val id: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val location: String?,
)

object UpboxResultTargets {
    fun createNextcloudTarget(context: Context, entry: NextcloudSearchEntry): SearchTargetCompat {
        val subtitle = entry.subline.ifBlank { entry.path.orEmpty() }
        val intent = nextcloudOpenIntent(context, entry.resourceUrl)
        return createRowTarget(
            context = context,
            id = "upbox_nextcloud:${entry.id}",
            title = entry.title,
            subtitle = subtitle,
            iconRes = R.drawable.upbox_search_file_icon,
            intent = intent,
        )
    }

    fun createCalendarTarget(context: Context, event: UpboxCalendarEvent): SearchTargetCompat {
        val dateFormat = if (event.allDay) {
            DateFormat.getDateInstance(DateFormat.MEDIUM)
        } else {
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        }
        val time = dateFormat.format(Date(event.start))
        val subtitle = if (event.location.isNullOrBlank()) time else "$time · ${event.location}"
        return createRowTarget(
            context = context,
            id = "upbox_calendar:${event.id}",
            title = event.title,
            subtitle = subtitle,
            iconRes = R.drawable.upbox_search_calendar_icon,
            intent = calendarOpenIntent(context, event),
        )
    }

    private fun createRowTarget(
        context: Context,
        id: String,
        title: String,
        subtitle: String,
        iconRes: Int,
        intent: Intent,
    ): SearchTargetCompat {
        val action = SearchActionCompat.Builder(id, title)
            .setIcon(Icon.createWithResource(context, iconRes))
            .setSubtitle(subtitle)
            .setIntent(intent)
            .build()
        return SearchTargetFactory.createSearchTarget(
            id = id,
            action = action,
            layoutType = LayoutType.ICON_SLICE,
            targetCompat = SearchTargetCompat.RESULT_TYPE_SETTING_TILE,
            pkg = SETTINGS,
        )
    }

    private fun nextcloudOpenIntent(context: Context, resourceUrl: String): Intent {
        val uri = resourceUrl.toUri()
        val browserIntent = Intent(Intent.ACTION_VIEW, uri)
        val nextcloudPackages = listOf("com.nextcloud.client", "com.owncloud.android")
        for (pkg in nextcloudPackages) {
            if (context.packageManager.getLaunchIntentForPackage(pkg) == null) continue
            val appIntent = Intent(Intent.ACTION_VIEW, uri).setPackage(pkg)
            if (appIntent.resolveActivity(context.packageManager) != null) return appIntent
        }
        return browserIntent
    }

    private fun calendarOpenIntent(context: Context, event: UpboxCalendarEvent): Intent {
        val uri = CalendarContract.Events.CONTENT_URI.buildUpon()
            .appendPath(event.id.toString())
            .build()
        val intent = Intent(Intent.ACTION_VIEW)
            .setData(uri)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, event.allDay)
        if (intent.resolveActivity(context.packageManager) != null) return intent
        val calendarPackages = listOf("com.android.calendar", "org.lineageos.etar")
        for (pkg in calendarPackages) {
            context.packageManager.getLaunchIntentForPackage(pkg)?.let { return it }
        }
        return intent
    }
}
