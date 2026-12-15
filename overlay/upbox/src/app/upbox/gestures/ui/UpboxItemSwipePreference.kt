package app.upbox.gestures.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.type.GestureType
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import app.upbox.actions.UpboxItemSwipe
import com.android.launcher3.R
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken

/**
 * Row in the app long-press customize sheet. Writes the per-item swipe-up action into the main
 * backed-up preferences (`upbox_item_swipe_up_*`) and reuses the gesture action picker.
 */
@Composable
fun UpboxItemSwipePreference(componentKey: ComponentKey) {
    val context = LocalContext.current
    val prefs2 = preferenceManager2()
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(context)
    var current by remember(componentKey) {
        mutableStateOf(
            UpboxItemSwipe.read(context, componentKey)
                ?: prefs2.getGestureForAppCached(componentKey, GestureType.SWIPE_UP),
        )
    }
    var showActionList by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<UpboxPickerRequest?>(null) }

    PreferenceTemplate(
        title = { Text(stringResource(R.string.upbox_item_swipe_up)) },
        description = { Text(current.getLabel(context)) },
        onClick = {
            mMSDLPlayerWrapper.playToken(MSDLToken.TAP_MEDIUM_EMPHASIS)
            showActionList = true
        },
    )

    if (showActionList) {
        UpboxActionChoiceDialog(
            title = stringResource(R.string.upbox_item_swipe_up),
            currentConfig = current,
            onDismiss = { showActionList = false },
            onSelect = { option ->
                showActionList = false
                mMSDLPlayerWrapper.playToken(MSDLToken.TAP_LOW_EMPHASIS)
                val kind = option.picker
                if (kind != null) {
                    picker = UpboxPickerRequest(kind)
                } else {
                    option.config?.let { config ->
                        UpboxItemSwipe.write(context, componentKey, config)
                        current = config
                    }
                }
            },
        )
    }

    picker?.let { request ->
        UpboxPickerDialogs(
            request = request,
            onDismiss = { picker = null },
            onPick = { config ->
                UpboxItemSwipe.write(context, componentKey, config)
                current = config
                picker = null
            },
        )
    }
}
