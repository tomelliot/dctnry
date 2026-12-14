package app.wortlaut.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.ui.theme.Wort

private const val DOT = " · "

fun genitiveArticle(g: Gender?): String = when (g) { Gender.F, Gender.PL -> "der"; else -> "des" }

/**
 * The grammar-facts line under an entry's headword: plural and genitive for nouns, principal parts for
 * verbs, comparison for adjectives. Falls back to the part of speech.
 */
@Composable
@ReadOnlyComposable
fun facts(e: Entry): AnnotatedString {
    val forms = forms(e)
    return when {
        forms.isEmpty() -> AnnotatedString(posLabel(e.pos))
        e.lang == Lang.EN && e.pos == "noun" -> AnnotatedString("noun$DOT") + forms
        else -> forms
    }
}

/** The line under the best result: its type, set as quietly as on the other rows, then the grammar facts. */
@Composable
@ReadOnlyComposable
fun typedFacts(e: Entry): AnnotatedString {
    val forms = forms(e)
    val type = typeLabel(e.lang, e.pos, e.gender)
    if (type.isEmpty()) return forms
    val quiet = TypeStyle.toSpanStyle().copy(color = Wort.colors.textTertiary)
    return buildAnnotatedString {
        withStyle(quiet) { append(type); if (forms.isNotEmpty()) append(DOT) }
        append(forms)
    }
}

@Composable
@ReadOnlyComposable
private fun forms(e: Entry): AnnotatedString {
    val pl = Wort.colors.genderPl
    return buildAnnotatedString {
        fun sep() { if (length > 0) append(DOT) }
        if (e.lang == Lang.DE) {
            if (e.pos == "noun") {
                e.plural?.let {
                    if (e.gender != Gender.PL) {
                        withStyle(SpanStyle(color = pl, fontWeight = FontWeight.SemiBold)) { append("die") }
                        append(' ')
                    }
                    append(it)
                }
                e.genitive?.let { sep(); append(genitiveArticle(e.gender)); append(' '); append(it) }
            }
            e.verb?.let { v ->
                v.pres3?.let { sep(); append(it) }
                v.pret?.let { sep(); append(it) }
                v.pp?.let {
                    sep()
                    when (v.aux) { "sein" -> append("ist "); "haben" -> append("hat "); "haben/sein" -> append("hat/ist ") }
                    append(it)
                }
            }
        } else {
            e.everb?.let { v ->
                for (f in listOfNotNull(v.s3, v.past, v.pp.takeIf { it != v.past })) { sep(); append(f) }
            }
            if (e.pos == "noun") e.plural?.let { sep(); append(it) }
        }
        if (e.comp.isNotEmpty() && length == 0) append(e.comp.joinToString(DOT))
    }
}

/** The type under a word in a list: the quietest text on the row. `micro` without its bold and its tracking. */
val TypeStyle: TextStyle = Wort.type.micro.copy(fontWeight = FontWeight.Normal, letterSpacing = 0.em)

/** Short part of speech for list rows. Empty for a German noun with an article: der, die or das already says noun. */
fun typeLabel(lang: Lang, pos: String, gender: Gender?): String = when (pos) {
    "noun" -> if (lang == Lang.DE && gender != null) "" else "noun"
    "intj" -> "interj"
    "particle" -> "part"
    "other" -> ""
    else -> pos
}

fun posLabel(pos: String): String = when (pos) {
    "adj" -> "adjective"; "adv" -> "adverb"; "prep" -> "preposition"; "conj" -> "conjunction"
    "pron" -> "pronoun"; "det" -> "determiner"; "num" -> "numeral"; "intj" -> "interjection"
    "abbr" -> "abbreviation"; "other" -> ""
    else -> pos
}
