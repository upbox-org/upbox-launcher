/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. Only the package was renamed.
 */

package app.upbox.gestures.engine

/**
 * Every home screen gesture the launcher can recognize.
 *
 * [fingers] is the number of fingers the gesture uses and [group] is used by the
 * settings screen to group the rows.
 */
enum class GestureKind(val fingers: Int, val group: Group) {
    SWIPE_UP(1, Group.ONE_FINGER),
    SWIPE_DOWN(1, Group.ONE_FINGER),
    SWIPE_LEFT(1, Group.ONE_FINGER),
    SWIPE_RIGHT(1, Group.ONE_FINGER),
    DOUBLE_TAP(1, Group.DOUBLE_TAP),
    DOUBLE_TAP_SWIPE_UP(1, Group.DOUBLE_TAP),
    DOUBLE_TAP_SWIPE_DOWN(1, Group.DOUBLE_TAP),
    TWO_FINGER_SWIPE_UP(2, Group.TWO_FINGERS),
    TWO_FINGER_SWIPE_DOWN(2, Group.TWO_FINGERS),
    PINCH_IN(2, Group.TWO_FINGERS),
    PINCH_OUT(2, Group.TWO_FINGERS),
    ROTATE_CW(2, Group.TWO_FINGERS),
    ROTATE_CCW(2, Group.TWO_FINGERS),
    ;

    enum class Group { ONE_FINGER, DOUBLE_TAP, TWO_FINGERS }

    val isMultiTouch: Boolean get() = fingers > 1
}
