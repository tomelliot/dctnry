"""Invariants of the built database (docs/CONTRACTS.md section 2)."""

import json
import struct

from build_dict.normalize import keys_for, normalize
from build_dict.rank import search


def one(con, sql, *args):
    return con.execute(sql, args).fetchone()[0]


def test_tables_and_index(con):
    names = {r[0] for r in con.execute("SELECT name FROM sqlite_master")}
    assert {"entry", "sense", "search_key", "search_key_idx", "prefix_top", "meta"} <= names
    assert one(con, "PRAGMA page_size") == 4096
    assert one(con, "PRAGMA integrity_check") == "ok"


def test_freq_is_a_unique_total_order(con):
    n = one(con, "SELECT count(*) FROM entry")
    assert one(con, "SELECT count(DISTINCT freq) FROM entry") == n
    assert one(con, "SELECT min(freq) FROM entry") == 1
    assert one(con, "SELECT max(freq) FROM entry") == n < 10_000_000


def test_entry_columns(con):
    assert one(con, "SELECT count(*) FROM entry WHERE lang NOT IN ('de','en')") == 0
    pos = "noun verb adj adv prep conj pron det num intj particle phrase name abbr affix other".split()
    assert {r[0] for r in con.execute("SELECT DISTINCT pos FROM entry")} <= set(pos)
    assert {r[0] for r in con.execute("SELECT DISTINCT gender FROM entry")} <= {None, "m", "f", "n", "pl"}
    assert one(con, "SELECT count(*) FROM entry WHERE lang = 'en' AND gender IS NOT NULL") == 0
    assert one(con, "SELECT count(*) FROM entry WHERE summary = '' OR lemma = ''") == 0
    assert one(con, "SELECT count(*) FROM entry WHERE data IS NOT NULL AND NOT json_valid(data)") == 0


def test_every_entry_has_a_translation(con):
    assert one(con, "SELECT count(*) FROM entry e WHERE NOT EXISTS "
                    "(SELECT 1 FROM sense s WHERE s.entry_id = e.id)") == 0
    assert one(con, "SELECT count(*) FROM sense WHERE translations = '[]' OR NOT json_valid(translations)") == 0


def test_sense_translations_shape_and_targets(con):
    langs = dict(con.execute("SELECT id, lang FROM entry"))
    checked = 0
    for entry_id, ord_, tr in con.execute(
            "SELECT entry_id, ord, translations FROM sense WHERE entry_id % 97 = 0"):
        items = json.loads(tr)
        texts = [t[0] for t in items]
        assert len(texts) == len(set(texts)), "translations de-duplicated within a sense"
        for text, target, gender in items:
            assert isinstance(text, str) and text and len(text) <= 100
            assert gender in ("", "m", "f", "n", "pl")
            if target:
                assert langs[target] != langs[entry_id], "targets point at the other language"
            if langs[entry_id] == "de":
                assert gender == ""
        checked += 1
    assert checked > 1000
    # ord is dense from 0
    assert one(con, "SELECT count(*) FROM (SELECT entry_id, max(ord) m, count(*) c FROM sense "
                    "GROUP BY entry_id HAVING m != c - 1)") == 0


def test_no_markup_in_translations(con):
    import re
    bad = re.compile(r"[\[\]{}<>|]|''")
    for label, tr in con.execute("SELECT label, translations FROM sense WHERE entry_id % 7 = 0"):
        for text, _target, _gender in json.loads(tr):
            assert not bad.search(text), text
        assert label is None or (label and len(label) <= 130)


def test_search_key_weights_and_kinds(con):
    assert one(con, "SELECT count(*) FROM search_key WHERE weight != "
                    "(CASE WHEN kind != 2 AND entry_id <= 20000 THEN kind ELSE 2 END) * 10000000 + "
                    "(SELECT freq FROM entry WHERE id = entry_id)") == 0
    assert {r[0] for r in con.execute("SELECT DISTINCT kind FROM search_key")} == {0, 1, 2}
    assert one(con, "SELECT count(*) FROM search_key WHERE kind = 1 AND form IS NULL") == 0
    assert one(con, "SELECT count(*) FROM search_key WHERE kind != 1 AND form IS NOT NULL") == 0
    assert one(con, "SELECT count(*) FROM search_key WHERE key = '' OR key GLOB '*[^a-z0-9]*'") == 0


def test_keys_are_normalised_lemmas_and_forms(con):
    for rowid, key, kind, form, lemma in con.execute(
            "SELECT k.rowid, key, kind, form, lemma FROM search_key k JOIN entry e ON e.id = entry_id "
            "WHERE k.rowid % 211 = 0"):
        assert key in keys_for(form if kind == 1 else lemma), (key, kind, form, lemma)
        assert (kind == 2) == (kind != 1 and len(lemma.split()) > 1)


def test_every_entry_is_reachable_by_its_lemma(con):
    for entry_id, lemma in con.execute("SELECT id, lemma FROM entry WHERE id % 503 = 0"):
        k = normalize(lemma)
        if k:
            assert one(con, "SELECT count(*) FROM search_key WHERE key = ? AND entry_id = ? AND kind != 1",
                       k, entry_id) == 1


def test_prefix_top_covers_exactly_the_hot_prefixes(con):
    """prefix_top exists for every prefix with more than 256 rows, and for no other."""
    counts: dict[str, int] = {}
    for (key,) in con.execute("SELECT key FROM search_key"):
        for i in range(1, min(len(key), 4) + 1):       # exhaustive up to length 4
            p = key[:i]
            counts[p] = counts.get(p, 0) + 1
    hot = {p for p, n in counts.items() if n > 256}
    stored = {r[0] for r in con.execute("SELECT prefix FROM prefix_top WHERE length(prefix) <= 4")}
    assert stored == hot
    # longer prefixes: sample and check against a direct count
    for (p,) in con.execute("SELECT prefix FROM prefix_top WHERE length(prefix) > 4 ORDER BY prefix").fetchall()[::5]:
        assert one(con, "SELECT count(*) FROM search_key WHERE key >= ?1 AND key < ?1 || char(1114111)", p) > 256
    # and no cold prefix of a stored one is missing its parent
    for (p,) in con.execute("SELECT prefix FROM prefix_top WHERE length(prefix) > 1"):
        assert one(con, "SELECT count(*) FROM prefix_top WHERE prefix = ?", p[:-1]) == 1


def test_prefix_top_blobs_match_a_full_sort(con):
    for (p, blob) in con.execute("SELECT prefix, rows FROM prefix_top WHERE length(prefix) BETWEEN 2 AND 6 "
                                 "ORDER BY prefix").fetchall()[::37]:
        ids = struct.unpack(f"<{len(blob) // 4}I", blob)
        assert 0 < len(ids) <= 50
        rows = con.execute("SELECT rowid, entry_id FROM search_key WHERE key >= ?1 AND key < ?1 || char(1114111) "
                           "ORDER BY weight, rowid", (p,)).fetchall()
        seen, want = set(), []
        for rowid, entry_id in rows:
            if entry_id not in seen:
                seen.add(entry_id)
                want.append(rowid)
                if len(want) == 50:
                    break
        assert list(ids) == want, p


def test_hot_and_cold_paths_agree(con):
    """A hot prefix answered from prefix_top equals the answer a range scan would give."""
    from build_dict.rank import COLS
    for q in ("s", "ha", "sch", "gehe", "unter"):
        fast = [r[3] for r in search(con, q)]
        rows = con.execute(f"SELECT {COLS} FROM search_key WHERE key = ? ORDER BY weight LIMIT 50", (q,)).fetchall()
        rows += con.execute(f"SELECT {COLS} FROM search_key WHERE key > ?1 AND key < ?1 || char(1114111) "
                            f"ORDER BY weight, rowid", (q,)).fetchall()
        slow, seen = [], set()
        for r in rows:
            if r[3] not in seen:
                seen.add(r[3])
                slow.append(r[3])
        assert sorted(fast) == sorted(slow[:50]) or set(fast) == set(slow[:50]), q


def test_meta(con):
    meta = dict(con.execute("SELECT key, value FROM meta"))
    assert meta["schema_version"] == "1"
    assert len(meta["build_id"]) == 16
    assert meta["build_date"][:2] == "20"
    sources = json.loads(meta["sources"])
    assert len(sources) >= 5 and all({"name", "url", "version", "license"} <= s.keys() for s in sources)
    assert "GNU GENERAL PUBLIC LICENSE" in meta["license_gpl"]
    assert "Attribution-ShareAlike 4.0" in meta["license_cc_by_sa"]
    assert json.loads(meta["stats"])["entries"] == one(con, "SELECT count(*) FROM entry")


def test_short_prefixes_hold_the_reference_answer(con):
    """Every 1-3 character prefix is present, and its stored hits are what the ranking returns."""
    want = {k[:n] for (k,) in con.execute("SELECT DISTINCT substr(key, 1, 3) FROM search_key") for n in (1, 2, 3)}
    stored = dict(con.execute("SELECT prefix, hits FROM short_prefix"))
    assert set(stored) == want
    for p, hits in stored.items():
        lines = [line.split("\t") for line in hits.split("\n")]
        assert [int(f[0]) for f in lines] == [r[3] for r in search(con, p)], p
        assert all(len(f) == 8 for f in lines), p
