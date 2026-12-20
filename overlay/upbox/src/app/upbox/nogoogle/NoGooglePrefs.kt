// upbox: no-Google default helpers for preference and search provider screens.
package app.upbox.nogoogle

import android.content.Context
import app.lawnchair.qsb.providers.QsbSearchProviderType
import app.upbox.nogoogle.model.NoGoogleDefaults
import app.upbox.nogoogle.model.NoGoogleStore
import com.android.launcher3.R

object NoGooglePrefs {
    @JvmStatic
    fun resolveQsb(context: Context, remote: String?): String =
        NoGoogleDefaults.resolveDefault(
            remote,
            context.getString(R.string.config_default_qsb_search_provider_id),
        )

    @JvmStatic
    fun resolveWebSuggestion(context: Context, remote: String?): String =
        NoGoogleDefaults.resolveDefault(
            remote,
            context.resources.getString(R.string.config_default_web_suggestion_provider),
        )

    @JvmStatic
    fun showProvider(
        type: QsbSearchProviderType?,
        appInstalled: Boolean,
        marketAvailable: Boolean,
    ): Boolean = NoGoogleStore.showProvider(
        type == QsbSearchProviderType.APP,
        appInstalled,
        marketAvailable,
    )

    @JvmStatic
    fun showDownload(
        type: QsbSearchProviderType?,
        appInstalled: Boolean,
        marketAvailable: Boolean,
    ): Boolean = NoGoogleStore.showDownloadAction(
        type == QsbSearchProviderType.APP,
        appInstalled,
        marketAvailable,
    )
}
