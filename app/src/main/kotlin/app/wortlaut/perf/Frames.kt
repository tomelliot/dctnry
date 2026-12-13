package app.wortlaut.perf

import android.view.Window
import androidx.metrics.performance.FrameData
import androidx.metrics.performance.FrameDataApi24
import androidx.metrics.performance.FrameDataApi31
import androidx.metrics.performance.JankStats

/**
 * Frame timing from JankStats (the platform's FrameMetrics underneath). Every frame goes into a
 * per-screen segment that is written as one `frames` event (count, jank count, percentiles) when the
 * screen changes or the app is backgrounded; each janky frame is also written on its own.
 */
object Frames : JankStats.OnFrameListener {
    private const val MAX_JANK_LINES_PER_SECOND = 30

    private val lock = Any()
    private var key = ""
    private var durations = LongArray(1024)
    private var count = 0
    private var janky = 0
    private var firstNanos = 0L
    private var lastNanos = 0L
    private var jankWindow = 0L
    private var jankInWindow = 0

    fun track(window: Window): JankStats? =
        if (Perf.enabled) JankStats.createAndTrack(window, this) else null

    override fun onFrame(volatileFrameData: FrameData) {
        val start = volatileFrameData.frameStartNanos
        val ui = volatileFrameData.frameDurationUiNanos
        val cpu = (volatileFrameData as? FrameDataApi24)?.frameDurationCpuNanos ?: ui
        val api31 = volatileFrameData as? FrameDataApi31
        val total = api31?.frameDurationTotalNanos ?: cpu
        val overrun = api31?.frameOverrunNanos ?: 0L
        val jank = volatileFrameData.isJank
        val screen = Perf.screenAt(start)

        synchronized(lock) {
            if (screen != key) { emit(); key = screen }
            if (count == 0) firstNanos = start
            if (count == durations.size) {
                if (count >= 16_384) { emit(); firstNanos = start } else durations = durations.copyOf(count * 2)
            }
            durations[count++] = total
            lastNanos = start + total
            if (jank) janky++
        }

        if (jank) {
            val second = start / 1_000_000_000L
            if (second != jankWindow) { jankWindow = second; jankInWindow = 0 }
            if (jankInWindow++ < MAX_JANK_LINES_PER_SECOND) {
                Perf.log("jank") {
                    str("screen", screen); ms("ui_ms", ui); ms("cpu_ms", cpu); ms("total_ms", total); ms("overrun_ms", overrun)
                }
            }
        }
    }

    /** Close the current segment now. */
    fun cut() = synchronized(lock) { emit() }

    private fun emit() {
        val n = count
        if (n == 0) return
        val sorted = durations.copyOf(n).also { it.sort() }
        val screen = key
        val jank = janky
        val span = lastNanos - firstNanos
        count = 0
        janky = 0
        Perf.log("frames") {
            str("screen", screen); num("n", n.toLong()); num("jank", jank.toLong())
            ms("p50_ms", sorted[n / 2]); ms("p95_ms", sorted[(n * 95 / 100).coerceAtMost(n - 1)])
            ms("p99_ms", sorted[(n * 99 / 100).coerceAtMost(n - 1)]); ms("max_ms", sorted[n - 1]); ms("span_ms", span)
        }
    }
}
