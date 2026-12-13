"""Parse stage for the FreeDict TEI sources (deu-eng, eng-deu).

The TEI file is streamed out of the .tar.xz and parsed incrementally; nothing is extracted
to disk. Output: cache/stage/freedict_{de,en}.jsonl with
  {"w": headword, "p": pos, "g": gender, "num": "pl"?,
   "s": [{"h": hint, "t": [translation, ...], "tg": [gender of each translation or ""]}]}
"""

from __future__ import annotations

import re
import tarfile
import xml.etree.ElementTree as ET

import orjson

from .sources import CACHE, STAGE

NS = "{http://www.tei-c.org/ns/1.0}"
POS = {"n": "noun", "v": "verb", "adj": "adj", "adv": "adv", "prep": "prep", "conj": "conj",
       "pron": "pron", "num": "num", "int": "intj", "art": "det", "ptcp": "adj"}
GEN = {"masc": "m", "fem": "f", "neut": "n"}

_WS = re.compile(r"\s+")
_BRACKETS = re.compile(r"\s*(\([^()]*\)|\[[^\[\]]*\]|\{[^{}]*\}|<[^<>]*>)")


def tidy(text: str | None) -> str:
    if not text:
        return ""
    t = text
    for _ in range(3):
        t = _BRACKETS.sub("", t)
    t = _WS.sub(" ", t).strip(" ,;")
    return t


def _good(t: str, max_words: int = 5, max_len: int = 45) -> bool:
    return bool(t) and len(t) <= max_len and len(t.split()) <= max_words and not any(c in t for c in "()[]{}<>|=")


def parse(name: str, lang: str) -> dict:
    src = CACHE / name
    STAGE.mkdir(parents=True, exist_ok=True)
    dst = STAGE / f"freedict_{lang}.jsonl"
    tmp = dst.with_suffix(".part")
    n = kept = 0
    with tarfile.open(src, "r:xz") as tar, tmp.open("wb") as out:
        member = next(m for m in tar if m.name.endswith(".tei") and m.isfile())
        stream = tar.extractfile(member)
        for _, el in ET.iterparse(stream, events=("end",)):
            if el.tag != NS + "entry":
                continue
            n += 1
            orth = el.find(f"{NS}form/{NS}orth")
            word = tidy(orth.text if orth is not None else None)
            gram = el.find(f"{NS}gramGrp")
            pos = gender = num = None
            if gram is not None:
                p = gram.find(f"{NS}pos")
                g = gram.find(f"{NS}gen")
                nu = gram.find(f"{NS}number")
                pos = POS.get(p.text) if p is not None else None
                gender = GEN.get(g.text) if g is not None else None
                num = nu.text if nu is not None else None
            senses = []
            cit_pos: dict[str, int] = {}
            for s in el.findall(f"{NS}sense"):
                hints = [tidy(u.text) for u in s.findall(f"{NS}usg")]
                trans, tgen = [], []
                for c in s.findall(f"{NS}cit"):
                    if c.get("type") != "trans":
                        continue
                    q = c.find(f"{NS}quote")
                    t = tidy(q.text if q is not None else None)
                    if _good(t) and t not in trans:
                        trans.append(t)
                        cp = c.find(f"{NS}gramGrp/{NS}pos")
                        cg = c.find(f"{NS}gramGrp/{NS}gen")
                        cn = c.find(f"{NS}gramGrp/{NS}number")
                        if cp is not None and cp.text in POS:
                            cit_pos[POS[cp.text]] = cit_pos.get(POS[cp.text], 0) + 1
                        g = GEN.get(cg.text, "") if cg is not None else ""
                        if cn is not None and cn.text == "pl":
                            g = "pl"
                        tgen.append(g)
                if trans:
                    rec = {"t": trans}
                    if any(tgen):
                        rec["tg"] = tgen
                    hint = ", ".join(h for h in hints if h)
                    if hint and len(hint) <= 30:
                        rec["h"] = hint
                    senses.append(rec)
            el.clear()
            if not senses or not _good(word, max_words=4, max_len=40):
                continue
            if not pos and cit_pos:
                pos = max(sorted(cit_pos), key=cit_pos.get)
            rec = {"w": word, "p": pos or ("phrase" if " " in word else "other"), "s": senses}
            if gender:
                rec["g"] = gender
            if num == "pl":
                rec["num"] = "pl"
            out.write(orjson.dumps(rec) + b"\n")
            kept += 1
    tmp.replace(dst)
    return {"entries": n, "records": kept}


JOBS = {
    "freedict_de": ("freedict-deu-eng-1.9-fd1.src.tar.xz", "de"),
    "freedict_en": ("freedict-eng-deu-1.9-fd1.src.tar.xz", "en"),
}


def run_job(name: str) -> tuple[str, dict]:
    src, lang = JOBS[name]
    return name, parse(src, lang)
