"""Writes review.html: search results now, and with linked German/English entries joined.

Every row comes from the real dict.db. Run: python3 design/mock/joined/build.py
"""
import html
import json
import sqlite3
from pathlib import Path

here = Path(__file__).parent
root = here.parents[2]
db = sqlite3.connect(f"file:{root}/data/src/main/assets/dict.db?mode=ro&immutable=1", uri=True)
esc = html.escape
ART = {"m": "der", "f": "die", "n": "das", "pl": "die"}
POS = {"adj": "adjective", "adv": "adverb", "intj": "interjection"}


def entry(i, form=None, exact=False):
    r = db.execute("SELECT lang,lemma,pos,gender,plural,genitive,summary,data FROM entry WHERE id=?", (i,)).fetchone()
    e = dict(zip(("lang", "lemma", "pos", "gender", "plural", "genitive", "summary"), r))
    links = [t[1] for (ts,) in db.execute("SELECT translations FROM sense WHERE entry_id=? ORDER BY ord", (i,)) for t in json.loads(ts)]
    e.update(id=i, form=form if form != e["lemma"] else None, exact=exact, links=links, data=json.loads(r[7] or "{}"))
    return e


def search(q, limit=50):
    rows = db.execute("SELECT entry_id,kind,form,1 FROM search_key WHERE key=? ORDER BY weight LIMIT 50", (q,)).fetchall()
    rows += db.execute("SELECT entry_id,kind,form,0 FROM search_key WHERE key>?1 AND key<?1||char(1114111) ORDER BY weight LIMIT 200", (q,)).fetchall()
    seen = {}
    for i, kind, form, exact in rows:
        if i not in seen and len(seen) < limit:
            seen[i] = entry(i, form if kind == 1 else None, bool(exact))
    return list(seen.values())


def linked(a, b, loose):
    if a["lang"] == b["lang"]:
        return False
    if loose:
        return b["id"] in a["links"] and a["id"] in b["links"]
    return bool(a["links"] and b["links"]) and a["links"][0] == b["id"] and b["links"][0] == a["id"]


def join(hits, loose=False):
    out, used = [], set()
    for i, a in enumerate(hits):
        if a["id"] in used:
            continue
        b = next((b for b in hits[i + 1:] if b["id"] not in used and linked(a, b, loose)), None)
        if b:
            used.add(b["id"])
        out.append((a, b) if b is None or a["lang"] == "de" else (b, a))
    return out


def via(e):
    return f'<span class="via">{esc(e["form"])}<span class="ms">arrow_forward</span></span>' if e["form"] else ""


def hw(e):
    art = f'<span class="art">{ART[e["gender"]]}</span>' if e["lang"] == "de" and e["pos"] == "noun" and e["gender"] else ""
    return f'<span class="hw">{via(e)}{art}<span class="w">{esc(e["lemma"])}</span></span>'


def g(e):
    return f' g-{e["gender"]}' if e["lang"] == "de" and e["pos"] == "noun" and e["gender"] else ""


def facts(e):
    if e["lang"] == "en":
        return f'noun · {esc(e["plural"])}' if e["plural"] else {"verb": "verb"}.get(e["pos"], POS.get(e["pos"], e["pos"]))
    p = []
    if e["pos"] == "noun":
        if e["plural"]:
            p.append(f'<span class="art g-pl">die</span> {esc(e["plural"])}')
        if e["genitive"]:
            p.append(f'{"der" if e["gender"] in ("f", "pl") else "des"} {esc(e["genitive"])}')
    p += [esc(x) for x in e["data"].get("comp", [])]
    return " · ".join(p) or POS.get(e["pos"], e["pos"])


def single(e, best):
    de = e["lang"] == "de"
    tr, edge, slot = f'<span class="tr">{esc(e["summary"])}</span>', '<span class="edge"></span>', '<span class="slot"></span>'
    body = hw(e) + tr if de else tr + hw(e)
    if best:
        body = f'<div class="c"><div class="l1">{body}</div><div class="l2">{facts(e)}</div></div>'
    return f'<div class="row {e["lang"]}{" best" if best else ""}{g(e)}">{edge + body + slot if de else slot + body + edge}</div>'


def extras(e, partner):
    """Translations in the row of `e` that are not the partner itself."""
    bare = lambda t: t.lower().removeprefix("to ")
    return ", ".join(t for t in e["summary"].split(", ") if bare(t) != bare(partner["lemma"]))


def joined(d, e, best, compact):
    left, right = extras(e, d), extras(d, e)
    more = f'<div class="more"><span>{esc(left)}</span><span>{esc(right)}</span></div>' if (left or right) and not compact else ""
    f = f'<div class="l2">{facts(d)}</div>' if best else ""
    return (f'<div class="row join{" best" if best else ""}{g(d)}"><span class="edge"></span><div class="c"><div class="l1">{hw(d)}{hw(e)}</div>'
            f'{more}{f}</div><span class="edge en-edge"></span></div>')


def panel(q, pairs, title, n, compact=False):
    rows = []
    for i, (a, b) in enumerate(pairs[:n]):
        best = i == 0 and (a["exact"] or bool(b and b["exact"]))
        rows.append(joined(a, b, best, compact) if b else single(a, best))
    return (f'<figure><figcaption>{title}</figcaption><div class="phone"><div class="list">{"".join(reversed(rows))}</div>'
            f'<div class="dock"><div class="field"><span class="ms">search</span><span class="q">{esc(q)}<span class="caret"></span></span>'
            f'<span class="ib ms">close</span></div><span class="ib ms">menu_book</span></div></div></figure>')


def case(q, title, note, n=6, loose=False, compact=False):
    hits = search(q)
    right = join(hits, loose)
    kept = right[:n]
    now = max(n, 1 + max(i for i, h in enumerate(hits) if any(h in (x for x in p if x) for p in kept[:max(1, n - 1)]) and i < n + 2))
    label = "With a looser rule" if loose else "Joined, one line" if compact else "Joined"
    return (f'<article><header><h3>{title}</h3><p>{note}</p></header><div class="two">{panel(q, [(h, None) for h in hits], "Now", now)}'
            f'{panel(q, right, label, n, compact)}</div></article>')


GROUPS = [
    ("Good cases", [
        case("hand", "hand: the large top result", "Two rows become one. The meanings that had no room in the top line move to the second line. The third line has the German grammar. The verb keeps its own row."),
        case("finger", "finger: nothing extra on one side", "The English entry has more meanings, the German one has none. The right half of the second line stays empty."),
        case("arm", "arm: joins in the middle of the list", "arm (poor) is the top result and stays alone. der Arm and arm join further up, at the position of the better one.", 5),
    ]),
    ("Correct joins, with one problem to look at", [
        case("bank", "bank: one joins, one does not, and the second line can mislead", "die Bank (money) joins bank. die Bank (bench) keeps its own row. The second line has a problem: Ufer and Damm are other meanings of English bank, but under die Bank they read like meanings of die Bank."),
    ]),
    ("Correctly left apart", [
        case("gift", "gift: same spelling, different meaning", "das Gift is poison. Neither word is the first translation of the other, so nothing joins."),
    ]),
    ("Bad cases", [
        case("cousin", "cousin: a good pair that is missed", "The first translation of der Cousin is male cousin, so the strict rule does not join them. The list looks as it does now.", 4),
        case("normal", "normal: another missed pair", "The first translation of German normal is ordinary. The two stay on two rows next to each other.", 5),
        case("band", "band: missed because of the data", "die Band (music) should join band. Its only translation in the dictionary is the text modern music band, which links to nothing.", 5),
        case("han", "han: matched forms on both sides", "The dictionary lists han as a form of both haben and have, so the joined row shows the form twice. It is the most crowded row.", 5),
        case("internationa", "internationa: two almost equal rows", "The adjective and the adverb each join their own partner. Nothing on the row says which is which.", 5),
        case("butter", "butter: a data error gets more visible", "The dictionary lists der first and die second for Butter. Standard German is die. The joined top result makes the wrong article more prominent.", 5),
    ]),
    ("A looser rule, and a shorter layout", [
        case("gift", "gift with a looser rule", "Here any link in both directions is enough to join. das Gift and gift are then shown as the same word. The second line makes it worse: Geschenk is under das Gift and poison is under gift.", loose=True),
        case("hand", "hand on one line", "Nothing misleading, but Zeiger, Blatt and handwriting are gone until you open the entry.", compact=True),
    ]),
]

CSS = """
html, body { width: auto; height: auto; overflow: visible; }
body { padding: 48px 32px 96px; } main { max-width: 900px; margin: 0 auto; }
h1 { font: var(--type-display); } h2 { font: var(--type-title); margin: 72px 0 0; } h3 { font: var(--type-body); font-weight: 700; }
.intro, header p { max-width: 68ch; color: var(--color-text-secondary); margin-top: 4px; } .intro { margin-top: 12px; }
article { margin-top: 36px; } .two { display: grid; grid-template-columns: 412px 412px; gap: 16px 48px; margin-top: 12px; align-items: end; }
figcaption { font: var(--type-label); color: var(--color-text-secondary); padding-bottom: 8px; }
.phone { width: 412px; border: 1px solid var(--color-line); border-radius: var(--radius-md); overflow: hidden; padding-top: 12px; }
.row .w { overflow: hidden; text-overflow: ellipsis; } .row .hw .via { flex: none; }
/* The joined row: German headword left, English headword right, an edge on each side because both are headwords. */
.row.join { min-height: 64px; } .row.join > .edge { height: 40px; } .row.join > .en-edge { background: var(--color-edge); }
.row.join .c { flex: 1; min-width: 0; }
.row.join .l1 { display: flex; justify-content: space-between; align-items: baseline; gap: var(--space-s3); }
.row.join .hw { flex: 0 1 auto; min-width: 0; max-width: none; }
.row.join .more { display: flex; justify-content: space-between; gap: var(--space-s4); font: var(--type-label); color: var(--color-text-secondary); }
.row.join .more span { min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; } .row.join .more span + span { text-align: right; }
.row.join.best { min-height: 92px; } .row.join.best > .edge { height: 68px; }
@media (max-width: 960px) { .two { grid-template-columns: 412px; } }
"""

if __name__ == "__main__":
    body = "".join(f"<section><h2>{t}</h2>{''.join(cs)}</section>" for t, cs in GROUPS)
    (here / "review.html").write_text(f"""<!doctype html><html lang="en"><meta charset="utf-8"><title>dctnry · Joined results</title>
<meta name="viewport" content="width=device-width"><link rel="stylesheet" href="../../final/final.css"><style>{CSS}</style>
<body><main><h1>Joined results</h1>
<p class="intro">Every row is from the real dictionary. Two entries join when each is the first translation of the other and both are in the results. The best match is at the bottom, next to the search box. In a joined row the left half opens the German entry and the right half opens the English one.</p>
{body}</main></body></html>
""", encoding="utf-8")
