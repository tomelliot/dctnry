package app.wortlaut.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.wortlaut.AboutInfo
import app.wortlaut.AppModel
import app.wortlaut.R
import app.wortlaut.ui.theme.Wort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Licence(val title: String, val load: suspend () -> String)

/** Data sources, versions and full licence texts. Everything shown here is bundled. */
@Composable
fun AboutScreen(model: AppModel) {
    val info by produceState<AboutInfo?>(null) { value = model.about() }
    val context = LocalContext.current
    var open by remember { mutableStateOf<String?>(null) }
    val text by produceState<List<String>>(emptyList(), open, info) {
        val i = info
        value = if (open == null || i == null) emptyList() else withContext(Dispatchers.Default) {
            val raw = when (open) {
                "gpl" -> i.gpl
                "cc" -> i.ccBySa
                else -> context.assets.open("licenses/$open.txt").use { it.readBytes().toString(Charsets.UTF_8) }
            }
            raw.split(Regex("\\n\\s*\\n")).map { p -> p.trim().replace(Regex("\\s*\\n\\s*"), " ") }.filter { it.isNotEmpty() }
        }
    }
    val bundled = listOf(
        AboutInfo.Source("Atkinson Hyperlegible Next", "Braille Institute", "", "OFL 1.1"),
        AboutInfo.Source("Material Symbols", "Google", "", "Apache 2.0"),
    )
    val licences = listOf("gpl" to "GNU General Public License 3", "cc" to "Creative Commons BY-SA 4.0", "ofl" to "SIL Open Font License 1.1", "apache" to "Apache License 2.0")

    Column(Modifier.fillMaxSize().testTag("about_screen")) {
        Hdr("Wortlaut")
        T(
            listOfNotNull(info?.buildDate?.ifEmpty { null }, info?.buildId?.take(12)?.ifEmpty { null }, "GPL-3.0-or-later").joinToString(" · "),
            Wort.type.label, Wort.colors.textSecondary, Modifier.padding(horizontal = BodyInset).padding(bottom = Wort.space.s3),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = BodyInset, end = BodyInset, bottom = Wort.space.s5)) {
            items((info?.sources ?: emptyList()) + bundled, key = { "s" + it.name }) { s -> SourceRow(s) }
            item(key = "h") { H4("Lizenztexte") }
            for ((id, title) in licences) {
                item(key = "l$id") {
                    SrcRow(Modifier.clickable { open = if (open == id) null else id }) {
                        T(title, Wort.type.body.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                        Sym(if (open == id) R.drawable.ic_expand_less else R.drawable.ic_expand_more)
                    }
                }
                if (open == id) items(text.size, key = { "p$id$it" }) { i ->
                    T(text[i], Wort.type.label.copy(fontWeight = FontWeight.Normal), Wort.colors.textSecondary, Modifier.padding(bottom = Wort.space.s3))
                }
            }
        }
    }
}

@Composable
private fun SourceRow(s: AboutInfo.Source) {
    SrcRow {
        Column(Modifier.weight(1f)) {
            T(s.name, Wort.type.body.copy(fontWeight = FontWeight.SemiBold))
            val sub = listOf(s.url.removePrefix("https://").removePrefix("http://").substringBefore('/'), s.version).filter { it.isNotEmpty() }.joinToString(" · ")
            if (sub.isNotEmpty()) T(sub, Wort.type.label, Wort.colors.textSecondary)
        }
        Spacer(Modifier.width(Wort.space.s3))
        T(s.license, Wort.type.label, Wort.colors.textSecondary, align = TextAlign.End)
    }
}

@Composable
private fun SrcRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(Wort.size.hairline).background(Wort.colors.line))
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = Wort.space.s2), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}
