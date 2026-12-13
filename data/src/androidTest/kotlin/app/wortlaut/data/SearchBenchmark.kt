package app.wortlaut.data

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Query budget (§3): 1–3 character prefixes must come back in < 16 ms p95 on the device.
 * Run: ./gradlew :data:connectedReleaseAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class SearchBenchmark {
    @get:Rule val rule = BenchmarkRule()

    @Test fun prefix1() = bench(ONE)
    @Test fun prefix2() = bench(TWO)
    @Test fun prefix3() = bench(THREE)
    @Test fun exactWord() = bench(listOf("haus", "gehen", "ging", "house", "aufstehen", "strasse"))
    @Test fun longPrefix() = bench(listOf("versch", "untern", "interna", "gesch", "aufge"))

    private fun bench(queries: List<String>) {
        var i = 0
        rule.measureRepeated { dict.search(queries[i++ % queries.size]) }
    }

    /** The budget itself, as a pass/fail: p95 over every short prefix, measured cold-ish (one pass each). */
    @Test
    fun p95UnderBudget() {
        val all = ONE + TWO + THREE
        for (q in all) dict.search(q)
        val t = LongArray(all.size) { val s = System.nanoTime(); dict.search(all[it]); System.nanoTime() - s }
        t.sort()
        val p95 = t[t.size * 95 / 100] / 1e6
        InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
            putString("android.studio.display.benchmark", "search p50=%.2f ms p95=%.2f ms max=%.2f ms".format(t[t.size / 2] / 1e6, p95, t.last() / 1e6))
        })
        assertTrue("p95 = $p95 ms, budget 16 ms", p95 < 16.0)
    }

    companion object {
        private lateinit var dict: Dictionary
        private val ONE = ('a'..'z').map { it.toString() }
        private val TWO = ONE.flatMap { a -> "aeiounrst".map { "$a$it" } }
        private val THREE = TWO.flatMap { ab -> "aeinrst".map { "$ab$it" } }

        @JvmStatic @BeforeClass
        fun open() {
            val ctx = InstrumentationRegistry.getInstrumentation().context
            dict = Dictionary(DictInstaller.ensureInstalled(ctx))
        }
    }
}
