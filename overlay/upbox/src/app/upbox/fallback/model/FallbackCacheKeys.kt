package app.upbox.fallback.model

import java.security.MessageDigest

/** upbox: stable cache keys for generated fallback icons. */
object FallbackCacheKeys {
    fun settingsKey(
        packPackage: String,
        packStamp: String,
        config: FallbackConfig,
        resolvedColor: Int,
        style: PackStyle,
    ): String = buildString {
        append(packPackage).append('|')
        append(packStamp).append('|')
        append(config.mode.key).append('|')
        append(String.format(java.util.Locale.ROOT, "%08X", resolvedColor)).append('|')
        append(style.shape.name).append('|')
        append(String.format(java.util.Locale.ROOT, "%08X", style.backgroundColor))
    }

    fun appKey(
        component: String,
        user: String,
        label: String,
        sourceDir: String?,
        versionCode: Long,
    ): String = buildString {
        append(component).append('|')
        append(user).append('|')
        append(label).append('|')
        append(sourceDir.orEmpty()).append('|')
        append(versionCode)
    }

    fun hash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
