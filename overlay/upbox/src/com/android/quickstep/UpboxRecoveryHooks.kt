// upbox: input consumer recovery decision bridge.
package com.android.quickstep

import android.content.Context
import app.upbox.recents.model.RecentsRecoveryPolicy
import com.android.quickstep.TopTaskTracker.CachedTaskInfo
import com.android.wm.shell.shared.desktopmode.DesktopState

object UpboxRecoveryHooks {
    @JvmStatic
    fun overviewForHome(
        context: Context,
        containerInterface: BaseContainerInterface<*, *>,
        runningTask: CachedTaskInfo?,
        previousGestureState: GestureState,
    ): Boolean = RecentsRecoveryPolicy.shouldUseOverviewForHome(
        runningTask?.isHomeTask == true,
        containerInterface.createdContainer != null,
        containerInterface.isResumed,
        previousGestureState.isRecentsAnimationRunning,
        DesktopState.fromContext(context).shouldShowHomeBehindDesktop,
    )

    @JvmStatic
    fun abortPending(startPending: Boolean, callbacksMatch: Boolean): Boolean =
        RecentsRecoveryPolicy.shouldAbortPendingStart(startPending, callbacksMatch)
}
