package app.wortlaut

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.wortlaut.data.Entry
import app.wortlaut.ui.AppRoot
import app.wortlaut.ui.theme.WortlautTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every screen in light and dark, fed the same content as design/final/<screen>.html, so the PNGs
 * under src/test/screenshots can be laid next to design/screens/<screen>/final-*.png (tools/compare-screens.py).
 *
 * Record: ./gradlew :app:recordRoborazziDebug   Verify: ./gradlew :app:verifyRoborazziDebug
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = TestApp::class, qualifiers = FULL)
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun model() = AppModel(ApplicationProvider.getApplicationContext<TestApp>(), autoLoad = false)

    private fun AppModel.show(e: Entry, reference: Boolean = false) {
        entries[e.id] = e
        push(Screen.Entry(e.id, e.seed(), "h${e.id}"))
        if (reference) push(Screen.Reference(e.id, e.seed()))
    }

    private fun one(name: String, dark: Boolean, setup: AppModel.() -> Unit) {
        val model = model().apply(setup)
        compose.setContent { WortlautTheme(darkTheme = dark) { AppRoot(model, onFullyDrawn = {}, onExit = {}) } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("src/test/screenshots/$name-${if (dark) "dark" else "light"}.png")
    }

    private val typing: AppModel.() -> Unit = { query.setTextAndPlaceCursorAtEnd("ha"); results = Results("ha", Fixtures.typing, null) }
    private val exact: AppModel.() -> Unit = { query.setTextAndPlaceCursorAtEnd("ging"); results = Results("ging", Fixtures.exact, Fixtures.gehen) }
    private val none: AppModel.() -> Unit = { query.setTextAndPlaceCursorAtEnd("xqz"); results = Results("xqz", emptyList(), null) }
    private val empty: AppModel.() -> Unit = { recents = Fixtures.recents; applyFavourites(Fixtures.favourites) }

    @Test @Config(qualifiers = SEARCH) fun searchTypingLight() = one("search-typing", false, typing)
    @Test @Config(qualifiers = SEARCH) fun searchTypingDark() = one("search-typing", true, typing)
    @Test @Config(qualifiers = SEARCH) fun searchExactLight() = one("search-exact", false, exact)
    @Test @Config(qualifiers = SEARCH) fun searchExactDark() = one("search-exact", true, exact)
    @Test @Config(qualifiers = SEARCH) fun searchEmptyLight() = one("search-empty", false, empty)
    @Test @Config(qualifiers = SEARCH) fun searchEmptyDark() = one("search-empty", true, empty)
    @Test @Config(qualifiers = SEARCH) fun searchNoneLight() = one("search-none", false, none)

    @Test fun entryNounLight() = one("entry-noun", false) { show(Fixtures.haus) }
    @Test fun entryNounDark() = one("entry-noun", true) { show(Fixtures.haus) }
    @Test fun entryVerbLight() = one("entry-verb", false) { show(Fixtures.aufstehen) }
    @Test fun entryVerbDark() = one("entry-verb", true) { show(Fixtures.aufstehen) }
    @Test fun entryEnglishLight() = one("entry-en", false) { show(Fixtures.house) }
    @Test fun entryEnglishDark() = one("entry-en", true) { show(Fixtures.house) }

    @Test fun referenceVerbLight() = one("reference-verb", false) { show(Fixtures.aufstehen, reference = true) }
    @Test fun referenceVerbDark() = one("reference-verb", true) { show(Fixtures.aufstehen, reference = true) }
    @Test fun referenceNounLight() = one("reference-noun", false) { show(Fixtures.haus, reference = true) }
    @Test fun referenceNounDark() = one("reference-noun", true) { show(Fixtures.haus, reference = true) }

    private val about: AppModel.() -> Unit = {
        aboutForTest = AboutInfo(
            "2026-10-30", "edb3b2533ca8c70a",
            listOf(
                // As written by the pipeline: long names are what breaks this layout.
                AboutInfo.Source("Wiktionary (English edition), German entries, via kaikki.org / wiktextract", "https://kaikki.org/dictionary/German/", "2026-10-30 (enwiktionary dump 2026-10-01)", "CC BY-SA 4.0 (and GFDL)"),
                AboutInfo.Source("Wiktionary (English edition), English entries, via kaikki.org / wiktextract", "https://kaikki.org/dictionary/English/", "2026-10-30 (enwiktionary dump 2026-10-01)", "CC BY-SA 4.0 (and GFDL)"),
                AboutInfo.Source("Wiktionary (German edition), via kaikki.org / wiktextract", "https://kaikki.org/dewiktionary/", "2026-10-30", "CC BY-SA 4.0 (and GFDL)"),
                AboutInfo.Source("FreeDict German-English (Ding, TU Chemnitz)", "https://freedict.org/", "1.9-fd1 (2022-04-15)", "GPL-3.0-or-later and AGPL-3.0-or-later (Ding source: GPL-2.0-or-later)"),
                AboutInfo.Source("FreeDict English-German (Ding, TU Chemnitz)", "https://freedict.org/", "1.9-fd1 (2022-04-15)", "GPL-3.0-or-later and AGPL-3.0-or-later (Ding source: GPL-2.0-or-later)"),
                AboutInfo.Source("FrequencyWords 2018 (OpenSubtitles), German", "https://github.com/hermitdave/FrequencyWords", "2018", "CC BY-SA 4.0 (content)"),
                AboutInfo.Source("FrequencyWords 2018 (OpenSubtitles), English", "https://github.com/hermitdave/FrequencyWords", "2018", "CC BY-SA 4.0 (content)"),
            ),
            "GNU GENERAL PUBLIC LICENSE\n\nVersion 3", "Creative Commons Attribution-ShareAlike 4.0",
        )
        push(Screen.About)
    }

    @Test fun aboutLight() = one("about", false, about)
    @Test fun aboutDark() = one("about", true, about)

    @Test fun grammarHubLight() = one("grammar-hub", false) { push(Screen.Grammar) }
    @Test fun grammarHubDark() = one("grammar-hub", true) { push(Screen.Grammar) }
    @Test fun grammarTopicLight() = one("grammar-topic", false) { push(Screen.Topic("articles")) }
    @Test fun grammarTopicDark() = one("grammar-topic", true) { push(Screen.Topic("articles")) }
    @Test fun grammarWordOrderLight() = one("grammar-word-order", false) { push(Screen.Topic("word-order")) }
    @Test fun grammarWordOrderDark() = one("grammar-word-order", true) { push(Screen.Topic("word-order")) }
    @Test fun grammarVerbsLight() = one("grammar-verbs", false) { push(Screen.Topic("verbs")) }
    @Test fun grammarPronounsLight() = one("grammar-pronouns", false) { push(Screen.Topic("pronouns")) }
    @Test fun grammarNounsLight() = one("grammar-nouns", false) { push(Screen.Topic("nouns")) }
}

// 412dp wide at 2x, like the HTML renders. Heights: the mock-up's 915dp minus status bar (28) and
// navigation area (24); on Search also minus the 286dp keyboard.
private const val FULL = "w412dp-h863dp-xhdpi"
private const val SEARCH = "w412dp-h577dp-xhdpi"
