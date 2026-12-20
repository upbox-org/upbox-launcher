package app.upbox.recents

import android.graphics.Rect
import app.upbox.recents.model.RecentsActionBarLayoutPolicy
import com.android.launcher3.DeviceProfile

/** Bridges DeviceProfile taskbar metrics to the Recents action bar geometry policy. */
object RecentsActionBarLayout {
    @JvmStatic
    fun bottomMarginPx(dp: DeviceProfile, baseMarginPx: Int): Int =
        RecentsActionBarLayoutPolicy.bottomMarginPx(baseMarginPx, clearancePx(dp))

    @JvmStatic
    fun bottomMarginPxForTask(dp: DeviceProfile, taskBottomPx: Int): Int =
        bottomMarginPx(
            dp,
            dp.deviceProperties.heightPx - taskBottomPx -
                dp.overviewProfile.actionsTopMarginPx - dp.overviewProfile.actionsHeight,
        )

    @JvmStatic
    fun taskShiftPx(dp: DeviceProfile, taskSize: Rect): Int {
        val clearance = clearancePx(dp)
        if (clearance <= 0) return 0
        return RecentsActionBarLayoutPolicy.taskShiftPx(
            displayHeightPx = dp.deviceProperties.heightPx,
            taskBottomPx = taskSize.bottom,
            actionsTopMarginPx = dp.overviewProfile.actionsTopMarginPx,
            actionsHeightPx = dp.overviewProfile.actionsHeight,
            taskbarClearancePx = clearance,
        )
    }

    @JvmStatic
    fun phoneTaskbarClearancePx(dp: DeviceProfile): Int = clearancePx(dp)

    private fun clearancePx(dp: DeviceProfile): Int =
        RecentsActionBarLayoutPolicy.phoneTaskbarClearancePx(
            isTaskbarPresent = dp.isTaskbarPresent,
            isTablet = dp.deviceProperties.isTablet,
            taskbarHeightPx = dp.taskbarProfile.height,
            taskbarBottomMarginPx = dp.taskbarProfile.bottomMargin,
        )
}
