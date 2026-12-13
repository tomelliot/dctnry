package app.wortlaut.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A stage that may produce results when exact + prefix search found nothing (e.g. fuzzy matching). */
fun interface FallbackStage {
    fun search(db: Dictionary, key: String, limit: Int): List<Hit>
}

/**
 * Read-only access to dict.db. Not thread-safe by design: all calls are expected on the single
 * dictionary dispatcher. Ranking follows docs/CONTRACTS.md §2 "Runtime ranking".
 */
class Dictionary(file: File, private val fallbacks: List<FallbackStage> = emptyList()) : Closeable {
    private val db: SQLiteDatabase = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
    )

    fun search(query: String, limit: Int = LIMIT): List<Hit> {
        val q = Normalizer.normalize(query)
        if (q.isEmpty()) return emptyList()
        val short = if (limit == LIMIT) shortPrefix[q] else null
        val out = if (short != null) parseHits(short) else searchTables(q, limit)
        if (out.isEmpty()) {
            for (stage in fallbacks) {
                val r = stage.search(this, q, limit)
                if (r.isNotEmpty()) return r
            }
        }
        return typedFirst(query, out)
    }

    /**
     * Folding makes "schön" and "schon" the same key; what was literally typed goes first. Only when an
     * umlaut was typed: plain ASCII input usually means "no umlaut keyboard". Exact hits lead the list.
     */
    private fun typedFirst(query: String, hits: List<Hit>): List<Hit> {
        val typed = query.trim().lowercase()
        if (typed.none { it == 'ä' || it == 'ö' || it == 'ü' }) return hits
        val (literal, rest) = hits.partition { it.exact && (it.form ?: it.lemma).lowercase() == typed }
        return literal + rest
    }

    // ── 1–3 characters: finished lists held in memory ─────────────────────────────────────────

    private val shortPrefix = HashMap<String, String>()
    private var shortLoaded = 0L

    /** Loads the next slice of short-prefix lists; false when done. Sliced so a search never waits for all of it. */
    fun loadShortPrefixes(): Boolean {
        val before = shortLoaded
        db.rawQuery("SELECT id, prefix, hits FROM short_prefix WHERE id > $before ORDER BY id LIMIT 400", null).use { c ->
            while (c.moveToNext()) {
                shortLoaded = c.getLong(0)
                shortPrefix[c.getString(1)] = c.getString(2)
            }
        }
        return shortLoaded != before
    }

    private fun parseHits(lines: String): List<Hit> = lines.split('\n').map { line ->
        val f = line.split('\t')
        val lemma = f[3]
        Hit(
            entryId = f[0].toLong(), exact = f[1] == "1", lang = Lang.of(f[2]), lemma = lemma, pos = f[4],
            gender = Gender.of(f[5].ifEmpty { null }), form = f[6].takeIf { it.isNotEmpty() && it != lemma }, summary = f[7],
        )
    }

    // ── Everything else: the tables ───────────────────────────────────────────────────────────

    internal fun searchTables(q: String, limit: Int = LIMIT): List<Hit> {
        val out = ArrayList<Hit>(limit)
        val seen = HashSet<Long>(limit * 2)

        // A: exact key, lemma matches before form matches (weight order comes straight off the index).
        db.rawQuery("$HIT_SELECT WHERE s.key = ? ORDER BY s.weight LIMIT $limit", arrayOf(q)).use { c ->
            while (c.moveToNext() && out.size < limit) addHit(c, out, seen, exact = true)
        }
        if (out.size >= limit) return out

        // B: prefix. First only row ids in rank order (a precomputed blob for hot prefixes, else a scan of
        // the covering index), then full rows in batches until the list is full. Duplicates of an entry
        // cost a few extra rows, so the first batch is usually the only one.
        val ids = prefixTop(q) ?: prefixScan(q)
        var from = 0
        while (from < ids.size && out.size < limit) {
            val to = minOf(ids.size, from + (limit - out.size) + BATCH_SLACK)
            readRows(ids, from, to, out, seen, limit)
            from = to
        }

        return out
    }

    /** Row ids matching the prefix, best first. Touches only the (key, weight) index. */
    private fun prefixScan(q: String): LongArray =
        db.rawQuery("SELECT rowid FROM search_key WHERE key > ?1 AND key < ?1 || char(1114111) ORDER BY weight LIMIT 200", arrayOf(q)).use { c ->
            LongArray(c.count) { c.moveToPosition(it); c.getLong(0) }
        }

    /** Appends rows [from, to) of [ids] to [out], keeping their order and skipping entries already listed. */
    private fun readRows(ids: LongArray, from: Int, to: Int, out: MutableList<Hit>, seen: MutableSet<Long>, limit: Int) {
        val slots = arrayOfNulls<Hit>(to - from)
        val order = HashMap<Long, Int>((to - from) * 2)
        val sql = StringBuilder(HIT_SELECT).append(" WHERE s.rowid IN (")
        for (i in from until to) {
            order[ids[i]] = i - from
            if (i > from) sql.append(',')
            sql.append(ids[i])
        }
        sql.append(')')
        db.rawQuery(sql.toString(), null).use { c ->
            while (c.moveToNext()) {
                val slot = order[c.getLong(0)] ?: continue
                slots[slot] = readHit(c)
            }
        }
        for (h in slots) {
            if (h == null) continue
            if (out.size >= limit) return
            if (seen.add(h.entryId)) out.add(h)
        }
    }

    private fun prefixTop(q: String): LongArray? {
        if (q.length > MAX_HOT_PREFIX) return null
        db.rawQuery("SELECT rows FROM prefix_top WHERE prefix = ?", arrayOf(q)).use { c ->
            if (!c.moveToFirst()) return null
            val buf = ByteBuffer.wrap(c.getBlob(0)).order(ByteOrder.LITTLE_ENDIAN)
            return LongArray(buf.remaining() / 4) { buf.getInt().toLong() and 0xFFFFFFFFL }
        }
    }

    private fun addHit(c: Cursor, out: MutableList<Hit>, seen: MutableSet<Long>, exact: Boolean) {
        if (seen.add(c.getLong(1))) out.add(readHit(c, exact))
    }

    private fun readHit(c: Cursor, exact: Boolean = false): Hit {
        val lemma = c.getString(5)
        val form = if (c.getInt(2) == Kind.LEMMA || c.isNull(3)) null else c.getString(3).takeIf { it != lemma }
        return Hit(
            entryId = c.getLong(1),
            lang = Lang.of(c.getString(4)),
            lemma = lemma,
            pos = c.getString(6),
            gender = Gender.of(if (c.isNull(7)) null else c.getString(7)),
            summary = c.getString(8),
            form = form,
            exact = exact,
        )
    }

    fun entry(id: Long): Entry? {
        val senses = ArrayList<Sense>()
        db.rawQuery("SELECT label, translations FROM sense WHERE entry_id = ? ORDER BY ord", arrayOf(id.toString())).use { c ->
            while (c.moveToNext()) {
                senses.add(Sense(if (c.isNull(0)) null else c.getString(0).ifEmpty { null }, parseTranslations(c.getString(1))))
            }
        }
        db.rawQuery("SELECT lang, lemma, pos, gender, plural, genitive, data, summary FROM entry WHERE id = ?", arrayOf(id.toString())).use { c ->
            if (!c.moveToFirst()) return null
            val gender = Gender.of(if (c.isNull(3)) null else c.getString(3))
            val d = if (c.isNull(6)) JSONObject() else JSONObject(c.getString(6))
            val verb = d.optJSONObject("verb")?.let {
                VerbParts(it.str("pres3"), it.str("pret"), it.str("pp"), it.str("aux"), it.str("sep"), it.optBoolean("refl", false))
            }
            val conj = d.optJSONObject("conj")?.let {
                Conjugation(
                    it.optJSONArray("pres").strings(), it.optJSONArray("pret").strings(),
                    it.optJSONArray("k1").strings(), it.optJSONArray("k2").strings(), it.optJSONArray("imp").strings(),
                )
            }
            val decl = d.optJSONObject("decl")?.let { Declension(it.optJSONArray("sg").strings(), it.optJSONArray("pl").strings()) }
            val everb = d.optJSONObject("everb")?.let { EnglishVerb(it.str("s3"), it.str("past"), it.str("pp"), it.str("ing")) }
            val examples = ArrayList<Example>()
            d.optJSONArray("ex")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.getJSONArray(i)
                    examples.add(Example(e.getString(0), if (e.length() > 1 && !e.isNull(1)) e.getString(1).ifEmpty { null } else null))
                }
            }
            val genders = d.optJSONArray("genders").strings().mapNotNull { Gender.of(it) }
            return Entry(
                id = id,
                lang = Lang.of(c.getString(0)),
                lemma = c.getString(1),
                pos = c.getString(2),
                gender = gender,
                genders = if (genders.isEmpty()) listOfNotNull(gender) else genders,
                plural = if (c.isNull(4)) null else c.getString(4).ifEmpty { null },
                genitive = if (c.isNull(5)) null else c.getString(5).ifEmpty { null },
                summary = c.getString(7),
                senses = senses,
                verb = verb, conj = conj, decl = decl,
                comp = d.optJSONArray("comp").strings(),
                everb = everb,
                examples = examples,
                notes = d.optJSONArray("notes").strings(),
            )
        }
    }

    /** Finds the entry a stored recent/favourite refers to; ids are not stable across dictionary builds. */
    fun resolve(lang: Lang, lemma: String, pos: String, gender: Gender?): Long {
        var fallback = 0L
        db.rawQuery(
            "SELECT e.id, e.pos, e.gender FROM search_key s JOIN entry e ON e.id = s.entry_id " +
                "WHERE s.key = ? AND s.kind != 1 AND e.lemma = ? AND e.lang = ? ORDER BY s.weight",
            arrayOf(Normalizer.normalize(lemma), lemma, lang.code),
        ).use { c ->
            while (c.moveToNext()) {
                val g = if (c.isNull(2)) null else c.getString(2)
                if (c.getString(1) == pos && g == gender?.code) return c.getLong(0)
                if (fallback == 0L) fallback = c.getLong(0)
            }
        }
        return fallback
    }

    fun meta(key: String): String? =
        db.rawQuery("SELECT value FROM meta WHERE key = ?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    /** Touches the pages every query needs (schema, index root, entry root) so the first keystroke is warm. */
    fun warmUp() {
        search("e")
        search("sch")
    }

    override fun close() = db.close()

    companion object {
        const val LIMIT = 50
        private const val MAX_HOT_PREFIX = 24
        private const val BATCH_SLACK = 14
        private const val HIT_SELECT =
            "SELECT s.rowid, s.entry_id, s.kind, s.form, e.lang, e.lemma, e.pos, e.gender, e.summary " +
                "FROM search_key s JOIN entry e ON e.id = s.entry_id"
    }
}
