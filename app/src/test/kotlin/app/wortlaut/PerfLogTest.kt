package app.wortlaut

import androidx.test.core.app.ApplicationProvider
import app.wortlaut.perf.Perf
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The performance log writes one parseable JSON object per line to the app's external files. */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestApp::class)
class PerfLogTest {
    @Test
    fun writesJsonLines() {
        val app = ApplicationProvider.getApplicationContext<TestApp>()
        Perf.init(app)
        Perf.log("search") { str("q", "a\"b\\c"); num("hits", 7); ms("db_ms", 1_234_567); ms("tiny_ms", 5_000); bool("ok", true) }
        Perf.shutdownForTest()

        val files = File(app.getExternalFilesDir("perf")!!.path).listFiles()!!.filter { it.name.endsWith(".jsonl") }
        assertEquals(1, files.size)
        val lines = files[0].readLines().map(::JSONObject)
        assertEquals(listOf("session", "search"), lines.map { it.getString("ev") })
        val e = lines[1]
        assertEquals("a\"b\\c", e.getString("q"))
        assertEquals(7, e.getInt("hits"))
        assertEquals(1.234, e.getDouble("db_ms"), 1e-9)
        assertEquals(0.005, e.getDouble("tiny_ms"), 1e-9)
        assertTrue(e.getBoolean("ok"))
        assertTrue(e.getString("t").endsWith("Z") && e.has("up") && e.has("s"))
    }
}
