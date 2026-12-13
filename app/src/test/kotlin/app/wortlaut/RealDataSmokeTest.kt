package app.wortlaut

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wortlaut.data.Dictionary
import app.wortlaut.ui.AppRoot
import app.wortlaut.ui.theme.WortlautTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.SQLiteMode
import java.io.File

/**
 * The real dictionary through the real UI: searches, opens entries and reference pages for a spread of
 * words and renders them (PNGs go to build/real-data/, not into the golden set). Catches data shapes the
 * fixtures don't have. Skipped when dict.db has not been built.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = "w412dp-h863dp-xhdpi")
class RealDataSmokeTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun lookups() {
        val file = File(System.getProperty("wortlaut.dict"))
        assumeTrue("dict.db not built", file.exists())
        val dict = Dictionary(file)
        val model = AppModel(ApplicationProvider.getApplicationContext<TestApp>(), autoLoad = false)
        compose.setContent { WortlautTheme(darkTheme = false) { AppRoot(model, {}, {}) } }

        for (q in listOf("Haus", "ging", "aufstehen", "gut", "house", "went", "Mädchen", "strasse", "ha", "Geschwindigkeitsbegrenzung", "to run", "sein", "der Hund", "better")) {
            val hits = dict.search(q)
            assertTrue("no hits for $q", hits.isNotEmpty())
            val best = hits.first().takeIf { it.exact }?.let { dict.entry(it.entryId) }
            model.newSearch()
            model.query.setTextAndPlaceCursorAtEnd(q)
            model.results = Results(q, hits, best)
            compose.waitForIdle()
            shot("search-$q")

            val entry = dict.entry(hits.first().entryId)
            assertNotNull(entry)
            model.entries[entry!!.id] = entry
            model.push(Screen.Entry(entry.id, entry.seed(), "h${entry.id}"))
            compose.waitForIdle()
            shot("entry-$q")
            if (entry.hasReference) {
                model.push(Screen.Reference(entry.id, entry.seed()))
                compose.waitForIdle()
                shot("reference-$q")
            }
        }
        dict.close()
    }

    private fun shot(name: String) {
        compose.onRoot().captureRoboImage("build/real-data/${name.replace(' ', '_')}.png")
    }
}
