"""Writes review.html: the short part of speech under the word, at three levels of emphasis.

Every row comes from the real dict.db. Run: python3 design/mock/pos/build.py
"""
import sys
from pathlib import Path

here = Path(__file__).parent
sys.path.insert(0, str(here.parent / "joined"))
import build as base  # noqa: E402

LABEL = {"adj": "adjective", "adv": "adverb", "prep": "preposition", "conj": "conjunction", "pron": "pronoun", "det": "determiner",
         "num": "numeral", "intj": "interjection", "abbr": "abbreviation", "other": ""}
SHORT = {"adj": "adj", "adv": "adv", "prep": "prep", "conj": "conj", "pron": "pron", "det": "det", "num": "num", "intj": "interj", "abbr": "abbr",
         "particle": "part"}


def has_article(h):
    return h["lang"] == "de" and h["pos"] == "noun" and h["gender"]


def facts(e):
    v = e["data"].get("verb") if e["lang"] == "de" else None
    if v:
        aux = {"sein": "ist ", "haben": "hat ", "haben/sein": "hat/ist "}.get(v.get("aux"), "")
        return " · ".join(base.esc(x) for x in (v.get("pres3"), v.get("pret"), v.get("pp") and aux + v["pp"]) if x)
    return base.facts(e)


def row(e, best, style):
    """The label is always the first thing on the line under the word. The top result adds its grammar after it."""
    if style == "now":
        out = base.single(e, best)
        return out.replace(base.facts(e), facts(e)) if best else out
    full = LABEL.get(e["pos"], e["pos"])
    name = full if style == "full" else "" if has_article(e) else SHORT.get(e["pos"], full)
    line = facts(e) if best else ""
    if line == full or line.startswith(full + " · "):    # facts() starts with the type when it has no forms, and for English nouns
        line = line[len(full):].removeprefix(" · ")
    tag = f'<span class="t">{name}{" · " if line else ""}</span>' if name else ""
    line = tag + line or "&nbsp;"   # an empty line keeps the words at one height
    out = base.single(e, True)
    a, b = out.index('<div class="l2">') + 16, out.index("</div></div>")
    out = out[:a] + line + out[b:]
    return out if best else out.replace(" best", " typed", 1)


def panel(q, hits, title, n, style, look=""):
    rows = "".join(reversed([row(e, i == 0 and e["exact"], style) for i, e in enumerate(hits[:n])]))
    return base.panel(q, [], title, 0).replace('<div class="list"></div>', f'<div class="list {look}">{rows}</div>')


def case(q, title, note, n):
    hits = base.search(q)
    return (f'<article><header><h2>{title}</h2><p>{note}</p></header><div class="three">'
            f'{panel(q, hits, "As before: 14, medium", n, "short")}{panel(q, hits, "14, regular", n, "short", "regular")}'
            f'{panel(q, hits, "12, regular", n, "short", "small")}</div></article>')


CASES = [
    case("arm", "arm", "Before, the label is heavier than the translation next to it. In the top result only the type gets quieter. The grammar after it stays as it is.", 7),
    case("hand", "hand", "The most labels on one side. At 12 the words separate more clearly from the line under them.", 8),
    case("normal", "normal", "The label still has to tell adj, adv and interj apart.", 7),
    case("ging", "ging", "Matched forms, such as ging, keep their size, so the label is now the quietest text on the row.", 6),
]

CSS = base.CSS + """
main { max-width: 1332px; } h2 { font: var(--type-body); font-weight: 700; margin: 0; }
.three { display: grid; grid-template-columns: repeat(3, 412px); gap: 16px 48px; margin-top: 12px; align-items: end; }
/* Same 52dp row: body 24 + label 20 leaves 8. The label is under the word, the translations stay on the first line. */
.row.typed .c { flex: 1; min-width: 0; } .row.typed > .edge { height: 36px; }
.row.typed .l1 { display: flex; align-items: baseline; gap: var(--space-s3); } .row.typed .hw { align-items: baseline; }
.row.typed .l2 { font: var(--type-label); line-height: 18px; color: var(--color-text-tertiary); }
.row.typed.en .l2 { text-align: right; }
.regular .l2 .t, .small .l2 .t { font-weight: 400; color: var(--color-text-tertiary); }
/* 12 is the size of the micro style, without its bold and its capitals. */
.small .l2 .t { font-size: 12px; } .small .row.typed .l2 { line-height: 16px; }
@media (max-width: 1396px) { .three { grid-template-columns: 412px; } }
"""

if __name__ == "__main__":
    (here / "review.html").write_text(f"""<!doctype html><html lang="en"><meta charset="utf-8"><title>dctnry · Part of speech</title>
<meta name="viewport" content="width=device-width"><link rel="stylesheet" href="../../final/final.css"><style>{CSS}</style>
<body><main><h1>A quieter type label</h1>
<p class="intro">Every row is from the real dictionary. The grey is the same in all three versions, because it is already the lightest that passes the contrast rule in light mode. Only weight and size change. The translations are 17, regular.</p>
{"".join(CASES)}</main></body></html>
""", encoding="utf-8")
