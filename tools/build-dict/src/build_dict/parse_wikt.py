"""Parse stage for the three kaikki.org (wiktextract) JSONL dumps.

Each dump is streamed line by line and reduced to a small intermediate JSONL in
cache/stage/. Nothing from the dumps is ever executed; lines are only JSON-decoded.

Intermediate record (one per Wiktionary word/POS/etymology section), keys omitted when empty:
  w      headword
  p      POS (contract vocabulary)
  fo     [lemma, ...]            this section (partly) is an inflected form of these lemmas
  ao     [lemma, ...]            ... or an alternative spelling / abbreviation of these
  lemma  true if it has at least one real (non form-of) sense
  s      senses  [{"g": gloss, "t": [tags], "top": topic, "ex": [[src, translation], ...]}]
  tr     translations into the other language [[order, senseLabel, word, gender], ...]
  g      genders ["m", ...]
  pl, gen, decl, verb, conj, comp, everb   grammar (contract shapes)
  k      extra inflected forms that should become search keys
"""

from __future__ import annotations

import gzip
import re
from pathlib import Path

import orjson

from .sources import CACHE, STAGE

POS_MAP = {
    "noun": "noun", "verb": "verb", "adj": "adj", "adv": "adv", "prep": "prep", "postp": "prep",
    "prep_phrase": "phrase", "adv_phrase": "phrase", "conj": "conj", "pron": "pron", "det": "det",
    "article": "det", "num": "num", "intj": "intj", "particle": "particle", "phrase": "phrase",
    "proverb": "phrase", "name": "name", "abbrev": "abbr", "prefix": "affix", "suffix": "affix",
    "infix": "affix", "interfix": "affix", "circumfix": "affix", "affix": "affix",
    "contraction": "other", "adj_phrase": "phrase", "verb_phrase": "phrase", "noun_phrase": "phrase",
}
SKIP_POS = {"symbol", "punct", "character", "unknown", "romanization", "root", "combining_form",
            "circumpos", "syllable", "ambiposition", "soft-redirect", "hard-redirect"}

GENDER_TAGS = {"masculine": "m", "feminine": "f", "neuter": "n"}
# Translation rows carrying these tags are dialects / older stages, not Standard German.
DIALECT_HINTS = ("Alemannic", "Low-German", "Low German", "Bavarian", "Swabian", "Silesian", "Kölsch",
                 "Pennsylvania", "Luxembourgish", "Old-High", "Middle-High", "Middle-Low", "Plautdietsch",
                 "Swiss-German", "Central-Franconian", "Rhine-Franconian", "East-Franconian", "Hunsrik",
                 "Low-Prussian", "Palatine", "Ripuarian", "Cimbrian", "Gottscheerish", "Upper-Saxon",
                 "Transylvanian", "Yiddish", "Sathmar", "Old-Saxon", "Vilamovian")
FORM_SKIP_TAGS = {"table-tags", "inflection-template", "class", "multiword-construction",
                  "includes-article", "auxiliary", "romanization"}
FORM_WEAK_TAGS = {"colloquial", "archaic", "dated", "rare", "obsolete", "nonstandard", "dialectal",
                  "regional", "poetic", "informal", "uncommon", "proscribed", "humorous"}
HEAD_NOT_INFLECTION = {"diminutive", "alternative", "augmentative", "feminine", "masculine", "neuter",
                       "abbreviation", "canonical", "variant", "obsolete", "archaic", "dialectal",
                       "nonstandard", "dated", "rare", "humorous", "misspelling"}
PERSONS = [("first-person", "singular"), ("second-person", "singular"), ("third-person", "singular"),
           ("first-person", "plural"), ("second-person", "plural"), ("third-person", "plural")]
CASES = ["nominative", "genitive", "dative", "accusative"]

_WS = re.compile(r"\s+")


def clean(s: str) -> str:
    return _WS.sub(" ", s.replace("‎", "").replace("​", "")).strip()


def _ok_form(f: dict) -> str | None:
    form = f.get("form")
    if not form or form == "-" or "tags" not in f:
        return None
    return clean(form)


def _genders(o: dict, senses: list[dict]) -> list[str]:
    counts: dict[str, int] = {}
    for s in senses:
        tags = s.get("tags") or ()
        for t, g in GENDER_TAGS.items():
            if t in tags:
                counts[g] = counts.get(g, 0) + 1
        if "plural-only" in tags or "plural only" in tags:
            counts["pl"] = counts.get("pl", 0) + 1
    for t in o.get("tags") or ():  # dewiktionary puts gender on the entry
        if t in GENDER_TAGS:
            counts[GENDER_TAGS[t]] = counts.get(GENDER_TAGS[t], 0) + 1
    if not counts:
        for h in o.get("head_templates") or ():
            m = re.match(r"^\S+ (m|f|n|pl|p)\b", h.get("expansion") or "")
            if m:
                counts["pl" if m.group(1) in ("pl", "p") else m.group(1)] = 1
    order = {"m": 0, "f": 1, "n": 2, "pl": 3}
    return sorted(counts, key=lambda g: (-counts[g], order[g]))


def de_grammar(o: dict, pos: str, rec: dict) -> None:
    """German grammar and inflected forms out of an English-Wiktionary German section."""
    word = o["word"]
    keys: list[str] = []
    head: list[tuple[str, frozenset]] = []
    table: list[tuple[str, frozenset]] = []
    aux: list[str] = []
    for f in o.get("forms") or ():
        form = _ok_form(f)
        if form is None:
            continue
        tags = frozenset(f["tags"])
        if "auxiliary" in tags and form in ("haben", "sein") and form not in aux:
            aux.append(form)
        if tags & FORM_SKIP_TAGS:
            continue
        (table if f.get("source") else head).append((form, tags))

    def first(seq, need: set, forbid: set = frozenset()):
        strong = [f for f, t in seq if need <= t and not (t & forbid) and not (t & FORM_WEAK_TAGS)]
        if strong:
            return strong[0]
        weak = [f for f, t in seq if need <= t and not (t & forbid)]
        return weak[0] if weak else None

    if pos in ("noun", "name"):
        gen = first(head, {"genitive"}, HEAD_NOT_INFLECTION | {"plural"})
        pl = first(head, {"plural"}, HEAD_NOT_INFLECTION | {"genitive"})
        decl = {}
        for num, key in (("singular", "sg"), ("plural", "pl")):
            row = [first(table, {c, num}) for c in CASES]
            if any(row):
                decl[key] = [r or "" for r in row]
        if pos == "noun":
            if decl.get("sg") and not gen:
                gen = decl["sg"][1] or None
            if decl.get("pl") and not pl:
                pl = decl["pl"][0] or None
            if gen:
                rec["gen"] = gen
            if pl:
                rec["pl"] = pl
            if decl:
                rec["decl"] = decl
        keys += [f for f, t in table if t & set(CASES)]
        keys += [f for f, t in head if t & {"plural", "genitive"} and not (t & HEAD_NOT_INFLECTION)]
    elif pos == "verb":
        verb = {}
        pres3 = first(head, {"present", "singular", "third-person"})
        pret = first(head, {"past"}, {"subjunctive", "participle"})
        pp = first(head, {"participle", "past"})
        conj = {}
        simple = [(f, t) for f, t in table if "subordinate-clause" not in t]
        for name, need in (("pres", {"indicative", "present"}), ("pret", {"indicative", "preterite"}),
                           ("k1", {"subjunctive-i"}), ("k2", {"subjunctive-ii"})):
            row = [first(simple, need | {p, n}) for p, n in PERSONS]
            if all(row):
                conj[name] = row
        imp = [first(simple, {"imperative", "singular"}), first(simple, {"imperative", "plural"})]
        if all(imp):
            conj["imp"] = imp
        if not pres3 and "pres" in conj:
            pres3 = conj["pres"][2]
        if not pret and "pret" in conj:
            pret = conj["pret"][2]
        if not pp:
            pp = first(table, {"participle", "past"})
        if pres3:
            verb["pres3"] = pres3
        if pret:
            verb["pret"] = pret
        if pp:
            verb["pp"] = pp
        if aux:
            verb["aux"] = "haben/sein" if len(aux) > 1 else aux[0]
        probe = pres3 or (conj.get("pres") or ["", "", ""])[2]
        if probe and " " in probe:
            prefix = probe.rsplit(" ", 1)[1]
            if word.startswith(prefix) and len(word) > len(prefix):
                verb["sep"] = prefix
        if verb:
            rec["verb"] = verb
        if conj:
            rec["conj"] = conj
        keys += [f for f, t in table]
        keys += [f for f, t in head if not (t & HEAD_NOT_INFLECTION)]
    elif pos in ("adj", "adv"):
        comp, sup = first(head, {"comparative"}), first(head, {"superlative"})
        if comp and sup:
            rec["comp"] = [comp, sup]
        keys += [f for f, t in table]
        keys += [f for f, t in head if not (t & HEAD_NOT_INFLECTION)]
    else:
        keys += [f for f, t in table]
    seen = {word}
    out = []
    for k in keys:
        if k not in seen and len(k.split()) <= 3 and len(k) <= 40:
            seen.add(k)
            out.append(k)
    if out:
        rec["k"] = out


def en_grammar(o: dict, pos: str, rec: dict) -> None:
    head = []
    for f in o.get("forms") or ():
        form = _ok_form(f)
        if form is None or f.get("source"):
            continue
        tags = frozenset(f["tags"])
        if tags & FORM_SKIP_TAGS or tags & HEAD_NOT_INFLECTION or tags & FORM_WEAK_TAGS:
            continue
        head.append((form, tags))

    def first(need: set, forbid: set = frozenset()):
        for f, t in head:
            if need <= t and not (t & forbid):
                return f
        return None

    keys = []
    if pos == "noun":
        pl = first({"plural"})
        if pl:
            rec["pl"] = pl
        keys = [f for f, t in head if "plural" in t]
    elif pos == "verb":
        ev = {}
        for name, need, forbid in (("s3", {"present", "singular", "third-person"}, set()),
                                   ("past", {"past"}, {"participle"}),
                                   ("pp", {"participle", "past"}, set()),
                                   ("ing", {"participle", "present"}, set())):
            v = first(need, forbid)
            if v:
                ev[name] = v
        if "past" in ev and "pp" not in ev:
            ev["pp"] = ev["past"]
        if ev:
            rec["everb"] = ev
        keys = [f for f, t in head if t & {"present", "past", "participle"}]
    elif pos in ("adj", "adv"):
        comp, sup = first({"comparative"}), first({"superlative"})
        if comp and sup and not comp.startswith("more ") and not comp.startswith("further "):
            rec["comp"] = [comp, sup]
            keys = [comp, sup]
    word = o["word"]
    keys = [k for i, k in enumerate(keys) if k != word and k not in keys[:i] and len(k.split()) == 1]
    if keys:
        rec["k"] = keys


def _senses(o: dict, want_examples: bool) -> tuple[list[dict], list[str], list[str], list[dict]]:
    """-> (real senses, inflected-form-of targets, alternative-form-of targets, raw sense dicts)"""
    real, targets, alts = [], [], []
    raw = o.get("senses") or []
    for s in raw:
        tags = s.get("tags") or []
        form_refs, alt_refs = s.get("form_of") or [], s.get("alt_of") or []
        if form_refs or alt_refs or "form-of" in tags or "alt-of" in tags:
            for refs, dest in ((form_refs, targets), (alt_refs, alts)):
                for r in refs:
                    w = clean(r.get("word") or "")
                    if w and w not in dest and w != o["word"]:
                        dest.append(w)
            continue
        gl = s.get("glosses") or []
        if not gl or "no-gloss" in tags:
            continue
        rec = {"g": clean(gl[-1])}
        if tags:
            rec["t"] = tags
        topics = s.get("topics")
        if topics:
            rec["top"] = topics[0]
        if want_examples:
            ex = []
            for e in s.get("examples") or ():
                text, tr = clean(e.get("text") or ""), clean(e.get("translation") or e.get("english") or "")
                if text and tr and len(text) <= 90 and len(tr) <= 110 and e.get("type", "example") == "example":
                    ex.append([text, tr])
                    break
            if ex:
                rec["ex"] = ex
        real.append(rec)
    return real, targets, alts, raw


_PAREN_TAIL = re.compile(r"\s*\([^()]*\)\s*$")


def _clean_translation(word: str | None) -> str | None:
    if not word:
        return None
    w = clean(word)
    while (m := _PAREN_TAIL.search(w)):
        w = w[: m.start()]
    if not w or len(w) > 40 or any(c in w for c in "()[]{}|=<>:;,/") or len(w.split()) > 4:
        return None
    return w


def _collect_translations(o: dict, code_key: str, target: str) -> list[list]:
    """Translations into `target`, as [order, sense label, word, gender]."""
    rows = []

    def add(t: dict, order: int) -> None:
        if t.get(code_key) != target:
            return
        # "Bavarian German", "Alemannic German" ... are filed under code "de" with their own name
        if t.get("lang") not in (None, "German", "Deutsch", "English", "Englisch"):
            return
        tags = t.get("tags") or []
        if any(h in tag for tag in tags for h in DIALECT_HINTS):
            return
        w = _clean_translation(t.get("word"))
        if not w:
            return
        gender = ""
        for tag, g in GENDER_TAGS.items():
            if tag in tags:
                gender = g
                break
        if not gender and "plural" in tags:
            gender = "pl"
        rows.append([order, clean(t.get("sense") or ""), w, gender])

    top_i = 0
    for t in o.get("translations") or ():
        order = 500 + top_i
        dis = t.get("_dis1")
        if dis:
            vals = dis.split()
            try:
                nums = [int(v) for v in vals]
                order = nums.index(max(nums))
            except ValueError:
                pass
        si = t.get("sense_index")
        if si:
            m = re.match(r"\d+", si)
            if m:
                order = int(m.group())
        add(t, order)
        top_i += 1
    for i, s in enumerate(o.get("senses") or ()):
        for t in s.get("translations") or ():
            add(t, i)
    return rows


def parse_enwikt(src: Path, dst: Path, lang: str) -> dict:
    """English-Wiktionary dump for German entries (lang='de') or English entries (lang='en')."""
    n_in = n_out = 0
    with gzip.open(src, "rb") as f, dst.open("wb") as out:
        for line in f:
            n_in += 1
            o = orjson.loads(line)
            if o.get("lang_code") != lang:
                continue
            kpos = o.get("pos")
            if kpos in SKIP_POS or not o.get("word"):
                continue
            pos = POS_MAP.get(kpos, "other")
            word = clean(o["word"])
            if not word or len(word) > 60:
                continue
            real, targets, alts, raw = _senses(o, want_examples=(lang == "de"))
            if not real and not targets and not alts:
                continue
            rec: dict = {"w": word, "p": pos}
            if targets:
                rec["fo"] = targets
            if alts:
                rec["ao"] = alts
            if real:
                rec["lemma"] = True
                if lang == "de":
                    rec["s"] = real
                    g = _genders(o, [s for s in raw if "form-of" not in (s.get("tags") or ())])
                    if g and pos in ("noun", "name"):
                        rec["g"] = g
                    de_grammar(o, pos, rec)
                    if pos == "verb" and all("reflexive" in (s.get("t") or ()) for s in real):
                        rec.setdefault("verb", {})["refl"] = True
                else:
                    tr = _collect_translations(o, "code", "de")
                    if tr:
                        rec["tr"] = tr
                    en_grammar(o, pos, rec)
            out.write(orjson.dumps(rec) + b"\n")
            n_out += 1
    return {"lines": n_in, "records": n_out}


_DEWIKT_PRON = {"ich": 0, "du": 1, "er": 2}


def parse_dewikt(src: Path, dst: Path) -> dict:
    """German-Wiktionary dump: German sections (-> en translations, grammar fallback) and
    English sections (-> de translations)."""
    n_in = n_out = 0
    with gzip.open(src, "rb") as f, dst.open("wb") as out:
        for line in f:
            n_in += 1
            if b'"lang_code": "de"' not in line and b'"lang_code": "en"' not in line \
                    and b'"lang_code":"de"' not in line and b'"lang_code":"en"' not in line:
                continue
            o = orjson.loads(line)
            lang = o.get("lang_code")
            if lang not in ("de", "en") or not o.get("word"):
                continue
            kpos = o.get("pos")
            if kpos in SKIP_POS:
                continue
            pos = POS_MAP.get(kpos, "other")
            word = clean(o["word"])
            if not word or len(word) > 60:
                continue
            rec: dict = {"w": word, "p": pos, "l": lang}
            targets = []
            is_form = "form-of" in (o.get("tags") or ())
            for s in o.get("senses") or ():
                for r in s.get("form_of") or ():
                    w = clean(r.get("word") or "")
                    if w and w != word and w not in targets:
                        targets.append(w)
            if targets:
                rec["fo"] = targets
            if not is_form:
                tr = _collect_translations(o, "lang_code", "en" if lang == "de" else "de")
                if tr:
                    rec["tr"] = tr
                if lang == "de":
                    g = _genders(o, [])
                    if g and pos in ("noun", "name"):
                        rec["g"] = g
                    forms = [(clean(fm["form"]).rstrip("!"), set(fm.get("tags") or ()), fm)
                             for fm in o.get("forms") or () if fm.get("form") and not fm.get("source")]
                    keys = []
                    if pos == "noun":
                        for fm, tags, _ in forms:
                            if tags & set(CASES) and tags & {"singular", "plural"}:
                                keys.append(fm)
                                if tags == {"nominative", "plural"} and "pl" not in rec:
                                    rec["pl"] = fm
                                if tags == {"genitive", "singular"} and "gen" not in rec:
                                    rec["gen"] = fm
                    elif pos == "verb":
                        verb, aux = {}, []
                        for fm, tags, raw in forms:
                            pron = (raw.get("pronouns") or [""])[0]
                            if "auxiliary" in tags:
                                if fm in ("haben", "sein") and fm not in aux:
                                    aux.append(fm)
                                continue
                            if tags == {"present"} and pron == "er":
                                verb.setdefault("pres3", fm)
                            elif tags == {"past"} and pron == "ich":
                                verb.setdefault("pret", fm)
                            elif "participle-2" in tags:
                                verb.setdefault("pp", fm)
                            if tags & {"present", "past", "participle-2", "imperative", "subjunctive-ii"}:
                                keys.append(fm)
                        if aux:
                            verb["aux"] = "haben/sein" if len(aux) > 1 else aux[0]
                        probe = verb.get("pres3", "")
                        if " " in probe:
                            prefix = probe.rsplit(" ", 1)[1]
                            if word.startswith(prefix) and len(word) > len(prefix):
                                verb["sep"] = prefix
                        if verb:
                            rec["verb"] = verb
                    elif pos == "adj":
                        comp = [fm for fm, tags, _ in forms if tags == {"comparative"}]
                        sup = [fm for fm, tags, _ in forms if tags == {"superlative"}]
                        if comp and sup:
                            rec["comp"] = [comp[0], sup[0]]
                            keys += [comp[0], sup[0]]
                    keys = [k for i, k in enumerate(keys)
                            if k and k != word and k not in keys[:i] and len(k.split()) <= 3 and len(k) <= 40]
                    if keys:
                        rec["k"] = keys
            if "tr" not in rec and "fo" not in rec:
                continue
            out.write(orjson.dumps(rec) + b"\n")
            n_out += 1
    return {"lines": n_in, "records": n_out}


JOBS = {
    "de_enwikt": ("kaikki-enwikt-German.jsonl.gz", "enwikt", "de"),
    "en_enwikt": ("kaikki-enwikt-English.jsonl.gz", "enwikt", "en"),
    "dewikt": ("kaikki-dewikt.jsonl.gz", "dewikt", None),
}


def run_job(name: str) -> tuple[str, dict]:
    src_name, kind, lang = JOBS[name]
    STAGE.mkdir(parents=True, exist_ok=True)
    dst = STAGE / f"{name}.jsonl"
    tmp = dst.with_suffix(".part")
    stats = parse_enwikt(CACHE / src_name, tmp, lang) if kind == "enwikt" else parse_dewikt(CACHE / src_name, tmp)
    tmp.replace(dst)
    return name, stats
