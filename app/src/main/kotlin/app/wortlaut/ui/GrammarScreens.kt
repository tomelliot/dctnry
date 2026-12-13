package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.wortlaut.AppModel
import app.wortlaut.Grammar
import app.wortlaut.Screen
import app.wortlaut.ui.theme.Wort

/** Icon-led grid, anchored to the bottom so every tile is within thumb reach. */
@Composable
fun GrammarHub(model: AppModel) {
    val grammar by produceState<Grammar?>(null) { value = model.grammar() }
    val line = Wort.colors.line
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Bottom) {
        Hdr("Grammatik")
        val topics = grammar?.topics ?: return@Column
        Column(Modifier.padding(horizontal = BodyInset)) {
            Box(Modifier.fillMaxWidth().height(Wort.size.hairline).background(line))
            topics.chunked(2).forEachIndexed { r, pair ->
                if (r > 0) Box(Modifier.fillMaxWidth().height(Wort.size.hairline).background(line))
                Row(Modifier.fillMaxWidth().height(116.dp)) {
                    Tile(pair[0], left = true, Modifier.weight(1f)) { model.push(Screen.Topic(pair[0].id)) }
                    Box(Modifier.width(Wort.size.hairline).fillMaxHeight().background(line))
                    if (pair.size > 1) Tile(pair[1], left = false, Modifier.weight(1f)) { model.push(Screen.Topic(pair[1].id)) }
                    else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Tile(t: Grammar.Topic, left: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.fillMaxHeight().clickable(onClick = onClick).testTag("grammar_tile")
            .padding(top = Wort.space.s3, bottom = Wort.space.s3, start = if (left) 0.dp else Wort.space.s4, end = if (left) Wort.space.s3 else 0.dp),
    ) {
        Sym(symbol(t.icon), Wort.icon.lg)
        Spacer(Modifier.weight(1f))
        T(t.title, Wort.type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
        T(t.hint, Wort.type.label, Wort.colors.textSecondary, maxLines = 1)
    }
}

@Composable
fun GrammarTopic(model: AppModel, id: String) {
    val grammar by produceState<Grammar?>(null) { value = model.grammar() }
    val topic = grammar?.topic(id)
    Column(Modifier.fillMaxSize().testTag("grammar_topic")) {
        Hdr(topic?.title.orEmpty())
        if (topic != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = BodyInset).padding(bottom = Wort.space.s5)) {
                topic.sections.forEachIndexed { i, s ->
                    if (s.title != null) H4(s.title, first = i == 0)
                    Blocks(s.blocks)
                }
            }
        }
    }
}
