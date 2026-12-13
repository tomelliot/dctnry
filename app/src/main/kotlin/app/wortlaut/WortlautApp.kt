package app.wortlaut

import android.app.Application
import androidx.work.Configuration
import app.wortlaut.data.DictInstaller
import app.wortlaut.data.Dictionary
import app.wortlaut.data.UserStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import java.util.concurrent.Executors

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
        dictionary = openDictionary()
    }

    /** Opened lazily but early: starts before the first frame, never on the main thread. */
    protected open fun openDictionary(): Deferred<Dictionary> = appScope.async(dictDispatcher) {
        Dictionary(DictInstaller.ensureInstalled(this@WortlautApp)).also { it.warmUp() }
    }

    // WorkManager exists only because Glance depends on it; initialise on demand, never at startup.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()
}
