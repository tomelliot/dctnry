package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wortlaut.AppModel
import app.wortlaut.Grammar
import app.wortlaut.R
import app.wortlaut.Screen
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.ui.theme.Wort

private val PERSONS = listOf("ich", "du", "er·sie·es", "wir", "ihr", "sie")
private val CASES = listOf("Nom", "Gen", "Dat", "Akk")
private val ARTICLES = mapOf(
    Gender.M to listOf("der", "des", "dem", "den"),
    Gender.F to listOf("die", "der", "der", "die"),
    Gender.N to listOf("das", "des", "dem", "das"),
    Gender.PL to listOf("die", "der", "den", "die"),
)

/** Reference layer: full tables, examples, and the way into the matching grammar topic. */
@Composable
fun ReferenceScreen(model: AppModel, screen: Screen.Reference) {
    val entry = model.entries[screen.id]
    val seed = screen.seed
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("reference")) {
        Head(seed.lang, seed.lemma, seed.gender, entry?.verb?.sep, Wort.type.title, null, null)
        if (entry != null) {
            Column(Modifier.padding(horizontal = BodyInset).padding(bottom = Wort.space.s5)) {
                var first = true
                fun h4(): Boolean = first.also { first = false }

                entry.conj?.let { c ->
                    if (c.pres.size == 6 || c.pret.size == 6) {
                        H4("Indikativ", h4())
                        WTable(listOf(Grammar.Axis("Präsens", null), Grammar.Axis("Präteritum", null)), personRows(c.pres, c.pret), 76.dp)
                    }
                    if (c.k1.size == 6 || c.k2.size == 6) {
                        H4("Konjunktiv", h4())
                        WTable(listOf(Grammar.Axis("I", null), Grammar.Axis("II", null)), personRows(c.k1, c.k2), 76.dp)
                    }
                    if (c.imp.isNotEmpty()) {
                        H4("Imperativ", h4())
                        Pairs(c.imp.zip(listOf("du", "ihr")).filter { it.first.isNotEmpty() }.map { "${it.first}!" to it.second })
                    }
                }
                entry.decl?.let { d ->
                    H4("Deklination", h4())
                    val g = entry.gender
                    val hasSg = d.sg.size == 4 && g != Gender.PL
                    val hasPl = d.pl.size == 4
                    val cols = buildList {
                        if (hasSg) add(Grammar.Axis("Singular", g))
                        if (hasPl) add(Grammar.Axis("Plural", Gender.PL))
                    }
                    val rows = CASES.mapIndexed { i, case ->
                        Grammar.Row(case, null, buildList {
                            if (hasSg) add(form(ARTICLES[g]?.get(i), d.sg[i], d.sg[0]))
                            if (hasPl) add(form(ARTICLES[Gender.PL]!![i], d.pl[i], d.pl[0]))
                        })
                    }
                    if (cols.isNotEmpty()) WTable(cols, rows)
                }
                if (entry.examples.isNotEmpty()) {
                    H4("Beispiele", h4())
                    for (ex in entry.examples) ExampleBlock(ex.text, ex.translation, entry.lang)
                }
                for (n in entry.notes) Note(n)
                grammarTopicFor(entry)?.let { (id, title) -> TopicLink(title) { model.push(Screen.Topic(id)) } }
            }
        }
    }
}

/** Article + form; an ending added to the nominative is marked as the part that changes. */
private fun form(article: String?, word: String, nominative: String): String {
    if (word.isEmpty() || word == "-" || word == "—") return "–"
    val marked = if (word.length > nominative.length && nominative.isNotEmpty() && word.startsWith(nominative) && ' ' !in word && '[' !in word)
        nominative + "[" + word.substring(nominative.length) + "]" else word
    return if (article == null) marked else "$article $marked"
}

private fun personRows(a: List<String>, b: List<String>): List<Grammar.Row> =
    PERSONS.mapIndexed { i, p -> Grammar.Row(p, null, listOf(a.getOrNull(i).orDash(), b.getOrNull(i).orDash())) }

private fun String?.orDash() = if (isNullOrEmpty()) "–" else this

private fun grammarTopicFor(e: Entry): Pair<String, String>? = when {
    e.lang != Lang.DE -> null
    e.pos == "verb" -> "verbs" to "Verben"
    e.pos == "noun" -> "nouns" to "Nomen"
    e.pos == "adj" -> "adjectives" to "Adjektive"
    e.pos == "prep" -> "prepositions" to "Präpositionen"
    e.pos == "pron" || e.pos == "det" -> "pronouns" to "Pronomen"
    else -> null
}

/** Each sentence sits on its language's side with its edge, like everything else. */
@Composable
private fun ExampleBlock(text: String, translation: String?, lang: Lang) {
    val out = Wort.space.s3 + Wort.size.edgeWidth
    val (de, en) = if (lang == Lang.DE) text to translation else translation to text
    Column(Modifier.padding(top = Wort.space.s3)) {
        // The edges hang in the 15dp gutter so sentence text stays on the page's text column.
        if (de != null) Row(Modifier.fillMaxWidth().offset(x = -out), verticalAlignment = Alignment.CenterVertically) {
            Edge(20.dp)
            Spacer(Modifier.width(Wort.space.s3))
            T(de, Wort.type.body, modifier = Modifier.weight(1f))
        }
        if (en != null) Row(Modifier.fillMaxWidth().padding(top = Wort.space.s1).offset(x = out), verticalAlignment = Alignment.CenterVertically) {
            T(en, Wort.type.body, Wort.colors.textSecondary, Modifier.weight(1f), TextAlign.End)
            Spacer(Modifier.width(Wort.space.s3))
            Edge(20.dp)
        }
    }
}

@Composable
private fun TopicLink(title: String, onClick: () -> Unit) {
    Column(Modifier.padding(top = Wort.space.s5).fillMaxWidth().clickable(onClick = onClick).testTag("topic_link")) {
        Box(Modifier.fillMaxWidth().height(Wort.size.hairline).background(Wort.colors.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Sym(R.drawable.ic_menu_book)
            Spacer(Modifier.width(Wort.space.s3))
            T(title, Wort.type.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            Sym(R.drawable.ic_chevron_right)
        }
        Box(Modifier.fillMaxWidth().height(Wort.size.hairline).background(Wort.colors.line))
    }
}
