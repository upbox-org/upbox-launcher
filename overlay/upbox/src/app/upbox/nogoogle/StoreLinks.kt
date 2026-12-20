// upbox: store links resolve market:// through any installed store and hide without a handler.
package app.upbox.nogoogle

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.lawnchair.qsb.LawnQsbLayout
import app.lawnchair.qsb.providers.QsbSearchProvider
import app.lawnchair.qsb.providers.QsbSearchProviderType
import app.upbox.nogoogle.model.NoGoogleStore

object StoreLinks {
    fun canOpenUri(context: Context, uri: String): Boolean =
        context.packageManager.resolveActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(uri)),
            0,
        ) != null

    fun openUri(context: Context, uri: String): Boolean {
        if (!canOpenUri(context, uri)) return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun marketHandler(context: Context, packageName: String): String? =
        NoGoogleStore.resolveMarketHandler(packageName) { uri ->
            context.packageManager.resolveActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(uri)),
                0,
            )?.activityInfo?.packageName
        }

    /** Always lets the overlay own app-market launches. */
    fun takeOverAppMarket(): Boolean = true

    /** Maps Google Play store links to the equivalent market:// link without a Play fallback. */
    fun websiteUri(website: String): String {
        val prefix = "https://play.google.com/store/apps/details?"
        return if (website.startsWith(prefix)) "market://details?" + website.removePrefix(prefix) else website
    }

    fun canOpenMarket(context: Context, packageName: String = context.packageName): Boolean =
        NoGoogleStore.canOpenMarket(marketHandler(context, packageName))

    fun openMarket(context: Context, packageName: String): Boolean =
        openUri(context, NoGoogleStore.marketDetailsUri(packageName))

    fun launchOnAppMarket(context: Context, packageName: String): Boolean {
        if (!takeOverAppMarket()) return false
        openMarket(context, packageName)
        return true
    }

    fun isUsableDefaultProvider(
        context: Context,
        provider: QsbSearchProvider,
        resolved: Boolean,
    ): Boolean = resolved || provider.type == QsbSearchProviderType.WEBSITE ||
        LawnQsbLayout.resolveIntent(context, provider.createWebsiteIntent())
}
