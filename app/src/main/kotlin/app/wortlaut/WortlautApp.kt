package app.wortlaut

import android.app.Application
import androidx.work.Configuration
import app.wortlaut.data.DictInstaller
import app.wortlaut.data.Dictionary
import app.wortlaut.data.UserStore
import app.wortlaut.perf.Perf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manual dependency container. The only startup work is kicking off the dictionary open on its own
 * thread; nothing here touches the main thread beyond object allocation.
 */
open class WortlautApp : Application(), Configuration.Provider {

    /** Single thread that owns both SQLite files; queries are short and strictly ordered. */
    val dictDispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { r -> Thread(r, "dict").apply { priority = Thread.MAX_PRIORITY - 1 } }
            .asCoroutineDispatcher()

    val appScope = CoroutineScope(SupervisorJob())

    lateinit var dictionary: Deferred<Dictionary>
        private set

    val userStore: UserStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { UserStore(this) }

    val model: AppModel by lazy(LazyThreadSafetyMode.NONE) { AppModel(this) }

    override fun onCreate() {
        super.onCreate()
        if (perfLog) Perf.init(this)
        dictionary = openDictionary()
    }

    /** Opened lazily but early: starts before the first frame, never on the main thread. */
    protected open fun openDictionary(): Deferred<Dictionary> = appScope.async(dictDispatcher) {
        val t0 = System.nanoTime()
        val copied = !DictInstaller.isInstalled(this@WortlautApp)
        val file = DictInstaller.ensureInstalled(this@WortlautApp)
        val t1 = System.nanoTime()
        Dictionary(file).also {
            it.warmUp()
            val t2 = System.nanoTime()
            Perf.log("dict_open") { bool("copied", copied); ms("install_ms", t1 - t0); ms("open_ms", t2 - t1) }
            // Same thread as the searches, in slices: a keystroke during loading gets in between two of them.
            appScope.launch(dictDispatcher) {
                val t3 = System.nanoTime()
                while (it.loadShortPrefixes()) yield()
                val t4 = System.nanoTime()
                Perf.log("short_prefixes") { ms("load_ms", t4 - t3) }
            }
        }
    }

    /**
     * Reads the dictionary file once, start to end, so its pages sit in the kernel's file cache. A search
     * touches ~50 scattered pages; from storage that is 5–12 ms per keystroke, from the cache about 1 ms.
     * The cache belongs to the system, which drops it when memory is short, hence the call on every start.
     */
    open fun cachePages() {
        if (!caching.compareAndSet(false, true)) return
        appScope.launch(Dispatchers.IO) {
            try {
                dictionary.await()
                val t0 = System.nanoTime()
                val buffer = ByteBuffer.allocateDirect(1 shl 20)
                FileInputStream(DictInstaller.dbFile(this@WortlautApp)).channel.use { ch ->
                    while (ch.read(buffer) >= 0) buffer.clear()
                }
                val t1 = System.nanoTime()
                Perf.log("page_cache") { ms("read_ms", t1 - t0) }
            } finally {
                caching.set(false)
            }
        }
    }

    private val caching = AtomicBoolean(false)

    /** On-device performance log; off under test. */
    protected open val perfLog: Boolean get() = true

    // WorkManager exists only because Glance depends on it; initialise on demand, never at startup.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
