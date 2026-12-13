package app.wortlaut.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** A saved word. Identity is (lang, lemma, pos, gender) because entry ids change between dictionary builds. */
class Saved(val lang: Lang, val lemma: String, val pos: String, val gender: Gender?, val summary: String) {
    val key: String get() = "${lang.code}:$lemma:$pos:${gender?.code.orEmpty()}"
}

/** Recents and favourites: a tiny SQLite file of its own, also read by the widget. */
class UserStore(context: Context) : SQLiteOpenHelper(context, "user.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        for (t in arrayOf(RECENT, FAVOURITE)) {
            db.execSQL(
                "CREATE TABLE $t(lang TEXT NOT NULL, lemma TEXT NOT NULL, pos TEXT NOT NULL, gender TEXT NOT NULL, " +
                    "summary TEXT NOT NULL, ts INTEGER NOT NULL, PRIMARY KEY(lang, lemma, pos, gender)) WITHOUT ROWID",
            )
            db.execSQL("CREATE INDEX ${t}_ts ON $t(ts)")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun recents(limit: Int = MAX_RECENTS): List<Saved> = list(RECENT, limit)
    fun favourites(): List<Saved> = list(FAVOURITE, 500)

    fun addRecent(s: Saved, now: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        put(db, RECENT, s, now)
        db.execSQL("DELETE FROM $RECENT WHERE ts < (SELECT ts FROM $RECENT ORDER BY ts DESC LIMIT 1 OFFSET ${MAX_RECENTS - 1})")
    }

    fun removeRecent(s: Saved) = delete(RECENT, s)

    fun isFavourite(s: Saved): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM $FAVOURITE WHERE $WHERE", args(s)).use { it.moveToFirst() }

    fun setFavourite(s: Saved, on: Boolean, now: Long = System.currentTimeMillis()) {
        if (on) put(writableDatabase, FAVOURITE, s, now) else delete(FAVOURITE, s)
    }

    private fun put(db: SQLiteDatabase, table: String, s: Saved, now: Long) {
        db.execSQL(
            "INSERT OR REPLACE INTO $table(lang, lemma, pos, gender, summary, ts) VALUES(?,?,?,?,?,?)",
            arrayOf<Any>(s.lang.code, s.lemma, s.pos, s.gender?.code.orEmpty(), s.summary, now),
        )
    }

    private fun delete(table: String, s: Saved) {
        writableDatabase.execSQL("DELETE FROM $table WHERE $WHERE", args(s))
    }

    private fun args(s: Saved) = arrayOf(s.lang.code, s.lemma, s.pos, s.gender?.code.orEmpty())

    private fun list(table: String, limit: Int): List<Saved> {
        val out = ArrayList<Saved>()
        readableDatabase.rawQuery("SELECT lang, lemma, pos, gender, summary FROM $table ORDER BY ts DESC LIMIT $limit", null).use { c ->
            while (c.moveToNext()) {
                out.add(Saved(Lang.of(c.getString(0)), c.getString(1), c.getString(2), Gender.of(c.getString(3)), c.getString(4)))
            }
        }
        return out
    }

    companion object {
        const val MAX_RECENTS = 30
        private const val RECENT = "recent"
        private const val FAVOURITE = "favourite"
        private const val WHERE = "lang = ? AND lemma = ? AND pos = ? AND gender = ?"
    }
}
