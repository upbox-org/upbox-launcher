package app.upbox.recents

import app.upbox.recents.model.RecentsInfoBarPolicy
import app.upbox.recents.model.RecentsLoadMetrics
import app.upbox.recents.model.RecentsLoadSample
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RecentsLoadMetricsTest {

    @Test
    fun `reader samples a test gpu node without changing the release path`() {
        assertEquals("/sys/class/kgsl/kgsl-3d0/gpubusy", RecentsLoadMetrics.KGSL_GPU_BUSY_PATH)
        assertEquals("/proc/stat", RecentsLoadMetrics.PROC_STAT_PATH)
        assertEquals(1500L, RecentsLoadMetrics.SAMPLE_INTERVAL_MS)
        val dir = Files.createTempDirectory("upbox-load-metrics")
        try {
            val proc = dir.resolve("stat")
            val gpu = dir.resolve("gpubusy")
            Files.writeString(proc, "cpu 10 0 0 10\n")
            Files.writeString(gpu, "0 0\n")
            val first = sample(proc.toString(), gpu.toString())
            assertEquals(RecentsInfoBarPolicy.parseProcStat("cpu 10 0 0 10"), first.cpuSample)
            assertEquals(0, first.gpuPercent)

            Files.writeString(gpu, "busy total\n")
            assertNull(sample(proc.toString(), gpu.toString()).gpuPercent)

            Files.writeString(gpu, "101 100\n")
            assertEquals(100, sample(proc.toString(), gpu.toString()).gpuPercent)

            val missing = dir.resolve("missing-gpubusy").toString()
            assertNull(sample(proc.toString(), missing).gpuPercent)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }

    @Test
    fun `reader without any enabled metric submits nothing`() {
        val latch = CountDownLatch(1)
        val future = RecentsLoadMetrics.sample(
            cpuEnabled = false,
            gpuEnabled = false,
            cpuPath = "/nonexistent",
            gpuPath = "/nonexistent",
        ) { latch.countDown() }
        assertNull(future)
        assertEquals(1L, latch.count)
    }

    private fun sample(cpuPath: String, gpuPath: String): RecentsLoadSample {
        val latch = CountDownLatch(1)
        var result: RecentsLoadSample? = null
        val future = RecentsLoadMetrics.sample(
            cpuEnabled = true,
            gpuEnabled = true,
            cpuPath = cpuPath,
            gpuPath = gpuPath,
        ) {
            result = it
            latch.countDown()
        }
        assertNotNull(future)
        future.get(5, TimeUnit.SECONDS)
        assertEquals(true, latch.await(5, TimeUnit.SECONDS))
        return result ?: error("no sample")
    }
}
