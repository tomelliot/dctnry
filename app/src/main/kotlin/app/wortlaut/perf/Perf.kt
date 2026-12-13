package app.wortlaut.perf

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * On-device performance log. Nothing leaves the device: events are appended as JSON Lines to
 * `Android/data/app.wortlaut/files/perf/perf-<date>.jsonl` (readable over adb, no root) and mirrored to
 * logcat under [TAG]. All formatting and I/O happens on one low-priority thread; a call site costs a
 * `nanoTime()` and a posted lambda. Disabled (every call a no-op) until [init] has run.
 */
object Perf {
    const val TAG = "WortlautPerf"
    private const val KEEP_DAYS = 30
    private const val FLUSH_MS = 2_000L

    @Volatile private var handler: Handler? = null
    private var dir: File? = null
    private var writer: BufferedWriter? = null
    private var writerDay = ""
    private var dirty = false
    private val session = java.lang.Long.toHexString(System.currentTimeMillis())
    private val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** Current screen, or `from>to` while a transition runs. Frames are attributed to it. */
    @Volatile var screen: String = "search"
        private set
    @Volatile private var settled = "search"
    @Volatile private var transitionEndsNanos = 0L

    val enabled: Boolean get() = handler != null

    fun init(context: Context) {
        if (handler != null) return
        val thread = HandlerThread("perf", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        val h = Handler(thread.looper)
        val app = context.applicationContext
        h.post {
            dir = (app.getExternalFilesDir("perf") ?: File(app.filesDir, "perf")).apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - KEEP_DAYS * 86_400_000L
            dir?.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
        handler = h
        val startedMs = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        log("session") {
            str("version", runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: "?")
            str("device", Build.MODEL); num("sdk", Build.VERSION.SDK_INT.toLong())
            num("since_process_start_ms", startedMs)
        }
    }

    /** Appends one event. [fill] runs on the perf thread; capture only values, not mutable state. */
    fun log(event: String, fill: Line.() -> Unit) {
        val h = handler ?: return
        val wall = System.currentTimeMillis()
        val up = SystemClock.elapsedRealtime()
        h.post {
            val sb = StringBuilder(160)
            sb.append("{\"t\":\"").append(stamp.format(Date(wall))).append("\",\"up\":").append(up)
                .append(",\"s\":\"").append(session).append("\",\"ev\":\"").append(event).append('"')
            Line(sb).fill()
            sb.append('}')
            val line = sb.toString()
            Log.i(TAG, line)
            write(wall, line)
        }
    }

    private fun write(wall: Long, line: String) {
        try {
            val day = stamp.format(Date(wall)).substring(0, 10)
            if (day != writerDay || writer == null) {
                writer?.close()
                writer = BufferedWriter(FileWriter(File(dir, "perf-$day.jsonl"), true), 16 * 1024)
                writerDay = day
            }
            writer!!.append(line).append('\n')
            if (!dirty) {
                dirty = true
                handler?.postDelayed({ dirty = false; runCatching { writer?.flush() } }, FLUSH_MS)
            }
        } catch (e: Exception) {
            Log.w(TAG, "perf log write failed", e)
        }
    }

    /** Tests only: stop logging and wait for the writer to drain. */
    internal fun shutdownForTest() {
        val h = handler ?: return
        handler = null
        val latch = java.util.concurrent.CountDownLatch(1)
        h.post { runCatching { writer?.close() }; writer = null; latch.countDown() }
        latch.await()
        h.looper.quitSafely()
    }

    /** Push everything to disk now (activity going to the background). */
    fun flush() {
        Frames.cut()
        handler?.post { runCatching { writer?.flush() } }
    }

    // ── interactions ──────────────────────────────────────────────────────────────────────────

    /**
     * Calls [block] with `nanoTime()` once the UI thread has finished the next frame (measure, layout,
     * draw recorded). Rasterisation on the render thread comes after; the frame log covers that part.
     */
    fun afterNextFrame(block: (Long) -> Unit) {
        if (handler == null) return
        Choreographer.getInstance().postFrameCallback { main.postAtFrontOfQueue { block(System.nanoTime()) } }
    }

    /**
     * As [afterNextFrame], but also passes when that frame started. Time before it is spent waiting for
     * the display's next refresh (0–16.7 ms at 60 Hz), which no amount of app work can shorten.
     */
    fun measureNextFrame(block: (frameStart: Long, done: Long) -> Unit) {
        if (handler == null) return
        Choreographer.getInstance().postFrameCallback { vsync ->
            main.postAtFrontOfQueue { block(vsync, System.nanoTime()) }
        }
    }

    /** A user action (button, row tap, back). Logs how long until the frame that answers it is done. */
    fun action(name: String, from: String? = null, to: String? = null) {
        if (handler == null) return
        val t0 = System.nanoTime()
        if (to != null && from != null && to != from) {
            settled = to
            screen = "$from>$to"
            transitionEndsNanos = t0 + TRANSITION_NANOS
        }
        afterNextFrame { t1 ->
            log("action") {
                str("name", name)
                if (from != null) str("from", from)
                if (to != null) str("to", to)
                ms("frame_ms", t1 - t0)
            }
        }
    }

    /** Screen a frame that started at [frameStartNanos] belongs to. */
    internal fun screenAt(frameStartNanos: Long): String {
        if (screen !== settled && frameStartNanos > transitionEndsNanos) screen = settled
        return screen
    }

    /** Longest transition in the motion tokens is 220 ms; one extra frame of slack. */
    private const val TRANSITION_NANOS = 240_000_000L

    class Line(private val sb: StringBuilder) {
        fun str(key: String, value: String) {
            sb.append(",\"").append(key).append("\":\"")
            for (c in value) when {
                c == '"' || c == '\\' -> sb.append('\\').append(c)
                c < ' ' -> sb.append(' ')
                else -> sb.append(c)
            }
            sb.append('"')
        }
        fun num(key: String, value: Long) { sb.append(",\"").append(key).append("\":").append(value) }
        fun bool(key: String, value: Boolean) { sb.append(",\"").append(key).append("\":").append(value) }
        /** Nanoseconds written as milliseconds with microsecond precision. */
        fun ms(key: String, nanos: Long) {
            val micros = nanos / 1000
            sb.append(",\"").append(key).append("\":").append(micros / 1000).append('.')
            val frac = (micros % 1000).toInt().let { if (it < 0) -it else it }
            if (frac < 100) sb.append('0')
            if (frac < 10) sb.append('0')
            sb.append(frac)
        }
    }
}
