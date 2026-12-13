package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.wortlaut.Grammar
import app.wortlaut.ui.theme.Wort

/** Inset shared by every reference page: content lines up with ledger text. */
val BodyInset: Dp = 27.dp

@Composable
fun Hdr(text: String) {
    T(text, Wort.type.title, modifier = Modifier.padding(start = BodyInset, end = BodyInset, top = Wort.space.s5, bottom = Wort.space.s2))
}

@Composable
fun H4(text: String, first: Boolean = false) {
    T(text, Wort.type.label, Wort.colors.textSecondary, Modifier.padding(top = if (first) Wort.space.s2 else Wort.space.s5, bottom = Wort.space.s2))
}

/** Compact table. Gender on a column or a row tints it and colours its header: gender is the only hue. */
@Composable
fun WTable(cols: List<Grammar.Axis>, rows: List<Grammar.Row>, rowHead: Dp = 52.dp) {
    val c = Wort.colors
    val pad = if (cols.size >= 4) Wort.space.s2 else Wort.space.s3
    Column(Modifier.fillMaxWidth()) {
        if (cols.any { it.label.isNotEmpty() }) {
            Row(Modifier.height(32.dp)) {
                Spacer(Modifier.width(rowHead))
                for (col in cols) {
                    Box(Modifier.weight(1f).fillMaxHeight().background(c.genderSoft(col.gender)).padding(horizontal = pad), Alignment.CenterStart) {
                        T(col.label, Wort.type.label.copy(fontWeight = FontWeight.Bold), if (col.gender != null) c.gender(col.gender) else c.textSecondary, maxLines = 1)
                    }
                }
            }
        }
        for (row in rows) {
            Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                T(row.label, Wort.type.label, if (row.gender != null) c.gender(row.gender) else c.textTertiary, Modifier.width(rowHead), maxLines = 1)
                row.cells.forEachIndexed { i, cell ->
                    val g = cols.getOrNull(i)?.gender ?: row.gender
                    Box(Modifier.weight(1f).fillMaxHeight().background(c.genderSoft(g)).padding(horizontal = pad, vertical = 6.dp), Alignment.CenterStart) {
                        T(markup(cell), Wort.type.tabular)
                    }
                }
            }
        }
    }
}

@Composable
fun Pairs(items: List<Pair<String, String>>) {
    Column(Modifier.fillMaxWidth()) {
        for ((de, en) in items) {
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                T(markup(de), Wort.type.body.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.width(Wort.space.s4))
                T(markup(en), Wort.type.body, Wort.colors.textSecondary, Modifier.weight(1f), TextAlign.End)
            }
        }
    }
}

/** Word-order pattern: the sentence cut into labelled positions; the finite verb is the marked one. */
@Composable
fun Slots(b: Grammar.Slots) {
    val c = Wort.colors
    Column(Modifier.fillMaxWidth().padding(top = Wort.space.s2)) {
        SlotRow {
            b.items.forEachIndexed { i, slot ->
                val verb = slot.role == "V"
                val r = Wort.radius.sm
                val shape = RoundedCornerShape(
                    topStart = if (i == 0) r else 0.dp, bottomStart = if (i == 0) r else 0.dp,
                    topEnd = if (i == b.items.lastIndex) r else 0.dp, bottomEnd = if (i == b.items.lastIndex) r else 0.dp,
                )
                Column(
                    Modifier.background(if (verb) c.accentSoft else c.surface, shape)
                        .padding(horizontal = Wort.space.s3, vertical = Wort.space.s2),
                ) {
                    T(slot.role, Wort.type.micro, c.textTertiary, Modifier.padding(bottom = 2.dp), maxLines = 1)
                    T(markup(slot.text), if (verb) Wort.type.body.copy(fontWeight = FontWeight.Bold) else Wort.type.body)
                }
            }
        }
        if (b.en != null) T(b.en, Wort.type.label, c.textSecondary, Modifier.fillMaxWidth().padding(top = Wort.space.s1), TextAlign.End)
    }
}

@Composable
fun Note(text: String) {
    T(markup(text), Wort.type.label.copy(fontWeight = FontWeight.Normal), Wort.colors.textSecondary, Modifier.padding(top = Wort.space.s3))
}

@Composable
fun Blocks(blocks: List<Grammar.Block>) {
    for (b in blocks) when (b) {
        is Grammar.Table -> {
            if (b.title != null) T(b.title, Wort.type.micro, Wort.colors.textTertiary, Modifier.padding(top = Wort.space.s3, bottom = Wort.space.s1))
            WTable(b.cols, b.rows, rowHead = if (b.rows.any { it.label.length > 5 }) 76.dp else 52.dp)
        }
        is Grammar.Pairs -> Pairs(b.items)
        is Grammar.Slots -> Slots(b)
        is Grammar.Note -> Note(b.text)
    }
}

/** Like CSS `flex: 1 1 auto`: every slot gets its natural width plus an equal share of what is left. */
@Composable
private fun SlotRow(content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = 2.dp.roundToPx()
        val width = constraints.maxWidth
        val natural = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val free = width - gap * (measurables.size - 1)
        val sum = natural.sum().coerceAtLeast(1)
        val widths = if (sum <= free) natural.map { it + (free - sum) / measurables.size } else natural.map { it * free / sum }
        val height = measurables.indices.maxOf { measurables[it].minIntrinsicHeight(widths[it]) }
        val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(widths[i], height)) }
        layout(width, height) {
            var x = 0
            for (p in placeables) { p.place(x, 0); x += p.width + gap }
        }
    }
}
