package app.upbox.recents.model

/**
 * Pure per-app preview blur rules for Recents cards.
 *
 * The global switch gates every card: when it is off (or a card has no
 * package name, for example while recycled or unbound) [shouldBlur] is
 * always false even if the package remains marked for later.
 */
object RecentsPreviewBlurPolicy {
    /** Opaque frosted cover used while a blurred card shows a live tile or no snapshot. */
    const val FROSTED_OVERLAY_COLOR: Int = 0xFF16181E.toInt()

    @JvmStatic
    fun normalizePackage(packageName: String?): String =
        packageName?.trim().orEmpty()

    @JvmStatic
    fun normalizePackages(blurredPackages: Set<String>): Set<String> {
        if (blurredPackages.isEmpty()) return emptySet()
        val result = LinkedHashSet<String>(blurredPackages.size)
        for (entry in blurredPackages) {
            val pkg = normalizePackage(entry)
            if (pkg.isNotEmpty()) result.add(pkg)
        }
        return result
    }

    @JvmStatic
    fun shouldBlur(
        masterEnabled: Boolean,
        packageName: String?,
        blurredPackages: Set<String>,
    ): Boolean {
        if (!masterEnabled) return false
        val pkg = normalizePackage(packageName)
        if (pkg.isEmpty()) return false
        if (pkg in blurredPackages) return true
        return blurredPackages.any { normalizePackage(it) == pkg }
    }

    /** Marked packages must not keep a clear-punching LiveTile surface exposed. */
    @JvmStatic
    fun shouldSuppressLiveTile(
        masterEnabled: Boolean,
        packageName: String?,
        blurredPackages: Set<String>,
    ): Boolean = shouldBlur(masterEnabled, packageName, blurredPackages)

    /**
     * Blurred cards need the opaque frosted cover whenever a live tile is visible or
     * the snapshot bitmap is not actually drawn; a drawn snapshot uses RenderEffect blur.
     */
    @JvmStatic
    fun needsFrostedOverlay(
        blurred: Boolean,
        liveTileVisible: Boolean,
        snapshotBitmapDrawn: Boolean,
    ): Boolean = blurred && (liveTileVisible || !snapshotBitmapDrawn)

    @JvmStatic
    fun isMarked(packageName: String?, blurredPackages: Set<String>): Boolean {
        val pkg = normalizePackage(packageName)
        if (pkg.isEmpty()) return false
        return normalizePackages(blurredPackages).contains(pkg)
    }

    @JvmStatic
    fun addPackage(
        packageName: String?,
        blurredPackages: Set<String>,
    ): Set<String> {
        val pkg = normalizePackage(packageName)
        val result = LinkedHashSet(normalizePackages(blurredPackages))
        if (pkg.isNotEmpty()) result.add(pkg)
        return result
    }

    @JvmStatic
    fun removePackage(
        packageName: String?,
        blurredPackages: Set<String>,
    ): Set<String> {
        val pkg = normalizePackage(packageName)
        val result = LinkedHashSet(normalizePackages(blurredPackages))
        if (pkg.isNotEmpty()) result.remove(pkg)
        return result
    }

    @JvmStatic
    fun togglePackage(
        packageName: String?,
        blurredPackages: Set<String>,
    ): Set<String> {
        val pkg = normalizePackage(packageName)
        if (pkg.isEmpty()) return normalizePackages(blurredPackages)
        return if (isMarked(pkg, blurredPackages)) {
            removePackage(pkg, blurredPackages)
        } else {
            addPackage(pkg, blurredPackages)
        }
    }

    @JvmStatic
    fun sortedPackages(blurredPackages: Set<String>): List<String> =
        normalizePackages(blurredPackages).sortedWith { left, right ->
            val byName = left.compareTo(right, ignoreCase = true)
            if (byName != 0) byName else left.compareTo(right)
        }

    /** Deterministic display order sorted by resolved label, then package. */
    @JvmStatic
    fun displayOrder(
        blurredPackages: Set<String>,
        labels: Map<String, String> = emptyMap(),
    ): List<String> =
        normalizePackages(blurredPackages).sortedWith { left, right ->
            val leftLabel = labels[left]?.takeIf { it.isNotBlank() } ?: left
            val rightLabel = labels[right]?.takeIf { it.isNotBlank() } ?: right
            val byLabel = leftLabel.compareTo(rightLabel, ignoreCase = true)
            if (byLabel != 0) {
                byLabel
            } else {
                val byPackage = left.compareTo(right, ignoreCase = true)
                if (byPackage != 0) byPackage else left.compareTo(right)
            }
        }
}
