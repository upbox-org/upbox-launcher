/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. The upstream-side hooks are reduced to these one-line calls.
 */

package app.upbox.gestures

import com.android.launcher3.Launcher

/**
 * Small surface the upstream files call. It keeps the patches to LawnchairLauncher and
 * WorkspaceTouchListener as small as possible; all logic stays in the overlay.
 */
object UpboxGestureHooks {

    /** WorkspaceTouchListener records every ACTION_DOWN that landed on empty workspace. */
    @JvmStatic
    fun noteEmptySpaceDown(launcher: Launcher, eventTime: Long) {
        (launcher as? app.lawnchair.LawnchairLauncher)
            ?.let { UpboxGestureManager.get(it).noteEmptySpaceDown(eventTime) }
    }

    @JvmStatic
    fun reactsToSwipe(diff: Float, velocity: Float): Boolean =
        app.upbox.actions.model.ItemSwipeDisambiguation.reactsToSwipe(diff, velocity)
}
