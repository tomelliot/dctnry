package app.wortlaut.data

import org.json.JSONArray
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File

/**
 * Ranking against the real dictionary: shared/golden_queries.json holds what a good dictionary
 * should return; the Python pipeline checks the same file with its mirror of the ranking.
 */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(manifest = Config.NONE)
class GoldenQueryTest {

    @Test
    fun goldenQueries() {
        val dict = dict()
        val golden = JSONArray(File(System.getProperty("wortlaut.shared"), "golden_queries.json").readText())
        assertTrue("need at least 60 golden queries, have ${golden.length()}", golden.length() >= 60)
        val failures = ArrayList<String>()
        for (i in 0 until golden.length()) {
            val g = golden.getJSONObject(i)
            val q = g.getString("q")
            val got = dict.search(q).map { "${it.lang.code}:${it.lemma}:${it.pos}" }
            g.optJSONArray("top")?.let { top ->
                for (j in 0 until top.length()) {
                    if (got.getOrNull(j) != top.getString(j)) failures.add("'$q': result $j is ${got.getOrNull(j)}, expected ${top.getString(j)}")
                }
            }
            g.optJSONArray("contains")?.let { c ->
                for (j in 0 until c.length()) {
                    if (c.getString(j) !in got.take(10)) failures.add("'$q': ${c.getString(j)} not in first 10: ${got.take(10)}")
                }
            }
        }
        assertEquals(failures.joinToString("\n"), 0, failures.size)
    }

    @Test
    fun rankingInvariants() {
        val dict = dict()
        for (q in listOf("haus", "ging", "Häuser", "a", "sch", "ver", "house", "went", "der Hund", "aufst")) {
            val hits = dict.search(q)
            assertTrue("'$q' returned nothing", hits.isNotEmpty())
            assertTrue("'$q' over the cap", hits.size <= Dictionary.LIMIT)
            assertEquals("'$q' has duplicate entries", hits.size, hits.map { it.entryId }.toSet().size)
            val key = Normalizer.normalize(q)
            // exact lemma matches come first
            val exact = hits.takeWhile { Normalizer.normalize(it.lemma) == key && it.form == null }
            assertTrue("'$q': exact lemma after a non-exact row",
                hits.drop(exact.size).none { Normalizer.normalize(it.lemma) == key && it.form == null && Normalizer.umlautVariant(it.lemma) == key })
        }
        assertTrue(dict.search("").isEmpty())
        assertTrue(dict.search("  - ").isEmpty())
        assertTrue(dict.search("qqqqzzzzxxxx").isEmpty())
    }

    @Test
    fun entryRoundTrip() {
        val dict = dict()
        val hit = dict.search("gehen").first()
        val e = dict.entry(hit.entryId)!!
        assertEquals("gehen", e.lemma)
        assertTrue(e.senses.isNotEmpty() && e.senses[0].translations.isNotEmpty())
        assertEquals(hit.entryId, dict.resolve(e.lang, e.lemma, e.pos, e.gender))
        // translation links land on real entries in the other language
        val linked = e.senses.flatMap { it.translations }.firstOrNull { it.targetId != 0L }
        if (linked != null) assertEquals(Lang.EN, dict.entry(linked.targetId)!!.lang)
    }

    /** Host-side sanity number only; the real budget is measured on device by SearchBenchmark. */
    @Test
    fun shortPrefixTimingOnHost() {
        val dict = dict()
        val queries = ArrayList<String>()
        for (a in 'a'..'z') { queries.add("$a"); for (b in "aeiounrst") { queries.add("$a$b"); for (c in "aeinrst") queries.add("$a$b$c") } }
        repeat(2) { for (q in queries) dict.search(q) }
        val times = LongArray(queries.size) { val t = System.nanoTime(); dict.search(queries[it]); System.nanoTime() - t }
        times.sort()
        val p95 = times[(times.size * 95) / 100] / 1e6
        println("host search timing over ${queries.size} 1–3 char prefixes: p50=%.3f ms p95=%.3f ms max=%.3f ms".format(times[times.size / 2] / 1e6, p95, times.last() / 1e6))
        assertTrue("p95 $p95 ms on host", p95 < 16.0)
    }

    companion object {
        private var shared: Dictionary? = null
        private fun dict(): Dictionary = shared ?: run {
            val f = File(System.getProperty("wortlaut.dict"))
            check(f.exists()) { "dict.db missing: build it with tools/build-dict (see README)" }
            Dictionary(f).also { shared = it }
        }

        @JvmStatic @AfterClass fun close() { shared?.close(); shared = null }
    }
}
