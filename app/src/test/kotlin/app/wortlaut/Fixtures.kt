package app.wortlaut

import app.wortlaut.data.Conjugation
import app.wortlaut.data.Declension
import app.wortlaut.data.Dictionary
import app.wortlaut.data.EnglishVerb
import app.wortlaut.data.Entry
import app.wortlaut.data.Example
import app.wortlaut.data.Gender
import app.wortlaut.data.Hit
import app.wortlaut.data.Lang
import app.wortlaut.data.Saved
import app.wortlaut.data.Sense
import app.wortlaut.data.Translation
import app.wortlaut.data.VerbParts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

/** No dictionary file under test: screens are fed the same content as the HTML mock-ups. */
class TestApp : WortlautApp() {
    override fun openDictionary(): Deferred<Dictionary> = CompletableDeferred()
    override val perfLog: Boolean get() = false
    override fun cachePages() = Unit
}

object Fixtures {
    private var nextId = 1L
    private fun de(lemma: String, summary: String, pos: String = "verb", g: Gender? = null, form: String? = null, exact: Boolean = false) =
        Hit(nextId++, Lang.DE, lemma, pos, g, summary, form, exact)
    private fun en(lemma: String, summary: String, pos: String = "adj") = Hit(nextId++, Lang.EN, lemma, pos, null, summary)
    private fun t(text: String, g: Gender? = null, id: Long = 0) = Translation(text, id, g)

    /** design/final/search.html#typing, best first. */
    val typing = listOf(
        de("haben", "to have"), de("Haus", "house, home, building", "noun", Gender.N), de("Hand", "hand", "noun", Gender.F),
        en("hand", "Hand", "noun"), de("halten", "to hold, to stop, to keep"), en("half", "halb, Hälfte"),
        de("helfen", "to help", form = "half"), en("happy", "glücklich, froh"), de("Hals", "neck, throat", "noun", Gender.M),
        en("hard", "hart, schwer, schwierig"),
    )

    val gehen = entry(100, Lang.DE, "gehen", "verb", null, senses = listOf(Sense(null, listOf(t("to go"), t("to walk")))),
        verb = VerbParts("geht", "ging", "gegangen", "sein", null, false))

    /** design/final/search.html#exact */
    val exact = listOf(
        Hit(100, Lang.DE, "gehen", "verb", null, "to go, to walk", "ging", true),
        en("ginger", "Ingwer", "noun"), en("gingerbread", "Lebkuchen, Pfefferkuchen", "noun"), en("gingerly", "behutsam, vorsichtig"),
        de("Gingko", "ginkgo", "noun", Gender.M),
    )

    val favourites = listOf(
        Saved(Lang.DE, "Feierabend", "noun", Gender.M, "end of the working day"),
        Saved(Lang.DE, "Sehnsucht", "noun", Gender.F, "longing, yearning"),
        Saved(Lang.EN, "nevertheless", "adv", null, "trotzdem, dennoch"),
    )
    val recents = listOf(
        Saved(Lang.DE, "Fernweh", "noun", Gender.N, "wanderlust"),
        Saved(Lang.DE, "anfangen", "verb", null, "to begin, to start"),
        Saved(Lang.DE, "Gelegenheit", "noun", Gender.F, "opportunity, occasion"),
        Saved(Lang.DE, "schließlich", "adv", null, "finally, after all"),
        Saved(Lang.EN, "thorough", "adj", null, "gründlich, sorgfältig"),
    )

    val haus = entry(
        200, Lang.DE, "Haus", "noun", Gender.N, plural = "Häuser", genitive = "Hauses",
        senses = listOf(
            Sense("building", listOf(t("house", id = 300), t("building"))), Sense("where one lives", listOf(t("home"))),
            Sense("family, dynasty", listOf(t("house"), t("dynasty"))), Sense("people living together", listOf(t("household"))),
            Sense("theatre, company", listOf(t("house"), t("firm"))),
        ),
        decl = Declension(listOf("Haus", "Hauses", "Haus", "Haus"), listOf("Häuser", "Häuser", "Häusern", "Häuser")),
        examples = listOf(Example("Wir haben ein Haus am See gekauft.", "We bought a house by the lake."), Example("Ich bin um sechs zu Hause.", "I’ll be home at six.")),
    )

    val aufstehen = entry(
        201, Lang.DE, "aufstehen", "verb", null,
        senses = listOf(
            Sense("from bed", listOf(t("to get up"))), Sense("from sitting", listOf(t("to stand up"), t("to rise"))),
            Sense("rebel", listOf(t("to rise up"), t("to revolt"))), Sense("door, window", listOf(t("to be open"))),
        ),
        verb = VerbParts("steht auf", "stand auf", "aufgestanden", "sein", "auf", false),
        conj = Conjugation(
            listOf("stehe auf", "stehst auf", "steht auf", "stehen auf", "steht auf", "stehen auf"),
            listOf("stand auf", "standst auf", "stand auf", "standen auf", "standet auf", "standen auf"),
            listOf("stehe auf", "stehest auf", "stehe auf", "stehen auf", "stehet auf", "stehen auf"),
            listOf("stünde auf", "stündest auf", "stünde auf", "stünden auf", "stündet auf", "stünden auf"),
            listOf("steh auf", "steht auf"),
        ),
    )

    val house = entry(
        300, Lang.EN, "house", "noun", null, plural = "houses",
        senses = listOf(
            Sense("building", listOf(t("Haus", Gender.N, 200), t("Gebäude", Gender.N))), Sense("home", listOf(t("Zuhause", Gender.N), t("Wohnung", Gender.F))),
            Sense("dynasty", listOf(t("Haus", Gender.N), t("Geschlecht", Gender.N))), Sense("parliament", listOf(t("Kammer", Gender.F), t("Parlament", Gender.N))),
        ),
    )

    val go = entry(301, Lang.EN, "go", "verb", null, senses = listOf(Sense(null, listOf(t("gehen"), t("fahren")))), everb = EnglishVerb("goes", "went", "gone", "going"))

    private fun entry(
        id: Long, lang: Lang, lemma: String, pos: String, gender: Gender?, plural: String? = null, genitive: String? = null,
        senses: List<Sense>, verb: VerbParts? = null, conj: Conjugation? = null, decl: Declension? = null,
        everb: EnglishVerb? = null, examples: List<Example> = emptyList(),
    ) = Entry(
        id, lang, lemma, pos, gender, listOfNotNull(gender), plural, genitive,
        senses.take(3).mapNotNull { it.translations.firstOrNull()?.text }.distinct().joinToString(", "),
        senses, verb, conj, decl, emptyList(), everb, examples, emptyList(),
    )
}
