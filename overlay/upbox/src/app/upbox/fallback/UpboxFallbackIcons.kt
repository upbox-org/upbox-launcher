package app.upbox.fallback

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageItemInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import app.lawnchair.data.iconoverride.IconOverrideRepository
import app.lawnchair.icons.ExtendedBitmapDrawable
import app.lawnchair.icons.iconpack.IconPackProvider
import app.upbox.fallback.model.FallbackCacheKeys
import app.upbox.fallback.model.FallbackConfig
import app.upbox.fallback.model.FallbackMode
import app.upbox.fallback.model.FallbackPolicy
import app.upbox.fallback.model.PackAnalysis
import app.upbox.fallback.model.PackStyle
import com.android.launcher3.util.ComponentKey
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class UncoveredIcon(
    val key: ComponentKey,
    val label: String,
    val workProfile: Boolean,
    val original: Drawable,
    val generated: Drawable?,
)

/**
 * upbox: generated fallback icons for apps the active icon pack does not cover.
 *
 * Called from LawnchairIconProvider after an upstream icon pack lookup came up
 * empty. With no active pack, Off mode, or a per-app override the caller keeps
 * its stock icon. Results are cached as PNG files keyed by pack version,
 * settings, colour, style and app version, so pack or setting changes
 * automatically generate fresh icons.
 */
object UpboxFallbackIcons {
    private const val CACHE_DIR = "upbox_fallback_icons"
    private const val DEFAULT_COLOR = 0xFF4C6FFF.toInt()
    private val cacheLock = Any()

    @JvmStatic
    fun stateFingerprint(context: Context): String {
        val config = readFallbackConfig(context)
        val pack = activeIconPackPackage(context)
        if (pack.isBlank()) return "none"
        val color = config.tintColor?.let {
            String.format(Locale.ROOT, "%08X", it)
        } ?: "auto"
        val stamp = PackAnalysisCache.packStamp(context, pack)
        return "$pack|$stamp|${config.mode.key}|$color"
    }

    @JvmStatic
    fun getIcon(
        context: Context,
        info: PackageItemInfo,
        appInfo: ApplicationInfo,
        componentName: ComponentName?,
        user: UserHandle,
        iconDpi: Int,
        baseIcon: Drawable,
        uncoveredCandidate: Boolean,
    ): Drawable? {
        if (!uncoveredCandidate) return null
        val appContext = context.applicationContext
        val config = readFallbackConfig(appContext)
        val pack = activeIconPackPackage(appContext)
        if (!FallbackPolicy.shouldApply(config, pack, covered = false)) return null
        return generate(
            context = appContext,
            appInfo = appInfo,
            componentName = componentName,
            user = user,
            baseIcon = baseIcon,
            label = loadLabel(appContext, info, appInfo),
            config = config,
            packPackage = pack,
        )
    }

    /**
     * Lists every app across personal and work profiles that has no override
     * and no entry in the active pack, with original and generated previews.
     */
    @JvmStatic
    fun listUncovered(
        context: Context,
        config: FallbackConfig = readFallbackConfig(context),
    ): List<UncoveredIcon> {
        val appContext = context.applicationContext
        val packPackage = activeIconPackPackage(appContext)
        if (packPackage.isBlank()) return emptyList()
        val pack = try {
            IconPackProvider.INSTANCE.get(appContext).getIconPack(packPackage)
        } catch (_: Throwable) {
            null
        } ?: return emptyList()
        try {
            pack.loadBlocking()
        } catch (_: Throwable) {
        }
        val overrides = try {
            IconOverrideRepository.INSTANCE.get(appContext).overridesMap
        } catch (_: Throwable) {
            emptyMap()
        }
        val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
            ?: return emptyList()
        val userManager = appContext.getSystemService(Context.USER_SERVICE) as? UserManager
        val myUser = Process.myUserHandle()
        val profiles = try {
            userManager?.userProfiles ?: listOf(myUser)
        } catch (_: Throwable) {
            listOf(myUser)
        }
        val density = appContext.resources.configuration.densityDpi
        val result = ArrayList<UncoveredIcon>()
        for (user in profiles) {
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (_: Throwable) {
                continue
            }
            for (activity in activities) {
                val component = activity.componentName
                val key = ComponentKey(component, user)
                if (overrides.containsKey(key)) continue
                val isCovered = try {
                    pack.getCalendar(component) != null || pack.getIcon(component) != null
                } catch (_: Throwable) {
                    false
                }
                if (isCovered) continue
                val appInfo = activity.applicationInfo ?: continue
                val label = activity.label?.toString()
                    ?: component.packageName
                val original = try {
                    activity.getIcon(density)
                } catch (_: Throwable) {
                    null
                } ?: continue
                val generated = if (config.enabled) {
                    generate(
                        context = appContext,
                        appInfo = appInfo,
                        componentName = component,
                        user = user,
                        baseIcon = original,
                        label = label,
                        config = config,
                        packPackage = packPackage,
                    )
                } else {
                    null
                }
                result.add(
                    UncoveredIcon(
                        key = key,
                        label = label,
                        workProfile = user != myUser,
                        original = original,
                        generated = generated,
                    ),
                )
            }
        }
        return result.sortedWith(
            compareBy({ it.label.lowercase(Locale.ROOT) }, { it.key.componentName.flattenToString() }),
        )
    }

    private fun generate(
        context: Context,
        appInfo: ApplicationInfo,
        componentName: ComponentName?,
        user: UserHandle,
        baseIcon: Drawable,
        label: String,
        config: FallbackConfig,
        packPackage: String,
    ): Drawable? {
        val analysis = PackAnalysisCache.get(context, packPackage) ?: return null
        val color = resolveColor(config, analysis)
        val stamp = PackAnalysisCache.packStamp(context, packPackage)
        val component = componentName?.flattenToString()
            ?: appInfo.packageName
        @Suppress("DEPRECATION")
        val versionCode = appInfo.versionCode.toLong()
        val appKey = FallbackCacheKeys.appKey(
            component = component,
            user = user.hashCode().toString(),
            label = label,
            sourceDir = appInfo.sourceDir,
            versionCode = versionCode,
        )
        val settingsKey = FallbackCacheKeys.settingsKey(
            packPackage = packPackage,
            packStamp = stamp,
            config = config,
            resolvedColor = color,
            style = analysis.style,
        )
        val rootDir = File(context.cacheDir, CACHE_DIR)
        val directory = File(rootDir, FallbackCacheKeys.hash(settingsKey).substring(0, 24))
        val file = File(directory, FallbackCacheKeys.hash(appKey).substring(0, 32) + ".png")

        synchronized(cacheLock) {
            if (file.isFile) {
                val cached = try {
                    BitmapFactory.decodeFile(file.absolutePath)
                } catch (_: Throwable) {
                    null
                }
                if (cached != null) return wrap(context, cached, config.mode)
                file.delete()
            }
        }

        val bitmap = FallbackIconRenderer.render(
            context = context,
            mode = config.mode,
            color = color,
            style = analysis.style,
            baseIcon = baseIcon,
            label = label,
        )
        synchronized(cacheLock) {
            try {
                if (!directory.isDirectory) {
                    directory.mkdirs()
                    cleanupOtherDirs(rootDir, directory)
                }
                val temp = File(directory, file.name + ".tmp-" + Thread.currentThread().id)
                FileOutputStream(temp).use { output ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                }
                if (!temp.renameTo(file)) {
                    temp.copyTo(file, overwrite = true)
                    temp.delete()
                }
            } catch (_: Throwable) {
            }
        }
        return wrap(context, bitmap, config.mode)
    }

    private fun resolveColor(config: FallbackConfig, analysis: PackAnalysis?): Int =
        config.tintColor
            ?: analysis?.palette?.firstOrNull()
            ?: DEFAULT_COLOR

    private fun wrap(context: Context, bitmap: Bitmap, mode: FallbackMode): Drawable =
        ExtendedBitmapDrawable(context.resources, bitmap, true).apply {
            isFilterBitmap = !mode.pixelated
        }

    private fun loadLabel(
        context: Context,
        info: PackageItemInfo,
        appInfo: ApplicationInfo,
    ): String = try {
        info.loadLabel(context.packageManager).toString()
    } catch (_: Throwable) {
        try {
            appInfo.loadLabel(context.packageManager).toString()
        } catch (_: Throwable) {
            appInfo.packageName
        }
    }

    private fun cleanupOtherDirs(parent: File, current: File) {
        val children = parent.listFiles() ?: return
        for (child in children) {
            if (child != current && child.isDirectory) {
                try {
                    child.deleteRecursively()
                } catch (_: Throwable) {
                }
            }
        }
    }
}
