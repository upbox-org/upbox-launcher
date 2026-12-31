package app.upbox.badge

import android.content.Context
import android.graphics.drawable.Drawable
import com.android.launcher3.icons.UpboxBadgeOverride
import com.android.launcher3.util.LockedUserState

/**
 * upbox: implementation of the iconloaderlib bridge. It is registered once in
 * LawnchairApp.onCreate and reads the preferences on every badge creation.
 *
 * Only the work-profile badge is replaced. Clone and private-space badges keep
 * their stock glyphs; they use the same drawable class but a different resource
 * id, and showing a briefcase for them would be misleading.
 */
object UpboxBadgeController : UpboxBadgeOverride.Badge {

    fun install(context: Context) {
        UpboxBadgeOverride.setBadge(this)
        val application = context.applicationContext
        LockedUserState.get(application).runOnUserUnlocked(Runnable {
            runCatching { badgeStore(application).migrateBackgroundColor() }
        })
    }

    override fun appliesTo(context: Context, badgeRes: Int): Boolean =
        badgeRes == com.android.launcher3.icons.R.drawable.ic_work_app_badge

    override fun getForeground(context: Context): Drawable? =
        BadgeArt.foreground(context, readBadgeConfig(context))

    override fun getForegroundTint(context: Context): Int? =
        BadgeArt.tint(readBadgeConfig(context))

    override fun getBackgroundColor(context: Context): Int =
        readBadgeConfig(context).backgroundColor

    override fun shouldDrawBackground(context: Context): Boolean =
        readBadgeConfig(context).drawBackground
}
