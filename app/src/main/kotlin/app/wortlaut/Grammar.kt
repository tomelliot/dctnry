package app.wortlaut

import android.content.Context
import androidx.compose.runtime.Immutable
import app.wortlaut.data.Gender
import org.json.JSONArray
import org.json.JSONObject

/** Grammar reference content, parsed from assets/grammar.json (docs/CONTRACTS.md §3). */
@Immutable
class Grammar(val topics: List<Topic>) {
    fun topic(id: String): Topic? = topics.firstOrNull { it.id == id }

    @Immutable class Topic(val id: String, val icon: String, val title: String, val hint: String, val sections: List<Section>)
    @Immutable class Section(val title: String?, val blocks: List<Block>)
    @Immutable class Axis(val label: String, val gender: Gender?)
    @Immutable class Row(val label: String, val gender: Gender?, val cells: List<String>)
    @Immutable class Slot(val role: String, val text: String)

    sealed interface Block
    @Immutable class Table(val title: String?, val cols: List<Axis>, val rows: List<Row>) : Block
    @Immutable class Pairs(val items: List<Pair<String, String>>) : Block
    @Immutable class Slots(val items: List<Slot>, val en: String?) : Block
    @Immutable class Note(val text: String) : Block

    companion object {
        @Volatile private var cached: Grammar? = null

        fun load(context: Context): Grammar = cached ?: parse(
            context.assets.open("grammar.json").use { it.readBytes().toString(Charsets.UTF_8) },
        ).also { cached = it }

        fun parse(json: String): Grammar {
            val topics = JSONObject(json).getJSONArray("topics").map { t ->
                Topic(
                    id = t.getString("id"), icon = t.optString("icon"), title = t.getString("title"), hint = t.optString("hint"),
                    sections = t.getJSONArray("sections").map { s ->
                        Section(s.optString("title").ifEmpty { null }, s.getJSONArray("blocks").map(::block))
                    },
                )
            }
            return Grammar(topics)
        }

        private fun block(b: JSONObject): Block = when (b.getString("type")) {
            "table" -> Table(
                title = b.optString("title").ifEmpty { null },
                cols = b.getJSONArray("cols").map { Axis(it.optString("label"), Gender.of(it.optString("gender"))) },
                rows = b.getJSONArray("rows").map { r ->
                    val cells = r.getJSONArray("cells")
                    Row(r.optString("label"), Gender.of(r.optString("gender")), List(cells.length()) { cells.getString(it) })
                },
            )
            "pairs" -> b.getJSONArray("items").let { a -> Pairs(List(a.length()) { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }) }
            "slots" -> Slots(b.getJSONArray("items").map { Slot(it.optString("role"), it.getString("text")) }, b.optString("en").ifEmpty { null })
            else -> Note(b.optString("text"))
        }

        private inline fun <T> JSONArray.map(f: (JSONObject) -> T): List<T> = List(length()) { f(getJSONObject(it)) }
    }
}
