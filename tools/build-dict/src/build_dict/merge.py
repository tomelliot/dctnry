"""Merge + emit stage: staged JSONL -> dict.db (schema: docs/CONTRACTS.md section 2).

Everything here is deterministic: inputs are read in file order, every collection that
reaches the database is explicitly sorted, and nothing depends on wall-clock time,
hash randomisation or dict/set iteration order of unsorted data.
"""

from __future__ import annotations

import bisect
import hashlib
import heapq
import math
import json
import re
import shutil
import sqlite3
import struct
import sys
import time
from collections import defaultdict
from pathlib import Path

import orjson

from . import PIPELINE_VERSION, SCHEMA_VERSION
from .normalize import ARTICLES, keys_for, normalize
from .sources import ASSET_DB, CACHE, LICENSES, OUT, SOURCES, STAGE, sha256_file, verified_lock

COMMON_RANK = 20_000       # entries ranked better than this are "common" (weight bands 0/1)
HOT_PREFIX_ROWS = 256      # prefix_top exists for every prefix with more rows than this
PREFIX_TOP_N = 50
MAX_SENSES = 12
MAX_TRANSLATIONS = 6
POS_ORDER = {p: i for i, p in enumerate(
    "verb noun adj adv pron det prep conj num particle intj phrase name abbr affix other".split())}
WEAK_TAGS = {"archaic", "obsolete", "dated", "rare", "historical", "uncommon"}
USAGE_TAGS = [
    ("colloquial", "colloquial"), ("informal", "informal"), ("formal", "formal"),
    ("figuratively", "figurative"), ("figurative", "figurative"), ("dated", "dated"),
    ("archaic", "archaic"), ("obsolete", "obsolete"), ("rare", "rare"), ("vulgar", "vulgar"),
    ("slang", "slang"), ("derogatory", "derogatory"), ("humorous", "humorous"),
    ("literary", "literary"), ("poetic", "poetic"), ("Austria", "Austria"),
    ("Switzerland", "Switzerland"), ("regional", "regional"), ("reflexive", "reflexive"),
    ("impersonal", "impersonal"), ("transitive", "transitive"), ("intransitive", "intransitive"),
]


def log(msg: str) -> None:
    print(f"[{time.strftime('%H:%M:%S')}] {msg}", flush=True)


_MARKUP = re.compile(r"[\[\]{}<>|]|''")


class Entry:
    __slots__ = ("lang", "lemma", "pos", "gender", "genders", "plural", "genitive", "data", "senses",
                 "forms", "wikt", "seen", "seq", "score", "id", "nwikt", "ex", "rev")

    def __init__(self, lang: str, lemma: str, pos: str, seq: int):
        self.lang, self.lemma, self.pos, self.seq = lang, lemma, pos, seq
        self.gender = self.plural = self.genitive = None
        self.genders: list[str] = []
        self.data: dict = {}
        self.senses: list[list] = []          # [label|None, [[text, genderHint], ...], weak]
        self.forms: dict[str, None] = {}      # ordered set of inflected-form display strings
        self.wikt = False
        self.seen: set[str] = set()           # lower-cased translation texts already present
        self.score = 0.0
        self.id = 0
        self.nwikt = 0
        self.ex: list[list] = []
        self.rev = False                      # created only from the other side's translations

    def add_sense(self, label: str | None, trans: list[tuple[str, str]], weak: bool = False,
                  dedupe_entry: bool = False) -> bool:
        """Append a sense. Translations are de-duplicated within the sense, and, for
        supplementary sources (dedupe_entry), against everything the entry already has."""
        if len(self.senses) >= MAX_SENSES:
            return False
        out, local = [], set()
        for text, g in trans:
            text = text.strip()
            k = text.lower().removeprefix("to ") if self.lang == "de" else text.lower()
            if not k or _MARKUP.search(text) or k in local or (dedupe_entry and k in self.seen):
                continue
            local.add(k)
            out.append([text, g])
            if len(out) >= MAX_TRANSLATIONS:
                break
        if not out:
            return False
        self.seen |= local
        for s in self.senses:                 # same translations as an earlier sense: fold in
            if s[1] == out and s[2] == weak:
                if label and label != s[0] and len(label) <= 30 and (s[0] is None or len(s[0]) + len(label) <= 58):
                    s[0] = f"{s[0]}; {label}" if s[0] else label
                return False
        self.senses.append([label, out, weak])
        return True

    def has_translation(self) -> bool:
        return bool(self.senses)


# ----------------------------------------------------------------------------- gloss parsing

_DESCRIPTIVE = re.compile(
    r"(?i)^(used|indicates?|expresse[sd]|denotes?|forms?|marks?|introduces?|shortening|abbreviation|"
    r"initialism|synonym|alternative|ellipsis|said|see|only used|a term|term|translated|expressing|"
    r"when|usually|often|sometimes|in combination|with|by extension)\b(?! up)")
_BRACKET = re.compile(r"\s*\[[^\]]*\]")
_SPLIT = re.compile(r"[;,]")


def _trim(s: str, n: int) -> str:
    s = s.strip()
    return s if len(s) <= n else s[: n - 1].rstrip() + "…"


def parse_gloss(gloss: str, tags: list[str], topic: str | None, pos: str):
    """English gloss of a German word -> (translations, label). No translations means the
    gloss is a description rather than an equivalent; it then becomes the label."""
    g = _BRACKET.sub("", gloss).strip().rstrip(".")
    main, parens, depth, cur = [], [], 0, []
    for ch in g:
        if ch == "(":
            depth += 1
            if depth == 1:
                cur = []
                continue
        elif ch == ")" and depth:
            depth -= 1
            if depth == 0:
                parens.append("".join(cur).strip())
                continue
        (cur if depth else main).append(ch)
    pieces = [re.sub(r"\s+", " ", p).strip() for p in _SPLIT.split("".join(main))]
    pieces = [p for p in pieces if p]
    if pos in ("noun", "verb", "adj"):              # "caretaker or janitor" -> two translations
        split = []
        for p in pieces:
            parts = p.split(" or ")
            if len(parts) == 2 and len(p.split()) <= 5 and all(parts):
                if pos == "verb" and parts[0].startswith("to ") and not parts[1].startswith("to "):
                    parts[1] = "to " + parts[1]
                split += parts
            else:
                split.append(p)
        pieces = split
    usage = []
    for tag, text in USAGE_TAGS:
        if tag in tags and text not in usage:
            usage.append(text)
    usage = usage[:2]
    if topic:
        usage.append(topic.replace("-", " "))

    def valid(p: str) -> bool:
        if len(p) > 40 or len(p.split()) > 5 or any(c in p for c in ':"“”…=|'):
            return False
        words = p.split()
        if pos == "name" and words[0].lower() in ("a", "an", "the", "any"):
            return False
        if _DESCRIPTIVE.match(p):
            return False
        # a capitalised multi-word piece on a non-noun is a sentence, not an equivalent
        if pos not in ("noun", "name") and len(words) >= 3 and p[0].isupper() and words[1].islower():
            return False
        return True

    if pieces and all(valid(p) for p in pieces):
        trans = []
        for p in pieces:
            if pos in ("noun", "name"):
                p = re.sub(r"^(?:an?|the) (?=\S)", "", p)
            if p not in trans:
                trans.append(p)
        if parens and len(parens[0]) <= 60:
            usage.append(parens[0])
        elif parens:
            usage.append(_trim(parens[0], 60))
        return trans, (", ".join(usage) or None)
    return [], _trim(re.sub(r"\s+", " ", g), 90)


def _alt_spelling(word: str, target: str) -> bool:
    """Wiktionary 'alternative form of' covers spelling variants (Strasse -> Straße, which we
    want as search keys) but also clippings and abbreviations (House -> House of Commons,
    which we do not)."""
    if " " in word or " " in target:
        return False
    a, b = normalize(word), normalize(target)
    return bool(a) and bool(b) and a[0] == b[0] and abs(len(a) - len(b)) <= 2 and len(a) >= 3


_DIALECT_LABEL = re.compile(
    r"(?i)^\W*(?:(?:mittel|nord|süd|ober|nieder|ost|west|hoch)?(?:bairisch|bayrisch|alemannisch|schwäbisch|"
    r"sächsisch|kölsch|plattdeutsch|niederdeutsch|schweizerdeutsch|berlinerisch|berlinisch|pfälzisch|"
    r"hessisch|fränkisch|ripuarisch|moselfränkisch|schlesisch|preußisch|wienerisch|tirolerisch)|"
    r"mundartlich|landschaftlich|veraltet|historisch)\b")
_LEAD_ARTICLE = {"de": re.compile(r"^(der|die|das|ein|eine) (?=\S)"),
                 "en": re.compile(r"^(the|a|an|to) (?=\S)")}
_BAD_HEADWORD = re.compile(r"…|\.\.\.|/|^-|-$|^\W|\d{3,}")


# ----------------------------------------------------------------------------- the build

class Builder:
    def __init__(self) -> None:
        self.entries: list[Entry] = []
        self.by_wp: dict[tuple, list[Entry]] = defaultdict(list)
        self.by_w: dict[tuple, list[Entry]] = defaultdict(list)
        # (lang, form string) -> [(lemma word, pos)]
        self.form_of: dict[tuple, list[tuple]] = defaultdict(list)
        self.wikt_lemmas: dict[str, set[str]] = {"de": set(), "en": set()}
        self.wikt_forms: dict[str, set[str]] = {"de": set(), "en": set()}
        self.en_lex: dict[tuple, dict] = {}     # (word, pos) -> grammar of English Wiktionary lemmas
        self.en_lex_pos: dict[str, list[str]] = defaultdict(list)
        self.freq: dict[str, dict[str, int]] = {}
        self.freq_total: dict[str, int] = {}
        self.stats: dict = defaultdict(int)
        self.phrase_index: dict[tuple, Entry] = {}
        self.back: dict[tuple, dict[str, int]] = {}
        self.descriptions: dict[int, list[str]] = {}   # entry.seq -> glosses that are definitions

    # -- helpers
    def new_entry(self, lang: str, lemma: str, pos: str) -> Entry:
        e = Entry(lang, lemma, pos, len(self.entries))
        self.entries.append(e)
        self.by_wp[(lang, lemma, pos)].append(e)
        self.by_w[(lang, lemma)].append(e)
        return e

    def count(self, lang: str, word: str) -> int:
        return self.freq[lang].get(word.lower(), 0)

    def load_freq(self) -> None:
        for lang in ("de", "en"):
            table, total = {}, 0
            with (CACHE / f"freq-{lang}_full.txt").open(encoding="utf-8") as f:
                for line in f:
                    word, _, n = line.rstrip("\n").rpartition(" ")
                    try:
                        c = int(n)
                    except ValueError:
                        continue
                    total += c
                    if c >= 2 and word and word not in table:
                        table[word] = c
            self.freq[lang], self.freq_total[lang] = table, total
            log(f"frequency list {lang}: {len(table):,} words, {total:,} tokens")

    # -- German, English Wiktionary
    def load_de_enwikt(self) -> None:
        for line in (STAGE / "de_enwikt.jsonl").open("rb"):
            r = orjson.loads(line)
            w, pos = r["w"], r["p"]
            for t in r.get("fo", ()):
                self.form_of[("de", w)].append((t, pos))
            for t in r.get("ao", ()):
                if _alt_spelling(w, t):
                    self.form_of[("de", w)].append((t, pos))
            if not r.get("lemma"):
                if r.get("fo"):
                    self.wikt_forms["de"].add(w)
                continue
            self.wikt_lemmas["de"].add(w)
            for k in r.get("k", ()):
                self.wikt_forms["de"].add(k)
            genders = r.get("g") or []
            gender = genders[0] if genders else None
            target = None
            for cand in self.by_wp.get(("de", w, pos), ()):
                if pos != "noun" or (cand.gender == gender and cand.plural == r.get("pl")):
                    target = cand
                    break
            if target is None:
                e = self.new_entry("de", w, pos)
                e.wikt = True
                if pos in ("noun", "name"):
                    e.gender, e.genders = gender, genders
                if pos == "noun":
                    e.plural, e.genitive = r.get("pl"), r.get("gen")
                for key in ("verb", "conj", "decl", "comp"):
                    if key in r:
                        e.data[key] = r[key]
            else:
                e = target
            for k in r.get("k", ()):
                e.forms[k] = None
            normal, weak = [], []
            for s in r["s"]:
                tags = s.get("t") or []
                trans, label = parse_gloss(s["g"], tags, s.get("top"), pos)
                is_weak = bool(WEAK_TAGS & set(tags))
                if not trans:
                    if pos != "name":
                        self.descriptions.setdefault(e.seq, []).append(label)
                    continue
                (weak if is_weak else normal).append((label, [(t, "") for t in trans], is_weak))
                if s.get("ex") and len(e.ex) < 2 and not is_weak:
                    e.ex.append(s["ex"][0])
            for label, trans, is_weak in normal + weak:
                if e.add_sense(label, trans, is_weak):
                    e.nwikt += 1

    # -- German Wiktionary (both directions)
    def load_dewikt(self) -> None:
        for line in (STAGE / "dewikt.jsonl").open("rb"):
            r = orjson.loads(line)
            w, pos, lang = r["w"], r["p"], r["l"]
            for t in r.get("fo", ()):
                self.form_of[(lang, w)].append((t, pos))
            rows = r.get("tr")
            if not rows:
                continue
            groups: dict[int, list] = {}
            for order, _label, word, g in rows:
                if lang == "de" and pos == "verb" and not word.startswith("to "):
                    word = "to " + word
                groups.setdefault(order, []).append((word, g))
            cands = self.by_wp.get((lang, w, pos))
            if not cands and " " in w:
                cands = self.by_w.get((lang, w))      # "guten Morgen" filed as intj and as phrase
            if cands:
                e = cands[0]
                extra = [t for order in sorted(groups) if order <= 4 for t in groups[order]][:4]
                if extra and e.add_sense(None, extra, dedupe_entry=True):
                    self.stats[f"dewikt_augmented_{lang}"] += 1
            else:
                if (lang, w) in self.form_of or all(_DIALECT_LABEL.match(r[1]) for r in rows):
                    self.stats["dewikt_not_created"] += 1
                    continue
                e = self.new_entry(lang, w, pos)
                e.wikt = True
                for order in sorted(groups):
                    if e.add_sense(None, groups[order], dedupe_entry=True):
                        e.nwikt += 1
                self.stats[f"dewikt_created_{lang}"] += 1
                if lang == "de":
                    genders = r.get("g") or []
                    if pos in ("noun", "name") and genders:
                        e.gender, e.genders = genders[0], genders
                    if pos == "noun":
                        e.plural, e.genitive = r.get("pl"), r.get("gen")
                    for key in ("verb", "comp"):
                        if key in r:
                            e.data[key] = r[key]
                    self.wikt_lemmas["de"].add(w)
                else:
                    self._apply_en_grammar(e)
            if lang == "de":
                for k in r.get("k", ()):
                    e.forms[k] = None
                    self.wikt_forms["de"].add(k)

    # -- English, English Wiktionary
    def _apply_en_grammar(self, e: Entry) -> None:
        g = self.en_lex.get((e.lemma, e.pos))
        if not g:
            return
        if "pl" in g and e.pos == "noun":
            e.plural = g["pl"]
        for key in ("everb", "comp"):
            if key in g:
                e.data[key] = g[key]
        for k in g.get("k", ()):
            e.forms[k] = None

    def load_en_enwikt(self) -> None:
        pending = []
        for line in (STAGE / "en_enwikt.jsonl").open("rb"):
            r = orjson.loads(line)
            w, pos = r["w"], r["p"]
            for t in r.get("fo", ()):
                self.form_of[("en", w)].append((t, pos))
            for t in r.get("ao", ()):
                if _alt_spelling(w, t):
                    self.form_of[("en", w)].append((t, pos))
            if not r.get("lemma"):
                if r.get("fo"):
                    self.wikt_forms["en"].add(w)
                continue
            self.wikt_lemmas["en"].add(w)
            for k in r.get("k", ()):
                self.wikt_forms["en"].add(k)
            key = (w, pos)
            if key not in self.en_lex:
                self.en_lex[key] = {k: r[k] for k in ("pl", "everb", "comp", "k") if k in r}
                self.en_lex_pos[w].append(pos)
            if r.get("tr"):
                pending.append(r)
        for r in pending:
            w, pos = r["w"], r["p"]
            cands = self.by_wp.get(("en", w, pos))
            if cands:
                e = cands[0]
            else:
                e = self.new_entry("en", w, pos)
                e.wikt = True
                self._apply_en_grammar(e)
            groups: dict[str, list] = {}
            for i, (order, label, word, g) in enumerate(r["tr"]):
                label = re.split(r"\s+[—–-]\s+see also\b|;\s*see also\b", label)[0]
                grp = groups.setdefault(label, [order, i, []])
                grp[0] = min(grp[0], order)
                grp[2].append((word, g))
            for label, (order, _i, trans) in sorted(groups.items(), key=lambda kv: (kv[1][0], kv[1][1])):
                if e.add_sense(_trim(label, 60) or None, trans):
                    e.nwikt += 1

    # -- FreeDict
    def load_freedict(self, lang: str) -> None:
        other = "en" if lang == "de" else "de"
        grouped: dict[tuple, list] = {}
        for line in (STAGE / f"freedict_{lang}.jsonl").open("rb"):
            r = orjson.loads(line)
            w, pos = r["w"], r["p"]
            if _BAD_HEADWORD.search(w):
                self.stats[f"freedict_{lang}_bad_headwords_skipped"] += 1
                continue
            m = _LEAD_ARTICLE[lang].match(w)
            if m and (len(w.split()) == 2 or m.group(1) == "to"):
                if lang == "de" or m.group(1) != "to":
                    pos = "noun" if pos in ("other", "phrase") else pos
                elif pos in ("other", "phrase") and " " not in w[m.end():]:
                    pos = "verb"
                w = w[m.end():]
            single = " " not in w
            if lang == "en":
                if single and w not in self.wikt_lemmas["en"] and w.lower() in self.wikt_lemmas["en"]:
                    w = w.lower()
            is_lemma = w in self.wikt_lemmas[lang]
            if not is_lemma:
                # inflected forms and plurals that Ding lists as headwords become keys of the
                # lemma (via Wiktionary), not entries of their own
                if w in self.wikt_forms[lang] or (r.get("num") == "pl" and single):
                    self.stats[f"freedict_{lang}_form_headwords_skipped"] += 1
                    continue
            if pos == "other":
                if not single:
                    pos = "phrase"
                elif lang == "en":
                    lex = self.en_lex_pos.get(w) or []
                    tpos = next((c[0].pos for sn in r["s"] for t in sn["t"]
                                 if (c := self.by_w.get((other, t)))), None)
                    has_gender = any(g for sn in r["s"] for g in sn.get("tg", ()))
                    if tpos and (not lex or tpos in lex):
                        pos = tpos
                    elif has_gender and (not lex or "noun" in lex):
                        pos = "noun"
                    elif lex:
                        pos = lex[0]
                else:
                    cands = self.by_w.get((lang, w))
                    if cands:
                        pos = cands[0].pos
            g = grouped.setdefault((w, pos), {"g": r.get("g"), "s": []})
            pure_form = lambda t: (" " not in t and t in self.wikt_forms[other]
                                   and t not in self.wikt_lemmas[other])
            for s in r["s"]:
                tg = s.get("tg") or [""] * len(s["t"])
                pairs = [(t, tgen) for t, tgen in zip(s["t"], tg)
                         if not pure_form(t) and not _BAD_HEADWORD.search(t)]
                if pairs:
                    g["s"].append((s.get("h"), pairs))
        self.phrase_index = {(e.lang, normalize(e.lemma)): e for e in reversed(self.entries)
                             if " " in e.lemma}
        for (w, pos), g in grouped.items():
            cands = self.by_wp.get((lang, w, pos))
            created = False
            if cands:
                e = cands[0]
            else:
                # FreeDict-only entries: no known inflected forms, no English multi-word
                # technical compounds (the reversed Ding list has ~250k of them), and German
                # phrases only up to three words.
                words = len(w.split())
                if words > 1:
                    same = self.phrase_index.get((lang, normalize(w)))
                    if same:                      # "Guten Morgen!" joins "guten Morgen"
                        for hint, trans in g["s"][:3]:
                            same.add_sense(hint, [(t, "") for t, _ in trans] if lang == "de" else trans,
                                           dedupe_entry=True)
                        continue
                if (w in self.wikt_forms[lang] or (lang, w) in self.form_of
                        or words > (1 if lang == "en" else 3)):
                    self.stats[f"freedict_{lang}_not_created"] += 1
                    continue
                e = self.new_entry(lang, w, pos)
                created = True
                if words > 1:
                    self.phrase_index[(lang, normalize(w))] = e
                if lang == "de" and pos == "noun" and g["g"]:
                    e.gender, e.genders = g["g"], [g["g"]]
                if lang == "en":
                    self._apply_en_grammar(e)
            added = 0
            budget = 4 if created else (2 if len(e.seen) >= 3 else 3)
            for hint, trans in g["s"]:
                if added >= budget:
                    break
                if lang == "de":
                    trans = [(("to " + t) if pos == "verb" and not t.startswith("to ") else t, "")
                             for t, _ in trans]
                if e.add_sense(hint, trans, dedupe_entry=True):
                    added += 1
            if created and not added:
                self._drop_last(e)
            elif created:
                self.stats[f"freedict_{lang}_created"] += 1
            elif added:
                self.stats[f"freedict_{lang}_augmented"] += 1

    def _drop_last(self, e: Entry) -> None:
        assert self.entries[-1] is e
        self.entries.pop()
        self.by_wp[(e.lang, e.lemma, e.pos)].remove(e)
        self.by_w[(e.lang, e.lemma)].remove(e)

    # -- reverse links
    def reverse_into_english(self) -> None:
        """German Wiktionary glosses, turned round: 'gehen: to go' gives English 'go' -> gehen."""
        cands: dict[tuple, list[Entry]] = defaultdict(list)
        for e in self.entries:
            if e.lang != "de" or not e.wikt:
                continue
            for label, trans, weak in e.senses[:3]:
                if weak:
                    continue
                for text, _ in trans:
                    w = text[3:] if e.pos == "verb" and text.startswith("to ") else text
                    if w and e not in cands[(w, e.pos)]:
                        cands[(w, e.pos)].append(e)
        for (w, pos), des in sorted(cands.items(), key=lambda kv: kv[0]):
            existing = self.by_wp.get(("en", w, pos))
            if existing:
                e = existing[0]
            elif (w, pos) in self.en_lex and ("en", w) not in self.form_of:
                e = self.new_entry("en", w, pos)
                e.wikt = True
                self._apply_en_grammar(e)
            else:
                continue
            des.sort(key=lambda d: (-self.count("de", d.lemma), d.lemma, d.seq))
            trans = [(d.lemma, d.gender or "") for d in des]
            if e.add_sense(None, trans, dedupe_entry=True):
                self.stats["reverse_en_created" if not existing else "reverse_en_augmented"] += 1
            elif not existing:
                self._drop_last(e)

    def reverse_into_german(self) -> None:
        """German words that only occur as translations of English entries get a minimal entry."""
        cands: dict[tuple, list] = defaultdict(list)
        for e in self.entries:
            if e.lang != "en" or not e.wikt:
                continue
            for label, trans, weak in e.senses:
                for text, g in trans:
                    if (" " in text or self.by_w.get(("de", text)) or text in self.wikt_forms["de"]
                            or ("de", text) in self.form_of or _BAD_HEADWORD.search(text)):
                        continue
                    cands[(text, e.pos, g)].append(e)
        for (w, pos, g), ens in sorted(cands.items(), key=lambda kv: kv[0]):
            if self.by_wp.get(("de", w, pos)):
                continue
            e = self.new_entry("de", w, pos)
            if pos == "noun" and g:
                e.gender, e.genders = g, [g]
            ens = sorted(set(ens), key=lambda x: (-self.count("en", x.lemma), x.lemma, x.seq))
            trans = [(("to " + x.lemma) if pos == "verb" else x.lemma, "") for x in ens]
            e.rev = True
            if e.add_sense(None, trans):
                self.stats["reverse_de_created"] += 1
            else:
                self._drop_last(e)

    # -- inflected forms recorded as separate Wiktionary pages
    def attach_form_pages(self) -> None:
        nominal = ("noun", "name")

        def resolve(lang: str, target: str, pos: str, depth: int = 0) -> list[Entry]:
            ents = self.by_w.get((lang, target)) or []
            same = [e for e in ents if e.pos == pos]
            if same:
                return same
            # a verb/adjective form page may point at a lemma filed under the other POS
            # (participles), but never across the noun / non-noun line
            loose = [e for e in ents if (e.pos in nominal) == (pos in nominal)]
            if loose:
                return loose
            if depth < 2:
                out = []
                for t2, p2 in self.form_of.get((lang, target), ()):
                    if t2 != target:
                        out += resolve(lang, t2, p2, depth + 1)
                return out
            return []

        n = 0
        for (lang, form), targets in self.form_of.items():
            if len(form) > 40 or len(form.split()) > 3:
                continue
            if form.lower() in ARTICLES:
                continue
            for target, pos in targets:
                for e in resolve(lang, target, pos):
                    if form != e.lemma and form not in e.forms:
                        e.forms[form] = None
                        n += 1
        self.stats["form_page_links"] = n

    # -- cross-confirmation between the two directions
    def build_back(self) -> None:
        """(lang, lemma) -> {translation (lower-cased, no "to "): index of first sense with it}"""
        self.back = defaultdict(dict)
        for e in self.entries:
            if e.rev:
                continue
            dest = self.back[(e.lang, e.lemma)]
            for i, (_label, trans, _weak) in enumerate(e.senses):
                for text, _ in trans:
                    dest.setdefault(text.lower().removeprefix("to "), i)

    def confirmed(self, e: Entry, text: str) -> int:
        """How strongly the other language agrees that `text` translates e.lemma: the index of
        the sense in which the target entry translates back to e.lemma (0 = its main sense),
        99 if it does not."""
        other = "en" if e.lang == "de" else "de"
        key = text.removeprefix("to ") if e.lang == "de" else text
        return self.back.get((other, key), {}).get(e.lemma.lower(), 99)

    def strength(self, e: Entry) -> float:
        """Tie-break between homographs with the same corpus count (time n./v., Essen/essen):
        the frequency of the most common word that translates straight back to this entry."""
        other = "en" if e.lang == "de" else "de"
        best = 0.0
        for i, (_label, trans, _weak) in enumerate(e.senses[:3]):
            for text, _ in trans:
                if self.confirmed(e, text) <= 2:
                    key = text.removeprefix("to ") if e.lang == "de" else text
                    best = max(best, self.count(other, key) * 0.25 ** i)
        return best

    # -- frequency
    def assign_frequency(self) -> None:
        lemma_lower = {"de": set(), "en": set()}
        for e in self.entries:
            lemma_lower[e.lang].add(e.lemma.lower())
        known, unknown = [], []
        groups: dict[tuple, list[Entry]] = defaultdict(list)
        for e in self.entries:
            score = 0
            if " " not in e.lemma:
                score = self.count(e.lang, e.lemma)
                seen = {e.lemma.lower()}
                for f in e.forms:
                    fl = f.lower()
                    if " " in f or fl in seen or fl in lemma_lower[e.lang]:
                        continue
                    seen.add(fl)
                    score += self.count(e.lang, f)
            if e.pos in ("name", "abbr", "affix", "other"):
                score *= 0.3
            if not e.wikt:
                score *= 0.9
            if e.senses and all(s[2] for s in e.senses):
                score *= 0.5
            e.score = score / self.freq_total[e.lang] * 1e6
            if score > 0:
                groups[(e.lang, e.lemma.lower())].append(e)
            else:
                unknown.append(e)
        # Homographs (time n./v., Essen/essen, sein v./det.) share one corpus count, because the
        # frequency list is lower-cased word forms. Order them by how common the word is that
        # translates straight back to each, and step the score down along that order.
        for members in groups.values():
            if len(members) > 1:
                top = max(m.score for m in members)
                has_adj = any(m.pos == "adj" for m in members)
                # an adverb that is just the adjective used adverbially follows the adjective;
                # at equal strength a nominalisation (das Gehen, die Fünf) follows its base
                members.sort(key=lambda m: (-self.strength(m), m.pos in ("noun", "name"), -m.score,
                                            -m.nwikt, POS_ORDER[m.pos], m.seq))
                if has_adj:
                    adjs = [m for m in members if m.pos == "adj"]
                    advs = [m for m in members if m.pos == "adv"]
                    merged, placed = [], False
                    for m in members:
                        if m.pos in ("adj", "adv"):
                            if not placed:
                                merged += adjs + advs
                                placed = True
                        else:
                            merged.append(m)
                    members[:] = merged
                for k, m in enumerate(members):
                    m.score = top * 0.6 ** k
            known += members
        known.sort(key=lambda e: (-e.score, -e.nwikt, POS_ORDER[e.pos], e.lang, len(e.lemma), e.lemma, e.seq))
        unknown.sort(key=lambda e: (len(e.lemma), e.lemma, e.lang, POS_ORDER[e.pos], e.seq))
        for i, e in enumerate(known + unknown, start=1):
            e.id = i
        self.entries = known + unknown
        self.stats["entries_with_frequency"] = len(known)
        assert len(self.entries) < 10_000_000

    def run(self) -> None:
        self.load_freq()
        self.load_de_enwikt()
        log(f"de enwikt: {len(self.entries):,} entries")
        self.load_en_enwikt()
        log(f"+ en enwikt: {len(self.entries):,} entries")
        self.load_dewikt()
        log(f"+ dewikt: {len(self.entries):,} entries")
        self.reverse_into_english()
        log(f"+ reverse en: {len(self.entries):,} entries")
        self.reverse_into_german()
        self.load_freedict("de")
        self.load_freedict("en")
        log(f"+ freedict: {len(self.entries):,} entries")
        before = len(self.entries)
        # A German word whose Wiktionary glosses are all definitions ("a cone of sweets given
        # to children on their first school day") and that no other source translates keeps
        # the first definition, trimmed, as its single translation. Everything else without
        # a translation is dropped.
        for e in self.entries:
            if not e.senses and e.seq in self.descriptions:
                e.add_sense(None, [(self.descriptions[e.seq][0], "")])
                self.stats["definition_only_entries"] += 1
        self.entries = [e for e in self.entries if e.has_translation()]
        self.stats["dropped_no_translation"] = before - len(self.entries)
        self.by_wp.clear()
        self.by_w.clear()
        for e in self.entries:
            self.by_wp[(e.lang, e.lemma, e.pos)].append(e)
            self.by_w[(e.lang, e.lemma)].append(e)
        self.attach_form_pages()
        self.build_back()
        self.assign_frequency()
        log(f"final: {len(self.entries):,} entries")


# ----------------------------------------------------------------------------- emit

SCHEMA = """
CREATE TABLE entry(
  id INTEGER PRIMARY KEY, lang TEXT NOT NULL, lemma TEXT NOT NULL, pos TEXT NOT NULL,
  gender TEXT, plural TEXT, genitive TEXT, freq INTEGER NOT NULL, summary TEXT NOT NULL, data TEXT);
CREATE TABLE sense(
  entry_id INTEGER NOT NULL, ord INTEGER NOT NULL, label TEXT, translations TEXT NOT NULL,
  PRIMARY KEY(entry_id, ord)) WITHOUT ROWID;
CREATE TABLE search_key(
  key TEXT NOT NULL, weight INTEGER NOT NULL, entry_id INTEGER NOT NULL, kind INTEGER NOT NULL, form TEXT);
CREATE TABLE prefix_top(prefix TEXT PRIMARY KEY, rows BLOB NOT NULL) WITHOUT ROWID;
CREATE TABLE short_prefix(id INTEGER PRIMARY KEY, prefix TEXT NOT NULL, hits TEXT NOT NULL);
CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
"""


def dumps(o) -> str:
    return json.dumps(o, ensure_ascii=False, separators=(",", ":"))


def summary_of(e: Entry, confirmed, en_key) -> str:
    """Up to three translations for the result row.

    German entries: the first translation of the main sense leads; the rest follow
    Wiktionary's (editorial) sense order, with a one-sense penalty for translations the
    English side does not translate back. English entries: ordered by en_key (see emit)."""
    bare = lambda t: t.lower().removeprefix("to ")
    ranked: list[tuple] = []
    seen: set[str] = set()
    for i, s in enumerate(e.senses):
        for j, (t, _) in enumerate(s[1]):
            if bare(t) in seen:
                continue
            seen.add(bare(t))
            if e.lang == "en":
                key = en_key(e, i, t)
            elif i == 0 and j == 0:
                key = -1
            else:
                key = i + (0 if confirmed(e, t) < 99 else 1)
            ranked.append((key, len(ranked), t))
    ranked.sort()
    return ", ".join(t for _, _, t in ranked[:3])


def weight_of(kind: int, freq: int) -> int:
    """Lower = better. Band 0: lemma of a common entry; band 1: inflected form of a common
    entry; band 2: everything belonging to rare entries, and multi-word lemmas.

    So an exact form of a frequent word (ging -> gehen) outranks an exact lemma nobody is
    looking for (English dialect "ging"), while frequent lemmas still beat forms."""
    band = kind if (kind != 2 and freq <= COMMON_RANK) else 2
    return band * 10_000_000 + freq


def build_keys(entries: list[Entry]) -> list[tuple]:
    """-> sorted rows (key, weight, entry_id, kind, form)"""
    rows = []
    for e in entries:
        multi = len(e.lemma.split()) > 1
        lemma_kind = 2 if multi else 0
        best: dict[str, tuple] = {}
        for k in keys_for(e.lemma):
            best[k] = (lemma_kind, None)
        for f in (() if e.pos == "affix" else e.forms):
            if f.lower() in ARTICLES and e.pos not in ("det", "pron"):
                continue
            for k in keys_for(f):
                if k not in best:
                    best[k] = (1, f)
        for k, (kind, form) in best.items():
            rows.append((k, weight_of(kind, e.id), e.id, kind, form))
    rows.sort(key=lambda r: (r[0], r[1], r[2]))
    return rows


def prefix_tops(rows: list[tuple]) -> list[tuple[str, bytes]]:
    """Top-N answer for every prefix with more than HOT_PREFIX_ROWS rows.

    rows are sorted by key, so the rows of a prefix are one contiguous slice; recurse only
    into slices that are still hot."""
    keys = [r[0] for r in rows]
    weights = [r[1] for r in rows]
    entry_ids = [r[2] for r in rows]
    out: list[tuple[str, bytes]] = []

    def top(lo: int, hi: int) -> bytes:
        n = PREFIX_TOP_N * 3
        while True:
            best = heapq.nsmallest(n, range(lo, hi), key=lambda i: (weights[i], i))
            seen, picked = set(), []
            for i in best:
                if entry_ids[i] not in seen:
                    seen.add(entry_ids[i])
                    picked.append(i + 1)          # rowid
                    if len(picked) == PREFIX_TOP_N:
                        break
            if len(picked) == PREFIX_TOP_N or n >= hi - lo:
                return struct.pack(f"<{len(picked)}I", *picked)
            n *= 4

    stack = [(0, len(rows), 0)]
    while stack:
        lo, hi, depth = stack.pop()
        if depth:
            out.append((keys[lo][:depth], top(lo, hi)))
        i = lo
        while i < hi and len(keys[i]) == depth:   # the key that equals the prefix itself
            i += 1
        while i < hi:
            child = keys[i][: depth + 1]
            j = bisect.bisect_left(keys, child[:-1] + chr(ord(child[-1]) + 1), i, hi)
            if j - i > HOT_PREFIX_ROWS:
                stack.append((i, j, depth + 1))
            i = j
    out.sort()
    return out


def short_prefixes(con: sqlite3.Connection) -> list[tuple[int, str, str]]:
    """Complete, display-ready answer for every prefix of 1-3 characters, from the reference ranking.

    The app holds these in memory, so the most frequent searches need no random reads at all."""
    from .rank import search
    prefixes = sorted({k[:n] for (k,) in con.execute("SELECT DISTINCT substr(key, 1, 3) FROM search_key")
                       for n in range(1, len(k) + 1)})
    out = []
    for i, p in enumerate(prefixes, 1):
        lines = []
        for _rowid, key, _weight, entry_id, _kind, form in search(con, p):
            lang, lemma, pos, gender, summary = con.execute(
                "SELECT lang, lemma, pos, gender, summary FROM entry WHERE id = ?", (entry_id,)).fetchone()
            fields = [str(entry_id), "1" if key == p else "0", lang, lemma, pos, gender or "", form or "", summary]
            assert not any("\t" in f or "\n" in f for f in fields), fields
            lines.append("\t".join(fields))
        out.append((i, p, "\n".join(lines)))
    return out


def emit(b: Builder, path: Path, lock: dict) -> dict:
    entries = b.entries
    lemma_index: dict[tuple, list[Entry]] = defaultdict(list)
    for e in entries:                      # entries are in id order -> lists are best-first
        k = normalize(e.lemma)
        if k:
            lemma_index[(e.lang, k)].append(e)

    def resolve(lang: str, text: str, pos: str) -> Entry | None:
        cands = lemma_index.get((lang, normalize(text)))
        if not cands:
            return None
        exact = [c for c in cands if c.lemma == text or ("to " + c.lemma) == text]
        pool = exact or cands
        for c in pool:
            if c.pos == pos:
                return c
        return pool[0]

    confirmed = b.confirmed

    def target_rank(text: str, pos: str) -> int:
        t = resolve("de", text, pos)
        return t.id if t is not None else 10_000_000

    def en_key(e: Entry, sense_index: int, text: str) -> float:
        """Importance of a German translation of an English entry, lower = better. English
        Wiktionary orders translation tables by sense number, which is not importance
        ("dog": male dog -> Rüde comes before animal -> Hund). A translation whose German
        entry gives this English word in its first senses is trusted, the more so the more
        frequent that German word is; everything else keeps table order, seven places down."""
        if confirmed(e, text) <= 2:
            return sense_index + math.log10(target_rank(text, e.pos))
        return sense_index + 7.0

    for e in entries:
        if e.lang == "en" and len(e.senses) > 1:
            keyed = [(min(en_key(e, i, t) for t, _ in s[1]), i, s) for i, s in enumerate(e.senses)]
            keyed.sort(key=lambda k: (k[0], k[1]))
            e.senses = [s for _, _, s in keyed]

    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        path.unlink()
    con = sqlite3.connect(path)
    con.execute("PRAGMA page_size = 4096")
    con.execute("PRAGMA journal_mode = OFF")
    con.execute("PRAGMA synchronous = OFF")
    con.execute("PRAGMA auto_vacuum = NONE")
    con.executescript(SCHEMA)

    entry_rows, sense_rows = [], []
    stats = defaultdict(int)
    for e in entries:
        other = "en" if e.lang == "de" else "de"
        for ord_, (label, trans, _weak) in enumerate(e.senses):
            out = []
            for text, hint in trans:
                t = resolve(other, text, e.pos)
                gender = ""
                if other == "de":
                    gender = (t.gender if t is not None and t.pos == "noun" and t.gender else hint) or ""
                out.append([text, t.id if t is not None else 0, gender])
                stats["translations"] += 1
                stats["translations_resolved"] += t is not None
            sense_rows.append((e.id, ord_, label, dumps(out)))
        data = dict(e.data)
        if len(e.genders) > 1:
            data = {"genders": e.genders, **data}
        if e.ex:
            data["ex"] = e.ex
        if e.gender and _LEAD_ARTICLE["de"].match(e.lemma):
            e.gender = None                  # "die Alten": the lemma already carries its article
        entry_rows.append((e.id, e.lang, e.lemma, e.pos, e.gender, e.plural, e.genitive, e.id,
                           summary_of(e, confirmed, en_key), dumps(data) if data else None))
    con.executemany("INSERT INTO entry VALUES(?,?,?,?,?,?,?,?,?,?)", entry_rows)
    con.executemany("INSERT INTO sense VALUES(?,?,?,?)", sense_rows)
    log(f"wrote {len(entry_rows):,} entries, {len(sense_rows):,} senses")

    rows = build_keys(entries)
    con.executemany("INSERT INTO search_key(rowid, key, weight, entry_id, kind, form) VALUES(?,?,?,?,?,?)",
                    ((i + 1, *r) for i, r in enumerate(rows)))
    con.execute("CREATE INDEX search_key_idx ON search_key(key, weight)")
    log(f"wrote {len(rows):,} search keys")
    tops = prefix_tops(rows)
    con.executemany("INSERT INTO prefix_top VALUES(?,?)", tops)
    log(f"wrote {len(tops):,} hot prefixes")
    short = short_prefixes(con)
    con.executemany("INSERT INTO short_prefix VALUES(?,?,?)", short)
    log(f"wrote {len(short):,} short prefixes")

    dates = sorted(re.findall(r"\d{4}-\d{2}-\d{2}", " ".join(v["version"] for v in lock.values())))
    h = hashlib.sha256()
    h.update(f"pipeline={PIPELINE_VERSION};schema={SCHEMA_VERSION};".encode())
    for name in sorted(lock):
        h.update(f"{name}={lock[name]['sha256']};".encode())
    sources = [{"name": SOURCES[n]["title"], "url": SOURCES[n]["home"], "file": lock[n]["url"],
                "version": lock[n]["version"], "license": SOURCES[n]["license"]} for n in SOURCES]
    meta_stats = {
        "entries": len(entry_rows), "senses": len(sense_rows), "search_keys": len(rows),
        "hot_prefixes": len(tops),
        "translations": stats["translations"], "translations_resolved": stats["translations_resolved"],
        "merge": dict(sorted(b.stats.items())),
    }
    meta = {
        "schema_version": SCHEMA_VERSION,
        "build_id": h.hexdigest()[:16],
        "build_date": dates[-1] if dates else "unknown",
        "sources": dumps(sources),
        "license_gpl": (LICENSES / "GPL-3.0.txt").read_text(encoding="utf-8"),
        "license_cc_by_sa": (LICENSES / "CC-BY-SA-4.0.txt").read_text(encoding="utf-8"),
        "stats": dumps(meta_stats),
    }
    con.executemany("INSERT INTO meta VALUES(?,?)", sorted(meta.items()))
    con.commit()
    con.execute("ANALYZE")
    con.commit()
    con.execute("VACUUM")
    con.commit()
    con.close()
    return meta_stats


def build(out: Path | None = None, publish: bool = True) -> str:
    lock = verified_lock()
    for name in ("de_enwikt", "en_enwikt", "dewikt", "freedict_de", "freedict_en"):
        if not (STAGE / f"{name}.jsonl").exists():
            sys.exit(f"missing cache/stage/{name}.jsonl; run `build-dict parse` first")
    b = Builder()
    b.run()
    out = out or (OUT / "dict.db")
    emit(b, out, lock)
    digest = sha256_file(out)
    log(f"{out}  {out.stat().st_size / 1e6:.1f} MB  sha256 {digest}")
    if publish:
        ASSET_DB.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(out, ASSET_DB)
        log(f"copied to {ASSET_DB}")
    return digest


def verify_determinism() -> bool:
    """Run the merge+emit stage twice in separate interpreters (so hash randomisation differs)
    and compare the files."""
    import subprocess
    digests = []
    for i in (1, 2):
        path = OUT / f"determinism-{i}.db"
        subprocess.run([sys.executable, "-c",
                        f"from build_dict.merge import build; from pathlib import Path; "
                        f"build(Path({str(path)!r}), publish=False)"], check=True)
        digests.append(sha256_file(path))
        path.unlink()
    same = digests[0] == digests[1]
    print(f"build 1: {digests[0]}\nbuild 2: {digests[1]}\n{'IDENTICAL' if same else 'DIFFERENT'}")
    return same
