package app.wortlaut.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wortlaut.AppModel
import app.wortlaut.R
import app.wortlaut.Results
import app.wortlaut.Screen
import app.wortlaut.data.Entry
import app.wortlaut.data.Gender
import app.wortlaut.data.Hit
import app.wortlaut.data.Lang
import app.wortlaut.data.Saved
import app.wortlaut.sharedKey
import app.wortlaut.ui.theme.Wort

@Composable
fun SearchScreen(model: AppModel) {
    // Only this boolean is read here, so typing recomposes the list, not the screen.
    val empty by remember { derivedStateOf { model.query.text.isBlank() } }
    if (empty) EmptyState(model) else ResultList(model)
}

// ── Results ────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun ResultList(model: AppModel) {
    val results = model.results ?: return
    val state = rememberLazyListState()
    var shown by remember { mutableStateOf<Results?>(null) }
    if (shown !== results) {
        shown = results
        state.requestScrollToItem(0)       // new query → best row back next to the field
    }
    // Bottom-anchored: the best match sits directly above the search field, in the thumb zone.
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        reverseLayout = true,
        contentPadding = PaddingValues(horizontal = Wort.space.s3),
    ) {
        if (results.hits.isEmpty()) {
            item(key = "none", contentType = "none") {
                Box(Modifier.fillMaxWidth().height(Wort.size.row), Alignment.Center) {
                    T("Kein Treffer", Wort.type.label, Wort.colors.textTertiary)
                }
            }
        } else {
            itemsIndexed(results.hits, key = { _, h -> h.entryId }, contentType = { i, _ -> if (i == 0 && results.best != null) 1 else 0 }) { i, hit ->
                val best = if (i == 0) results.best else null
                if (best != null) BestRow(hit, best) { model.open(hit) }
                else WordRow(hit.lang, hit.lemma, hit.pos, hit.gender, hit.summary, hit.form, sharedKey(hit), "result_row") { model.open(hit) }
            }
        }
    }
}

/** A plain ledger row: also used for recents and favourites. */
@Composable
fun WordRow(
    lang: Lang, lemma: String, pos: String, gender: Gender?, summary: String, form: String?,
    sharedKey: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    val german = lang == Lang.DE
    Ledger(german, Wort.size.row, modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag)) {
        Edge(36.dp, gender.takeIf { german })
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (form != null) Via(form)
            T(headword(lemma, gender, lang), Wort.type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, modifier = Modifier.sharedHeadword(sharedKey))
        }
        T(summary, Wort.type.body, Wort.colors.textSecondary, align = if (german) TextAlign.End else TextAlign.Start, maxLines = 1)
        val type = typeLabel(lang, pos, gender)
        if (type.isNotEmpty()) T(type, TypeStyle, Wort.colors.textTertiary, maxLines = 1)
    }
}

/** "ging →": the typed form that led to this lemma. */
@Composable
private fun Via(form: String) {
    T(form, Wort.type.label, Wort.colors.textTertiary, maxLines = 1)
    Sym(R.drawable.ic_arrow_forward, 16.dp, Wort.colors.textTertiary, Modifier.padding(horizontal = 2.dp))
    Spacer(Modifier.width(4.dp))
}

/** Exact match: larger, with the grammar-facts line, so most lookups end here without a tap. */
@Composable
private fun BestRow(hit: Hit, entry: Entry, onClick: () -> Unit) {
    val german = hit.lang == Lang.DE
    Row(
        Modifier.fillMaxWidth().heightIn(min = 76.dp).clickable(onClick = onClick).testTag("result_row").padding(vertical = Wort.space.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (german) { Edge(52.dp, hit.gender); Spacer(Modifier.width(Wort.space.s3)) }
        else Spacer(Modifier.width(Wort.size.edgeWidth + Wort.space.s3))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                val hw: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hit.form != null) Via(hit.form!!)
                        T(headword(hit.lemma, hit.gender, hit.lang), Wort.type.title, maxLines = 1, modifier = Modifier.sharedHeadword(sharedKey(hit)))
                    }
                }
                val tr: @Composable (Modifier) -> Unit = { m ->
                    T(hit.summary, Wort.type.body, Wort.colors.text, m, if (german) TextAlign.End else TextAlign.Start, maxLines = 1)
                }
                if (german) { hw(); Spacer(Modifier.width(Wort.space.s3)); tr(Modifier.weight(1f)) }
                else { tr(Modifier.weight(1f)); Spacer(Modifier.width(Wort.space.s3)); hw() }
            }
            T(typedFacts(entry), Wort.type.label, Wort.colors.textSecondary, Modifier.fillMaxWidth(), if (german) TextAlign.Start else TextAlign.End, maxLines = 1)
        }
        if (german) Spacer(Modifier.width(Wort.size.edgeWidth + Wort.space.s3))
        else { Spacer(Modifier.width(Wort.space.s3)); Edge(52.dp) }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedHeadword(key: String): Modifier {
    val nav = LocalNavScopes.current ?: return this
    return with(nav.shared) {
        this@sharedHeadword.sharedBounds(
            rememberSharedContentState(key),
            nav.visibility,
            boundsTransform = { _, _ -> tween(Wort.motion.slow, easing = Wort.motion.shared) },
        )
    }
}

// ── Empty query: favourites and recents ────────────────────────────────────────────────────────

@Composable
private fun EmptyState(model: AppModel) {
    val recents = model.recents
    val favourites = model.favourites
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            reverseLayout = true,
            contentPadding = PaddingValues(horizontal = Wort.space.s3),
        ) {
            // Reverse layout: first item is nearest the field. Most recent lookup first.
            items(recents, key = { "r" + it.key }, contentType = { 0 }) { s ->
                RecentRow(s, onOpen = { model.open(s, "r" + s.key) }, onRemove = { model.removeRecent(s) }, Modifier.animateItem())
            }
            if (recents.isNotEmpty()) item(key = "mr", contentType = 2) { Mark(R.drawable.ic_history) }
            items(favourites, key = { "f" + it.key }, contentType = { 1 }) { s ->
                WordRow(s.lang, s.lemma, s.pos, s.gender, s.summary, null, "f" + s.key, "saved_row", Modifier.animateItem()) { model.open(s, "f" + s.key) }
            }
            if (favourites.isNotEmpty()) item(key = "mf", contentType = 2) { Mark(R.drawable.ic_star_fill) }
        }
        // Out of the thumb zone on purpose: opened perhaps once.
        IconBtn(R.drawable.ic_info, { model.push(Screen.About) }, Modifier.align(Alignment.TopEnd).padding(end = Wort.space.s1), Wort.colors.textSecondary, "about")
    }
}

@Composable
private fun RecentRow(s: Saved, onOpen: () -> Unit, onRemove: () -> Unit, modifier: Modifier) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onRemove() },
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().padding(vertical = 4.dp).background(Wort.colors.sunken, RoundedCornerShape(Wort.radius.sm)).padding(horizontal = Wort.space.s4),
                horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically,
            ) { Sym(R.drawable.ic_delete, tint = Wort.colors.textSecondary) }
        },
    ) {
        WordRow(s.lang, s.lemma, s.pos, s.gender, s.summary, null, "r" + s.key, "saved_row", Modifier.background(Wort.colors.bg), onOpen)
    }
}

/** Section marker: a small icon and a hairline. No text. */
@Composable
private fun Mark(icon: Int) {
    Row(
        Modifier.fillMaxWidth().height(28.dp).padding(horizontal = Wort.space.s3 + Wort.size.edgeWidth),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sym(icon, Wort.icon.sm, Wort.colors.textTertiary)
        Spacer(Modifier.width(Wort.space.s2))
        Box(Modifier.weight(1f).height(Wort.size.hairline).background(Wort.colors.line))
    }
}
