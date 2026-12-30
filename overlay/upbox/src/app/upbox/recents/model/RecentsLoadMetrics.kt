package app.upbox.recents.model

import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** One background load probe result; null fields mean unavailable or disabled. */
data class RecentsLoadSample(
    val cpuSample: CpuStatSample? = null,
    val gpuPercent: Int? = null,
)

/**
 * Lightweight background reader for optional CPU and GPU load metrics.
 *
 * Reads only the read-only `/proc/stat` aggregate line and the standard
 * Qualcomm kgsl `gpubusy` sysfs node. SELinux denials, missing files and
 * malformed values resolve to null without crashing or spawning a shell.
 */
object RecentsLoadMetrics {
    const val SAMPLE_INTERVAL_MS = 1500L
    const val PROC_STAT_PATH = "/proc/stat"
    const val KGSL_GPU_BUSY_PATH = "/sys/class/kgsl/kgsl-3d0/gpubusy"

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "upbox-recents-load").apply { isDaemon = true }
    }

    /**
     * Submits one non-blocking sample to the shared background executor. The
     * callback runs on that executor thread; callers marshal back to main.
     */
    fun sample(
        cpuEnabled: Boolean,
        gpuEnabled: Boolean,
        onResult: (RecentsLoadSample) -> Unit,
    ): Future<*>? = sample(cpuEnabled, gpuEnabled, PROC_STAT_PATH, KGSL_GPU_BUSY_PATH, onResult)

    /**
     * Same as [sample] with explicit paths. Tests feed temporary files through
     * this overload; the release path above always uses the fixed system nodes.
     */
    fun sample(
        cpuEnabled: Boolean,
        gpuEnabled: Boolean,
        cpuPath: String,
        gpuPath: String,
        onResult: (RecentsLoadSample) -> Unit,
    ): Future<*>? {
        if (!cpuEnabled && !gpuEnabled) return null
        return runCatching {
            executor.submit {
                if (Thread.currentThread().isInterrupted) return@submit
                val cpu = if (cpuEnabled) {
                    RecentsInfoBarPolicy.parseProcStat(readFirstLine(cpuPath))
                } else {
                    null
                }
                if (Thread.currentThread().isInterrupted) return@submit
                val gpu = if (gpuEnabled) {
                    RecentsInfoBarPolicy.parseKgslGpuBusy(readFirstLine(gpuPath))
                } else {
                    null
                }
                if (!Thread.currentThread().isInterrupted) {
                    onResult(RecentsLoadSample(cpuSample = cpu, gpuPercent = gpu))
                }
            }
        }.getOrNull()
    }

    private fun readFirstLine(path: String): String? = try {
        File(path).bufferedReader().use { it.readLine() }
    } catch (_: Exception) {
        null
    }
}
