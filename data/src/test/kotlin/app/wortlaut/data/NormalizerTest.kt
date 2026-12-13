package app.wortlaut.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The Kotlin normaliser against the same vectors the Python pipeline is tested with. */
@RunWith(RobolectricTestRunner::class)
class NormalizerTest {
    private val vectors = JSONObject(File(System.getProperty("wortlaut.shared"), "normalize_vectors.json").readText())

    @Test fun normalize() = check("normalize", Normalizer::normalize)
    @Test fun umlautVariant() = check("umlaut_variant", Normalizer::umlautVariant)

    private fun check(name: String, f: (String) -> String) {
        val cases = vectors.getJSONArray(name)
        assertTrue("expected a real vector set", cases.length() >= 10)
        val failures = ArrayList<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val got = f(c.getString("in"))
            if (got != c.getString("out")) failures.add("${c.getString("in")!!.toList().map { it.code.toString(16) }} → '$got', expected '${c.getString("out")}'")
        }
        assertEquals("$name mismatches:\n" + failures.joinToString("\n"), 0, failures.size)
    }
}
