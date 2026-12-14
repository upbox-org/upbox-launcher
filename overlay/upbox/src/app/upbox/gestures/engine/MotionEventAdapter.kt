/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher. Only the package was renamed.
 */

package app.upbox.gestures.engine

import android.view.MotionEvent

/**
 * Thin bridge between Android [MotionEvent]s and the platform independent [TouchSample].
 *
 * [toSample] reuses one sample and its pointers. The result is only valid until the next call,
 * which is how the touch controller and the test pad use it: read it, hand it to the recognizer,
 * then return. The recognizer copies the values it still needs.
 */
object MotionEventAdapter {

    private val pointers = ArrayList<TouchPointer>(4)
    private val sparePointers = ArrayList<TouchPointer>(4)
    private val sample = TouchSample(TouchAction.CANCEL, 0L, pointers)

    /** Returns null for actions the recognizer does not care about (hover, outside, scroll...). */
    fun toSample(ev: MotionEvent): TouchSample? {
        val action = when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> TouchAction.DOWN
            MotionEvent.ACTION_POINTER_DOWN -> TouchAction.POINTER_DOWN
            MotionEvent.ACTION_MOVE -> TouchAction.MOVE
            MotionEvent.ACTION_POINTER_UP -> TouchAction.POINTER_UP
            MotionEvent.ACTION_UP -> TouchAction.UP
            MotionEvent.ACTION_CANCEL -> TouchAction.CANCEL
            else -> return null
        }
        val count = ev.pointerCount
        while (pointers.size > count) sparePointers.add(pointers.removeAt(pointers.lastIndex))
        while (pointers.size < count) {
            pointers.add(
                if (sparePointers.isNotEmpty()) sparePointers.removeAt(sparePointers.lastIndex)
                else TouchPointer(0, 0f, 0f),
            )
        }
        for (i in 0 until count) {
            pointers[i].set(ev.getPointerId(i), ev.getX(i), ev.getY(i))
        }
        sample.action = action
        sample.timeMs = ev.eventTime
        return sample
    }
}
