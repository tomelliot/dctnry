package app.wortlaut.data

import org.json.JSONArray
import org.json.JSONObject

enum class Lang { DE, EN;
    companion object { fun of(s: String) = if (s == "de") DE else EN }
    val code get() = if (this == DE) "de" else "en"
}

enum class Gender(val code: String, val article: String) {
    M("m", "der"), F("f", "die"), N("n", "das"), PL("pl", "die");
    companion object {
        fun of(s: String?): Gender? = when (s) { "m" -> M; "f" -> F; "n" -> N; "pl" -> PL; else -> null }
    }
}

object Kind { const val LEMMA = 0; const val FORM = 1; const val PHRASE = 2 }

/** One row of the result list (also used for recents and favourites). */
class Hit(
    val entryId: Long,
    val lang: Lang,
    val lemma: String,
    val pos: String,
    val gender: Gender?,
    val summary: String,
    /** Matched text when the match was an inflected form or phrase key ("ging" → gehen), else null. */
    val form: String? = null,
    /** The whole query matched this key (lemma or form), not just a prefix of it. */
    val exact: Boolean = false,
)

class Translation(val text: String, val targetId: Long, val gender: Gender?)

class Sense(val label: String?, val translations: List<Translation>)

class VerbParts(val pres3: String?, val pret: String?, val pp: String?, val aux: String?, val sep: String?, val refl: Boolean)
class Conjugation(val pres: List<String>, val pret: List<String>, val k1: List<String>, val k2: List<String>, val imp: List<String>)
class Declension(val sg: List<String>, val pl: List<String>)
class EnglishVerb(val s3: String?, val past: String?, val pp: String?, val ing: String?)
class Example(val text: String, val translation: String?)

class Entry(
    val id: Long,
    val lang: Lang,
    val lemma: String,
    val pos: String,
    val gender: Gender?,
    val genders: List<Gender>,
    val plural: String?,
    val genitive: String?,
    val summary: String,
    val senses: List<Sense>,
    val verb: VerbParts?,
    val conj: Conjugation?,
    val decl: Declension?,
    val comp: List<String>,
    val everb: EnglishVerb?,
    val examples: List<Example>,
    val notes: List<String>,
) {
    val hasReference: Boolean get() = conj != null || decl != null || examples.isNotEmpty() || notes.isNotEmpty()
}

internal fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) out.add(if (isNull(i)) "" else getString(i))
    return out
}

internal fun JSONObject.str(key: String): String? = if (has(key) && !isNull(key)) getString(key).ifEmpty { null } else null

internal fun parseTranslations(json: String): List<Translation> {
    val arr = JSONArray(json)
    val out = ArrayList<Translation>(arr.length())
    for (i in 0 until arr.length()) {
        val t = arr.getJSONArray(i)
        out.add(Translation(t.getString(0), t.optLong(1, 0), Gender.of(t.optString(2, ""))))
    }
    return out
}
