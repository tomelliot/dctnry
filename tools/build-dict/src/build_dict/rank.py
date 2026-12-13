"""Reference implementation of the runtime ranking (docs/CONTRACTS.md section 2).

The Kotlin search in :data must return exactly what `search` returns here; the golden
query tests run against this function.
"""

from __future__ import annotations

import sqlite3
import struct
from pathlib import Path

from .normalize import normalize
from .sources import ASSET_DB, OUT

COLS = "rowid, key, weight, entry_id, kind, form"


def open_db(path: Path | None = None) -> sqlite3.Connection:
    path = path or (ASSET_DB if ASSET_DB.exists() else OUT / "dict.db")
    con = sqlite3.connect(f"file:{path}?mode=ro&immutable=1", uri=True)
    return con


def search(con: sqlite3.Connection, text: str, limit: int = 50) -> list[tuple]:
    """-> [(rowid, key, weight, entry_id, kind, form)], best first, one row per entry."""
    q = normalize(text)
    if not q:
        return []
    rows = con.execute(f"SELECT {COLS} FROM search_key WHERE key = ? ORDER BY weight LIMIT 50", (q,)).fetchall()
    hot = con.execute("SELECT rows FROM prefix_top WHERE prefix = ?", (q,)).fetchone()
    if hot is not None:
        ids = struct.unpack(f"<{len(hot[0]) // 4}I", hot[0])
        by_id = {r[0]: r for r in con.execute(
            f"SELECT {COLS} FROM search_key WHERE rowid IN ({','.join('?' * len(ids))})", ids)}
        rows += [by_id[i] for i in ids]
    else:
        rows += con.execute(
            f"SELECT {COLS} FROM search_key WHERE key > ?1 AND key < ?1 || char(1114111) "
            f"ORDER BY weight LIMIT 200", (q,)).fetchall()
    out, seen = [], set()
    for r in rows:
        if r[3] not in seen:
            seen.add(r[3])
            out.append(r)
            if len(out) == limit:
                break
    return out


def ident(con: sqlite3.Connection, entry_id: int) -> str:
    lang, lemma, pos = con.execute("SELECT lang, lemma, pos FROM entry WHERE id = ?", (entry_id,)).fetchone()
    return f"{lang}:{lemma}:{pos}"


def describe(con: sqlite3.Connection, row: tuple) -> str:
    e = con.execute("SELECT lang, lemma, pos, gender, plural, freq, summary FROM entry WHERE id = ?",
                    (row[3],)).fetchone()
    via = f"  [{'lemma form phrase'.split()[row[4]]}{' ' + row[5] if row[5] else ''}]"
    g = f" {e[3]}" if e[3] else ""
    pl = f" (pl {e[4]})" if e[4] else ""
    return f"{e[0]}:{e[1]}:{e[2]}{g}{pl} #{e[5]} -> {e[6]}{via}"
