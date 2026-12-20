package app.lawnchair.ui.preferences.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import app.upbox.badge.WorkBadgePreferences
import app.upbox.data.ui.UpboxDataPreferences
import app.upbox.drawer.ui.UpboxDrawerOrgPreferences
import app.upbox.fallback.ui.FallbackIconsPreferences
import app.upbox.fallback.ui.FallbackIconsPreviewScreen
import app.upbox.gestures.ui.UpboxGestureTestPadScreen
import app.upbox.gestures.ui.UpboxGesturePreferences
import app.upbox.privacy.ui.UpboxPrivacyPreferences
import app.upbox.style.ui.UpboxBadgeStylePreferences
import app.upbox.style.ui.UpboxFolderStylePreferences
import app.upbox.style.ui.UpboxIconSettingsPreferences

@Serializable
data object GeneralWorkBadge : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/general-work-badge"
}

@Serializable
data object UpboxFolderStyle : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-folder-style"
}

@Serializable
data object UpboxBadgeStyle : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-badge-style"
}

@Serializable
data object UpboxIconSettings : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-icon-settings"
}

@Serializable
data object UpboxGesturesTestPad : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/gestures-test-pad"
}

@Serializable
data object GeneralFallbackIcons : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/general-fallback-icons"
}

@Serializable
data object GeneralFallbackIconsPreview : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/general-fallback-icons-preview"
}

@Serializable
data object UpboxDrawerOrg : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-drawer-org"
}

@Serializable
data object UpboxData : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-data"
}

@Serializable
data object UpboxPrivacy : PreferenceRoute, PreferenceDeepLink {
    override val deepLink = "lawnchair://settings/upbox-privacy"
}

fun NavGraphBuilder.upboxWorkBadgeRoutes() {
    composable<GeneralWorkBadge>(deepLinks = getDeepLink(GeneralWorkBadge)) { WorkBadgePreferences() }
}

fun NavGraphBuilder.upboxStyleRoutes() {
    composable<UpboxFolderStyle>(deepLinks = getDeepLink(UpboxFolderStyle)) {
        UpboxFolderStylePreferences()
    }
    composable<UpboxBadgeStyle>(deepLinks = getDeepLink(UpboxBadgeStyle)) {
        UpboxBadgeStylePreferences()
    }
    composable<UpboxIconSettings>(deepLinks = getDeepLink(UpboxIconSettings)) {
        UpboxIconSettingsPreferences()
    }
}

fun NavGraphBuilder.upboxGesturesTestPadRoutes() {
    composable<UpboxGesturesTestPad>(deepLinks = getDeepLink(UpboxGesturesTestPad)) {
        UpboxGestureTestPadScreen()
    }
}

fun NavGraphBuilder.upboxFallbackRoutes() {
    composable<GeneralFallbackIcons>(deepLinks = getDeepLink(GeneralFallbackIcons)) {
        FallbackIconsPreferences()
    }
    composable<GeneralFallbackIconsPreview>(deepLinks = getDeepLink(GeneralFallbackIconsPreview)) {
        FallbackIconsPreviewScreen()
    }
}

fun NavGraphBuilder.upboxDrawerOrgRoutes() {
    composable<UpboxDrawerOrg>(deepLinks = getDeepLink(UpboxDrawerOrg)) {
        UpboxDrawerOrgPreferences()
    }
}

fun NavGraphBuilder.upboxDataPrivacyRoutes() {
    composable<UpboxData>(deepLinks = getDeepLink(UpboxData)) { UpboxDataPreferences() }
    composable<UpboxPrivacy>(deepLinks = getDeepLink(UpboxPrivacy)) { UpboxPrivacyPreferences() }
}

fun NavGraphBuilder.upboxGestureRoutes() {
    composable<Gestures>(deepLinks = getDeepLink(Gestures)) { UpboxGesturePreferences() }
}
