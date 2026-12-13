package app.wortlaut.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.ui.theme.Wort

private const val DOT = " · "

fun genitiveArticle(g: Gender?): String = when (g) { Gender.F, Gender.PL -> "der"; else -> "des" }

/**
 * The grammar-facts line under a headword: plural and genitive for nouns, principal parts for verbs,
 * comparison for adjectives. Falls back to the part of speech.
 */
@Composable
@ReadOnlyComposable
fun facts(e: Entry): AnnotatedString {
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
            if (e.pos == "noun") e.plural?.let { append("noun"); sep(); append(it) }
        }
        if (e.comp.isNotEmpty() && length == 0) append(e.comp.joinToString(DOT))
        if (length == 0) append(posLabel(e.pos))
    }
}

fun posLabel(pos: String): String = when (pos) {
    "adj" -> "adjective"; "adv" -> "adverb"; "prep" -> "preposition"; "conj" -> "conjunction"
    "pron" -> "pronoun"; "det" -> "determiner"; "num" -> "numeral"; "intj" -> "interjection"
    "abbr" -> "abbreviation"; "other" -> ""
    else -> pos
}
