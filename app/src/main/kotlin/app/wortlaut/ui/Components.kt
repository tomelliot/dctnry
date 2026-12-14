package app.wortlaut.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wortlaut.R
import app.wortlaut.data.Gender
import app.wortlaut.data.Lang
import app.wortlaut.ui.theme.Wort
import app.wortlaut.ui.theme.WortColors

// ── Encoding primitives ────────────────────────────────────────────────────────────────────────

/** Gender is the only hue in the app. */
fun WortColors.gender(g: Gender?): Color = when (g) {
    Gender.M -> genderM
    Gender.F -> genderF
    Gender.N -> genderN
    Gender.PL -> genderPl
    null -> edge
}

fun WortColors.genderSoft(g: Gender?): Color = when (g) {
    Gender.M -> genderMSoft
    Gender.F -> genderFSoft
    Gender.N -> genderNSoft
    Gender.PL -> genderPlSoft
    null -> Color.Transparent
}

/** The language edge: 3dp bar, left for German, right for English; gender-coloured on nouns. */
@Composable
fun Edge(height: Dp, gender: Gender? = null, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(Wort.size.edgeWidth, height)
            .background(Wort.colors.gender(gender), RoundedCornerShape(Wort.radius.edge)),
    )
}

/** "der Hund": article in the gender hue, lemma in text colour. */
@Composable
@ReadOnlyComposable
fun headword(lemma: String, gender: Gender?, lang: Lang): AnnotatedString {
    // Some source lemmas already carry their article ("das Haus" as a set phrase): don't add a second one.
    if (gender == null || lang != Lang.DE || lemma.startsWith(gender.article + " ")) return AnnotatedString(lemma)
    val hue = Wort.colors.gender(gender)
    return buildAnnotatedString {
        withStyle(SpanStyle(color = hue, fontWeight = FontWeight.SemiBold)) { append(gender.article) }
        append(' ')
        append(lemma)
    }
}

/** Inline `[..]` emphasis from grammar.json: the part that changes is bold. */
fun markup(text: String): AnnotatedString {
    if (text.indexOf('[') < 0) return AnnotatedString(text)
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val open = text.indexOf('[', i)
            val close = if (open >= 0) text.indexOf(']', open) else -1
            if (open < 0 || close < 0) { append(text, i, text.length); break }
            append(text, i, open)
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text, open + 1, close) }
            i = close + 1
        }
    }
}

/** Extra line height is split evenly above and below the glyphs, as CSS does, so the mock-ups' metrics carry over. */
val CenteredLines = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

// ── Text and icons ─────────────────────────────────────────────────────────────────────────────

@Composable
fun T(
    text: String,
    style: TextStyle,
    color: Color = Wort.colors.text,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align, lineHeightStyle = CenteredLines), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

@Composable
fun T(
    text: AnnotatedString,
    style: TextStyle,
    color: Color = Wort.colors.text,
    modifier: Modifier = Modifier,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align, lineHeightStyle = CenteredLines), overflow = TextOverflow.Ellipsis, maxLines = maxLines)
}

@Composable
fun Sym(@DrawableRes id: Int, size: Dp = Wort.icon.md, tint: Color = Wort.colors.text, modifier: Modifier = Modifier) {
    Image(painterResource(id), null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
}

/** 48dp icon button; the icon alone carries the meaning. */
@Composable
fun IconBtn(@DrawableRes id: Int, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Wort.colors.text, tag: String? = null) {
    Box(
        modifier
            .size(Wort.size.touch)
            .clip(RoundedCornerShape(percent = 50))
            .clickable(remember { MutableInteractionSource() }, ripple(bounded = true), onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Sym(id, tint = tint) }
}

/** Material Symbols name (as used in grammar.json) → bundled vector drawable. No reflection. */
@DrawableRes
fun symbol(name: String): Int = when (name) {
    "person" -> R.drawable.ic_person
    "view_column" -> R.drawable.ic_view_column
    "text_format" -> R.drawable.ic_text_format
    "explore" -> R.drawable.ic_explore
    "autorenew" -> R.drawable.ic_autorenew
    "reorder" -> R.drawable.ic_reorder
    "stacks" -> R.drawable.ic_stacks
    "replay" -> R.drawable.ic_replay
    "swap_horiz" -> R.drawable.ic_swap_horiz
    "translate" -> R.drawable.ic_translate
    else -> R.drawable.ic_menu_book
}

// ── Ledger row layout ──────────────────────────────────────────────────────────────────────────

/**
 * One row of the ledger: edge · headword · translations · empty slot, mirrored for English.
 * The headword takes what it needs up to 62% of the width; the translations get the rest.
 * Under the headword is a line for its type. The line is reserved even when there is no type, so the
 * headwords of all rows sit at one height.
 * Children, in order: edge, headword, translations, and optionally the type.
 */
@Composable
fun Ledger(german: Boolean, minHeight: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val gap = 12.dp.roundToPx()
        val edgeW = 3.dp.roundToPx()
        val width = constraints.maxWidth
        val loose = Constraints(maxHeight = Constraints.Infinity)
        val edge = measurables[0].measure(loose)
        val inner = width - 2 * edgeW - 2 * gap
        val hw = measurables[1].measure(Constraints(maxWidth = (inner * 0.62f).toInt()))
        val trW = (inner - hw.width - gap).coerceAtLeast(0)
        val tr = measurables[2].measure(Constraints(minWidth = trW, maxWidth = trW))
        val type = measurables.getOrNull(3)?.measure(Constraints(maxWidth = inner))
        val line = maxOf(hw.height, tr.height)
        val block = line + TypeStyle.lineHeight.roundToPx()
        val height = maxOf(minHeight.roundToPx(), block, edge.height)
        layout(width, height) {
            val top = (height - block) / 2
            fun cy(h: Int) = top + (line - h) / 2
            val edgeY = (height - edge.height) / 2
            if (german) {
                edge.place(0, edgeY)
                hw.place(edgeW + gap, cy(hw.height))
                tr.place(edgeW + gap + hw.width + gap, cy(tr.height))
                type?.place(edgeW + gap, top + line)
            } else {
                tr.place(edgeW + gap, cy(tr.height))
                hw.place(width - edgeW - gap - hw.width, cy(hw.height))
                type?.place(width - edgeW - gap - type.width, top + line)
                edge.place(width - edgeW, edgeY)
            }
        }
    }
}
