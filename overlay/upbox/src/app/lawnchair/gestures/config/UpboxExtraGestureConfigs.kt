/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005
 * for upbox-launcher.
 *
 * This file lives in the upstream package because GestureHandlerConfig is a sealed class:
 * Kotlin only allows new subclasses in the same package and module.
 */

package app.lawnchair.gestures.config

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap
import app.lawnchair.gestures.handlers.OpenActivityGestureHandler
import app.lawnchair.gestures.handlers.OpenIntentGestureHandler
import com.android.launcher3.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Opens one specific exported activity of an installed app. */
@Serializable
@SerialName("fgOpenActivity")
data class OpenActivity(
    val label: String,
    val packageName: String,
    val className: String,
) : GestureHandlerConfig() {
    override fun getIcon(context: Context): Icon = try {
        Icon.createWithBitmap(
            context.packageManager.getActivityIcon(ComponentName(packageName, className)).toBitmap(),
        )
    } catch (_: Exception) {
        Icon.createWithResource(context, iconRes)
    }

    override fun getLabel(context: Context) = context.getString(R.string.fg_action_open_activity_config, label)
    override fun createHandler(context: Context) = OpenActivityGestureHandler(context, packageName, className)
}

/** Launches an intent written as a URI (https:, tel:, intent:#Intent;...;end). */
@Serializable
@SerialName("fgOpenIntent")
data class OpenIntent(val label: String, val uri: String) : GestureHandlerConfig() {
    override fun getIcon(context: Context): Icon = Icon.createWithResource(context, iconRes)
    override fun getLabel(context: Context) = context.getString(R.string.fg_action_open_intent_config, label)
    override fun createHandler(context: Context) = OpenIntentGestureHandler(context, uri)
}

/** True when [config] is one of the actions added by upbox. Used only by the settings screen. */
fun isUpboxExtraConfig(config: GestureHandlerConfig): Boolean =
    config is OpenActivity || config is OpenIntent
