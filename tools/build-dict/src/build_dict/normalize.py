"""Search-key normalisation. Contract: docs/CONTRACTS.md section 1.

The Kotlin twin lives in data/.../Normalizer.kt; both are tested against
shared/normalize_vectors.json. Output alphabet is exactly [a-z0-9].
"""

from __future__ import annotations

import unicodedata

ARTICLES = frozenset(
    "der die das den dem des ein eine einen einem einer eines the a an to".split()
)

_MAP = {
    "ß": "ss", "ẞ": "ss",
    "æ": "ae", "Æ": "ae",
    "œ": "oe", "Œ": "oe",
    "ø": "o", "Ø": "o",
    "ł": "l", "Ł": "l",
    "đ": "d", "Đ": "d", "ð": "d", "Ð": "d",
    "þ": "th", "Þ": "th",
    "ı": "i",
}

# Explicit list (identical in Kotlin) rather than a library isspace() call.
_WHITESPACE = frozenset(
    [chr(c) for c in range(0x09, 0x0E)]
    + [chr(c) for c in range(0x1C, 0x21)]
    + ["\u0085", " ", " "]
    + [chr(c) for c in range(0x2000, 0x200B)]
    + [" ", " ", " ", " ", "　"]
)
_SEPARATORS = _WHITESPACE | frozenset("-/_+") | frozenset(chr(c) for c in range(0x2010, 0x2016))


def tokens(s: str) -> list[str]:
    """Steps 1-2: decompose, map, split into [a-z0-9] tokens."""
    out: list[str] = []
    cur: list[str] = []
    for ch in unicodedata.normalize("NFD", s):
        if "a" <= ch <= "z" or "0" <= ch <= "9":
            cur.append(ch)
        elif "A" <= ch <= "Z":
            cur.append(chr(ord(ch) + 32))
        elif ch in _MAP:
            cur.append(_MAP[ch])
        elif ch in _SEPARATORS:
            if cur:
                out.append("".join(cur))
                cur = []
        # everything else is dropped without ending the token
    if cur:
        out.append("".join(cur))
    return out


def normalize(s: str) -> str:
    t = tokens(s)
    if len(t) >= 2 and t[0] in ARTICLES:
        t = t[1:]
    return "".join(t)


_UML = {"a": "ae", "o": "oe", "u": "ue", "A": "ae", "O": "oe", "U": "ue"}


def _expand_umlauts(s: str) -> str:
    d = unicodedata.normalize("NFD", s)
    out: list[str] = []
    i, n = 0, len(d)
    while i < n:
        ch = d[i]
        if ch in _UML and i + 1 < n and d[i + 1] == "\u0308":
            out.append(_UML[ch])
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def umlaut_variant(s: str) -> str:
    return normalize(_expand_umlauts(s))


def keys_for(s: str) -> list[str]:
    """Primary key plus the ae/oe/ue variant when it differs. Empty keys are dropped."""
    k = normalize(s)
    if not k:
        return []
    v = umlaut_variant(s)
    return [k, v] if v and v != k else [k]
