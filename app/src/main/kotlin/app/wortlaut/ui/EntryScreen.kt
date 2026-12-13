package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wortlaut.AppModel
import app.wortlaut.Screen
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.data.Translation
import app.wortlaut.ui.theme.Wort

@Composable
fun EntryScreen(model: AppModel, screen: Screen.Entry) {
    val entry = model.entries[screen.id]
    val seed = screen.seed
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("entry")) {
        // Glance layer: headword + facts, then the top translations on the other language's side.
        Head(
            lang = seed.lang, lemma = entry?.lemma ?: seed.lemma, gender = entry?.gender ?: seed.gender,
            sep = entry?.verb?.sep, style = Wort.type.display, sharedKey = screen.sharedKey,
            meta = entry?.let { facts(it) },
        )
        if (entry != null) {
            val top = topTranslations(entry)
            if (entry.lang == Lang.DE) AnswerEnglish(top) { model.open(it, entry.lang) }
            else AnswerGerman(top) { model.open(it, entry.lang) }
            // Detail layer: every sense, label on the headword's side, translations on the other.
            if (entry.senses.size > 1 || entry.senses.firstOrNull()?.label != null || (entry.senses.firstOrNull()?.translations?.size ?: 0) > top.size) {
                Box(Modifier.padding(horizontal = Wort.space.s3).fillMaxWidth().height(Wort.size.hairline).background(Wort.colors.line))
                Column(Modifier.padding(vertical = Wort.space.s2, horizontal = Wort.space.s3)) {
                    for (sense in entry.senses) SenseRow(sense.label, sense.translations, entry.lang) { model.open(it, entry.lang) }
                }
            }
        }
    }
}

/** First translation of each sense, in sense order, topped up from the first sense: at most three. */
fun topTranslations(e: Entry): List<Translation> {
    val out = ArrayList<Translation>(3)
    fun add(t: Translation) { if (out.size < 3 && out.none { it.text == t.text }) out.add(t) }
    for (s in e.senses) s.translations.firstOrNull()?.let(::add)
    e.senses.firstOrNull()?.translations?.forEach(::add)
    return out
}

/** Headword block. German: edge left, start-aligned. English: edge right, end-aligned. */
@Composable
fun Head(lang: Lang, lemma: String, gender: Gender?, sep: String?, style: TextStyle, sharedKey: String?, meta: AnnotatedString?) {
    val german = lang == Lang.DE
    Row(Modifier.fillMaxWidth().padding(top = Wort.space.s5).padding(horizontal = Wort.space.s3).height(IntrinsicSize.Min)) {
        if (german) { StretchEdge(gender); Spacer(Modifier.width(Wort.space.s3)) } else Spacer(Modifier.width(Wort.size.edgeWidth + Wort.space.s3))
        Column(Modifier.weight(1f), horizontalAlignment = if (german) Alignment.Start else Alignment.End) {
            T(
                lemmaText(lemma, gender, lang, sep), style,
                align = if (german) TextAlign.Start else TextAlign.End,
                modifier = if (sharedKey != null) Modifier.sharedHeadword(sharedKey) else Modifier,
            )
            if (meta != null && meta.isNotEmpty()) {
                T(meta, Wort.type.label, Wort.colors.textSecondary, Modifier.padding(top = Wort.space.s1), if (german) TextAlign.Start else TextAlign.End)
            }
        }
        if (german) Spacer(Modifier.width(Wort.size.edgeWidth + Wort.space.s3)) else { Spacer(Modifier.width(Wort.space.s3)); StretchEdge(null) }
    }
}

@Composable
private fun StretchEdge(gender: Gender?) {
    Box(Modifier.width(Wort.size.edgeWidth).fillMaxHeight().background(Wort.colors.gender(gender), RoundedCornerShape(Wort.radius.edge)))
}

/** Article in gender hue; separable verbs show the split point: auf·stehen. */
@Composable
@ReadOnlyComposable
private fun lemmaText(lemma: String, gender: Gender?, lang: Lang, sep: String?): AnnotatedString {
    if (sep != null && lemma.length > sep.length && lemma.startsWith(sep)) {
        val dot = Wort.colors.textTertiary
        return buildAnnotatedString {
            append(sep)
            withStyle(SpanStyle(color = dot, fontWeight = FontWeight.Normal)) { append('·') }
            append(lemma, sep.length, lemma.length)
        }
    }
    return headword(lemma, gender, lang)
}

/** German headword → English answers, right side, neutral edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerEnglish(top: List<Translation>, onOpen: (Translation) -> Unit) {
    if (top.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = Wort.space.s5, bottom = Wort.space.s5).padding(horizontal = Wort.space.s3).height(IntrinsicSize.Min)) {
        Spacer(Modifier.width(Wort.size.edgeWidth + Wort.space.s3))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            T(
                top[0].text, Wort.type.display.copy(fontWeight = FontWeight.SemiBold), align = TextAlign.End,
                modifier = Modifier.clickable { onOpen(top[0]) },
            )
            if (top.size > 1) {
                FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.End) {
                    for (i in 1 until top.size) {
                        T(
                            top[i].text + if (i < top.lastIndex) ", " else "", Wort.type.title.copy(fontWeight = FontWeight.Normal),
                            Wort.colors.textSecondary, Modifier.clickable { onOpen(top[i]) },
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(Wort.space.s3))
        StretchEdge(null)
    }
}

/** English headword → German answers, left side, one row each with its gender edge. */
@Composable
private fun AnswerGerman(top: List<Translation>, onOpen: (Translation) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Wort.space.s5, bottom = Wort.space.s5).padding(horizontal = Wort.space.s3)) {
        top.forEachIndexed { i, t ->
            val first = i == 0
            Row(
                Modifier.fillMaxWidth().heightIn(min = if (first) 48.dp else 44.dp).clickable { onOpen(t) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Edge(if (first) 36.dp else 30.dp, t.gender)
                Spacer(Modifier.width(Wort.space.s3))
                T(
                    headword(t.text, t.gender, Lang.DE),
                    if (first) Wort.type.display.copy(fontWeight = FontWeight.SemiBold) else Wort.type.title.copy(fontWeight = FontWeight.Normal),
                    if (first) Wort.colors.text else Wort.colors.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SenseRow(label: String?, translations: List<Translation>, lang: Lang, onOpen: (Translation) -> Unit) {
    val german = lang == Lang.DE
    val inset = Wort.space.s3 + Wort.size.edgeWidth
    Row(
        Modifier.fillMaxWidth().heightIn(min = Wort.size.touch).padding(horizontal = inset, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val lab: @Composable () -> Unit = {
            if (label != null) T(label, Wort.type.label, Wort.colors.textTertiary, Modifier.widthIn(max = 150.dp), if (german) TextAlign.Start else TextAlign.End, maxLines = 2)
        }
        val trs: @Composable () -> Unit = {
            FlowRow(Modifier.weight(1f), horizontalArrangement = if (german) Arrangement.End else Arrangement.Start) {
                translations.forEachIndexed { i, t ->
                    val text = if (german) AnnotatedString(t.text) else headword(t.text, t.gender, Lang.DE)
                    T(
                        if (i < translations.lastIndex) text + AnnotatedString(", ") else text,
                        Wort.type.body, modifier = Modifier.clickable { onOpen(t) }.heightIn(min = 32.dp).wrapContentHeight(),
                    )
                }
            }
        }
        if (german) { lab(); Spacer(Modifier.width(Wort.space.s4)); trs() } else { trs(); Spacer(Modifier.width(Wort.space.s4)); lab() }
    }
}
