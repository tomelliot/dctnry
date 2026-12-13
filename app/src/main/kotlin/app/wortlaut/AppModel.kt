package app.wortlaut

import android.os.Trace
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.glance.appwidget.updateAll
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Hit
import app.wortlaut.data.Lang
import app.wortlaut.data.Saved
import app.wortlaut.data.Translation
import app.wortlaut.perf.Perf
import app.wortlaut.widget.SearchWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Search : Screen

    /** [seed] lets the header render (and the shared element land) before the entry row is read. */
    data class Entry(val id: Long, val seed: Seed, val sharedKey: String) : Screen
    data class Reference(val id: Long, val seed: Seed) : Screen
    data object Grammar : Screen
    data class Topic(val id: String) : Screen
    data object About : Screen
}

/** Screen name used in the performance log. */
val Screen.perfName: String
    get() = when (this) {
        Screen.Search -> "search"
        is Screen.Entry -> "entry"
        is Screen.Reference -> "reference"
        Screen.Grammar -> "grammar"
        is Screen.Topic -> "topic"
        Screen.About -> "about"
    }

/** What a row knows about a word before its entry is loaded. */
@Immutable
data class Seed(val lang: Lang, val lemma: String, val pos: String, val gender: Gender?, val summary: String)

fun Hit.seed() = Seed(lang, lemma, pos, gender, summary)
fun Saved.seed() = Seed(lang, lemma, pos, gender, summary)
fun Seed.saved() = Saved(lang, lemma, pos, gender, summary)

@Immutable
class Results(val query: String, val hits: List<Hit>, /** Entry of the top hit when it is an exact match. */ val best: Entry?)

fun Entry.saved() = Saved(lang, lemma, pos, gender, summary)
fun Entry.seed() = Seed(lang, lemma, pos, gender, summary)

@Immutable
class AboutInfo(val buildDate: String, val buildId: String, val sources: List<Source>, val gpl: String, val ccBySa: String) {
    @Immutable
    class Source(val name: String, val url: String, val version: String, val license: String)
}

fun sharedKey(hit: Hit) = "h${hit.entryId}"

/** All UI state. One instance per process; the activity never recreates (it handles config changes). */
@Stable
class AppModel(private val app: WortlautApp, autoLoad: Boolean = true) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io get() = app.dictDispatcher

    val query = TextFieldState()
    var results by mutableStateOf<Results?>(null)
        internal set
    var recents by mutableStateOf<List<Saved>>(emptyList())
        internal set
    var favourites by mutableStateOf<List<Saved>>(emptyList())
        private set
    var favouriteKeys by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Bumped whenever Search should (re)take focus and raise the keyboard. */
    var focusRequests by mutableIntStateOf(0)
        private set

    val stack = mutableStateListOf<Screen>(Screen.Search)
    val current: Screen get() = stack.last()

    init {
        if (autoLoad) start()
    }

    private fun start() {
        scope.launch {
            // Every keystroke starts a query at once; a newer keystroke cancels the one in flight.
            snapshotFlow { query.text.toString() }.collectLatest { text ->
                if (text.isBlank()) {
                    results = null
                } else {
                    val typed = System.nanoTime()
                    var started = 0L
                    var done = 0L
                    val r = withContext(io) {
                        Trace.beginSection("wortlaut.search")
                        try {
                            val d = app.dictionary.await()
                            started = System.nanoTime()
                            val hits = d.search(text)
                            Results(text, hits, hits.firstOrNull()?.takeIf { it.exact }?.let { d.entry(it.entryId) })
                                .also { done = System.nanoTime() }
                        } finally {
                            Trace.endSection()
                        }
                    }
                    results = r
                    val ready = System.nanoTime()
                    // Keystroke → queued → query → wait for the display → UI thread finished the frame with the rows.
                    Perf.measureNextFrame { vsync, drawn ->
                        val n = r.hits.size
                        Perf.log("search") {
                            str("q", text); num("len", text.length.toLong()); num("hits", n.toLong())
                            ms("wait_ms", started - typed); ms("db_ms", done - started)
                            ms("vsync_ms", (vsync - ready).coerceAtLeast(0)); ms("frame_ms", drawn - maxOf(vsync, ready)); ms("total_ms", drawn - typed)
                        }
                    }
                }
            }
        }
        scope.launch {
            val (r, f) = withContext(io) { app.userStore.recents() to app.userStore.favourites() }
            recents = r
            applyFavourites(f)
        }
    }

    internal fun applyFavourites(f: List<Saved>) {
        favourites = f
        favouriteKeys = f.mapTo(HashSet(f.size * 2)) { it.key }
    }

    // ── navigation ────────────────────────────────────────────────────────────────────────────

    fun back(): Boolean {
        if (stack.size <= 1) return false
        val from = current.perfName
        stack.removeAt(stack.lastIndex)
        Perf.action("back", from, current.perfName)
        if (stack.size == 1) focusRequests++
        return true
    }

    /** The dock's search pill: from any depth, straight to an empty focused field. */
    fun newSearch(text: String = "") {
        if (text.isEmpty()) query.clearText() else query.setTextAndPlaceCursorAtEnd(text)
        val from = current.perfName
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        Perf.action("new_search", from, current.perfName)
        focusRequests++
    }

    fun push(screen: Screen) {
        if (stack.last() != screen) {
            val from = current.perfName
            stack.add(screen)
            Perf.action("open_" + screen.perfName, from, screen.perfName)
        }
    }

    fun open(hit: Hit) = openEntry(hit.entryId, hit.seed(), sharedKey(hit))

    fun open(saved: Saved, sharedKey: String) {
        scope.launch {
            val id = withContext(io) { app.dictionary.await().resolve(saved.lang, saved.lemma, saved.pos, saved.gender) }
            if (id != 0L) openEntry(id, saved.seed(), sharedKey) else newSearch(saved.lemma)
        }
    }

    fun open(t: Translation, from: Lang) {
        val lang = if (from == Lang.DE) Lang.EN else Lang.DE
        if (t.targetId != 0L) openEntry(t.targetId, Seed(lang, t.text, "", t.gender, ""), "t${t.targetId}")
        else newSearch(t.text)
    }

    private fun openEntry(id: Long, seed: Seed, sharedKey: String) {
        push(Screen.Entry(id, seed, sharedKey))
        scope.launch {
            val t0 = System.nanoTime()
            val cached = entries[id]
            val e = cached ?: withContext(io) { app.dictionary.await().entry(id) }?.also {
                if (entries.size > 64) entries.clear()
                entries[id] = it
            }
            // Tap → entry body on screen (the header shows earlier, from the row's own data).
            if (e != null) Perf.afterNextFrame { t1 ->
                Perf.log("entry_load") { str("lemma", e.lemma); bool("cached", cached != null); ms("total_ms", t1 - t0) }
            }
            if (e != null) recordRecent(e)   // on screen = looked up
        }
    }

    /** Entries that have been opened; the entry screen and the dock read from here. */
    val entries = mutableStateMapOf<Long, Entry>()

    // ── data ──────────────────────────────────────────────────────────────────────────────────

    private fun recordRecent(e: Entry) {
        val s = e.saved()
        scope.launch {
            recents = withContext(io) {
                app.userStore.addRecent(s)
                app.userStore.recents()
            }
            refreshWidget()
        }
    }

    fun removeRecent(s: Saved) {
        Perf.action("remove_recent")
        recents = recents.filter { it.key != s.key }
        scope.launch {
            withContext(io) { app.userStore.removeRecent(s) }
            refreshWidget()
        }
    }

    fun toggleFavourite(s: Saved) {
        val on = s.key !in favouriteKeys
        Perf.action(if (on) "favourite_on" else "favourite_off")
        applyFavourites(if (on) listOf(s) + favourites else favourites.filter { it.key != s.key })
        scope.launch { withContext(io) { app.userStore.setFavourite(s, on) } }
    }

    private fun refreshWidget() {
        app.appScope.launch(Dispatchers.Default) { runCatching { SearchWidget().updateAll(app) }.isSuccess }
    }

    suspend fun grammar(): Grammar = withContext(Dispatchers.Default) { Grammar.load(app) }

    internal var aboutForTest: AboutInfo? = null

    suspend fun about(): AboutInfo = aboutForTest ?: withContext(io) {
        val d = app.dictionary.await()
        val arr = org.json.JSONArray(d.meta("sources") ?: "[]")
        val sources = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AboutInfo.Source(o.optString("name"), o.optString("url"), o.optString("version"), o.optString("license"))
        }
        AboutInfo(d.meta("build_date").orEmpty(), d.meta("build_id").orEmpty(), sources, d.meta("license_gpl").orEmpty(), d.meta("license_cc_by_sa").orEmpty())
    }

    /** True once the dictionary is open; used for reportFullyDrawn. */
    suspend fun awaitReady() { app.dictionary.await() }
}
