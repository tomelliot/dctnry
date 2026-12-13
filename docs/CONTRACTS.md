# Contracts shared by the pipeline, the app and the design work

Fixed names: app name **dctnry**, applicationId / root package `app.wortlaut`.
Modules: `:app` (UI, widget), `:data` (Android library: normaliser, DB access, search), `:baselineprofile`.

## 1. Search normalisation

One pure function, implemented twice (`tools/build-dict/…/normalize.py`,
`data/…/Normalizer.kt`), both tested against `shared/normalize_vectors.json`.
The output alphabet is exactly `[a-z0-9]`, which makes it independent of locale
and of the Unicode version on either side.

`normalize(s) -> key`:

1. Unicode NFD-decompose `s`.
2. Walk the code points:
   - `A–Z` → `a–z`; `a–z`, `0–9` kept.
   - explicit map (both cases): `ß ẞ`→`ss`, `æ`→`ae`, `œ`→`oe`, `ø`→`o`, `ł`→`l`,
     `đ ð`→`d`, `þ`→`th`, `ı`→`i`.
   - separators (end the current token): whitespace, `-`, `‐ ‑ ‒ – — ―` (U+2010–2015), `/`, `_`, `+`.
     "Whitespace" is this explicit list, so both implementations agree: U+0009–000D, U+001C–0020, U+0085,
     U+00A0, U+1680, U+2000–200A, U+2028, U+2029, U+202F, U+205F, U+3000.
   - everything else (combining marks, apostrophes, punctuation, other scripts) is dropped
     without ending the token. So `ä`→`a`, `é`→`e`, `don't`→`dont`, `z. B.`→`z`,`b`.
3. If there are **two or more** tokens and the first is one of
   `der die das den dem des ein eine einen einem einer eines the a an to`, drop that first token (once only).
4. Concatenate the remaining tokens with nothing between them. (`E-Mail`, `e mail`, `email` → `email`;
   `der Hund` → `hund`; `der` → `der`; `to go` → `go`; `guten Morgen` → `gutenmorgen`.)

`umlaut_variant(s) -> key` (build side only): replace `ä ö ü Ä Ö Ü` (precomposed or
base + U+0308) with `ae oe ue` first, then `normalize`. Indexed as an extra key when it differs.
So `Müller` is indexed under `muller` and `mueller`; queries `Müller`/`Muller`/`Mueller` all hit.

The query side only ever calls `normalize(query)`. An empty key means "no query".

`shared/normalize_vectors.json`: `{"normalize":[{"in":"…","out":"…"},…], "umlaut_variant":[{"in":"…","out":"…"},…]}`.

## 2. Dictionary DB (`dict.db`, SQLite, read-only, shipped at `data/src/main/assets/dict.db`)

```sql
PRAGMA page_size = 4096;  -- journal_mode=DELETE, VACUUMed, no WAL files

CREATE TABLE entry(
  id      INTEGER PRIMARY KEY,
  lang    TEXT NOT NULL,     -- 'de' | 'en'
  lemma   TEXT NOT NULL,     -- display form, no article
  pos     TEXT NOT NULL,     -- noun verb adj adv prep conj pron det num intj particle phrase name abbr affix other
  gender  TEXT,              -- m | f | n | pl (primary gender; NULL for non-nouns and for en)
  plural  TEXT,              -- nominative plural, NULL if none/unknown
  genitive TEXT,             -- de nouns: genitive singular
  freq    INTEGER NOT NULL,  -- UNIQUE total order, 1 = most common; equal to id. Entries missing from the
                             -- frequency list come after all known ones, ordered by (length, lemma, id)
  summary TEXT NOT NULL,     -- top <=3 translations joined with ", " (what a result row shows)
  data    TEXT               -- compact JSON, see below; NULL if empty
);

CREATE TABLE sense(
  entry_id INTEGER NOT NULL,
  ord      INTEGER NOT NULL,       -- 0-based, most common sense first
  label    TEXT,                   -- short gloss / usage label, e.g. "building", "colloquial"; may be NULL
  translations TEXT NOT NULL,      -- JSON array of [text, targetEntryId, gender]
                                   --   targetEntryId: entry.id in the other language, 0 if unresolved
                                   --   gender: "m"|"f"|"n"|"pl"|"" (gender of a German noun translation)
  PRIMARY KEY(entry_id, ord)
) WITHOUT ROWID;

CREATE TABLE search_key(         -- ordinary rowid table; rowids are referenced by prefix_top
  key      TEXT NOT NULL,        -- normalize(...) or umlaut_variant(...)
  weight   INTEGER NOT NULL,     -- band * 10000000 + entry.freq   (lower = better), where
                                 --   band 0: kind 0 and entry.freq <= 20000   (lemma of a common entry)
                                 --   band 1: kind 1 and entry.freq <= 20000   (form of a common entry)
                                 --   band 2: everything else (rare entries, multi-word lemmas)
                                 -- so "ging" -> gehen outranks a rare exact lemma "ging". Use `kind`,
                                 -- not the weight, to decide whether a hit is a lemma or a form.
  entry_id INTEGER NOT NULL,
  kind     INTEGER NOT NULL,     -- 0 lemma, 1 inflected form, 2 phrase
  form     TEXT                  -- display text of the matched inflected form (kind 1); NULL for kind 0
                                 -- and kind 2 (the match is the entry's own lemma)
);
CREATE INDEX search_key_idx ON search_key(key, weight);

-- Precomputed answers for "hot" prefixes, so short prefixes never sort a big range.
-- Present for EVERY prefix p (any length >= 1) for which more than 256 search_key rows
-- satisfy key LIKE p || '%'. Absent otherwise (then a range scan sorts <= 256 rows).
CREATE TABLE prefix_top(
  prefix TEXT PRIMARY KEY,
  rows   BLOB NOT NULL           -- up to 50 search_key rowids, uint32 little-endian, best first:
                                 -- all rows with key LIKE prefix||'%', de-duplicated per entry_id
                                 -- (best weight wins), ordered by weight
) WITHOUT ROWID;

-- The finished result list of EVERY prefix of 1-3 characters, so the app can hold them in memory and
-- answer the commonest searches without random reads. Derived from the tables above, nothing new.
CREATE TABLE short_prefix(
  id     INTEGER PRIMARY KEY,    -- dense from 1, ordered by prefix: the app loads it in id ranges
  prefix TEXT NOT NULL,
  hits   TEXT NOT NULL           -- one line per result, best first; tab-separated:
                                 -- entry_id, exact (1|0), lang, lemma, pos, gender, form, summary
);

CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID;
-- keys: schema_version ('1'), build_id (hash of inputs, deterministic), build_date (derived from the
-- newest source dump date, NOT wall clock), sources (JSON array of {name,url,version,license}),
-- license_gpl, license_cc_by_sa (full texts), stats (JSON)
```

Kinds: a multi-word lemma (idiom, phrase) is its own `entry` and its key has `kind=2`; its `pos` is `phrase`
unless the source gives a more specific one (`get up` verb, `guten Morgen` intj). Every sense has at least one
translation; for a German word that Wiktionary only defines, that is the definition trimmed to 90 characters
(unresolved, target 0). A noun whose lemma itself starts with an article (`die Alten`) has `gender` NULL.
Inflected forms and separable-verb split forms (`steht auf`, `aufstehen` ← `stehen … auf`) are `kind=1` keys
pointing at the lemma, with `form` = the display text.

### `entry.data` JSON (all keys optional, omit when empty)

```jsonc
{
  "genders": ["m","n"],                       // only when a noun has more than one
  // German verb
  "verb": {"pres3":"steht auf","pret":"stand auf","pp":"aufgestanden",
           "aux":"sein",                      // "haben" | "sein" | "haben/sein"
           "sep":"auf",                       // separable prefix, omitted if not separable
           "refl":true},                      // omitted if not reflexive
  "conj": {"pres":[ich,du,er,wir,ihr,sie],    // 6 strings each, finite form incl. split prefix ("stehe auf")
           "pret":[…6], "k1":[…6], "k2":[…6],
           "imp":[du, ihr]},
  // German noun declension, forms without article, order nom, gen, dat, acc
  "decl": {"sg":[n,g,d,a], "pl":[n,g,d,a]},
  // adjective / adverb comparison (both languages)
  "comp": ["besser","am besten"],
  // English verb
  "everb": {"s3":"goes","past":"went","pp":"gone","ing":"going"},
  "ex": [["source sentence","translation or null"], …],   // max 3
  "notes": ["…"]
}
```

### Runtime ranking (implemented in `:data`, mirrored by the pipeline's golden-query tool)

```
q = normalize(input)
A = SELECT rowid,* FROM search_key WHERE key = q ORDER BY weight LIMIT 50          -- exact matches, by weight band
B = prefix_top[q] if present
    else SELECT rowid,* FROM search_key WHERE key > q AND key < q || char(0x10FFFF)
         ORDER BY weight LIMIT 200                                                  -- prefix matches, by weight band
result = A then B, de-duplicated by entry_id (first occurrence wins), cut at 50
```

`shared/golden_queries.json`: `[{"q":"ging","top":["de:gehen:verb"], "contains":[…], "note":"…"}, …]` where
`top[i]` must be the i-th result (`lang:lemma:pos`) and every `contains` item must appear in the first 10.

## 3. Grammar content (`app/src/main/assets/grammar.json`)

```jsonc
{"version":1,
 "topics":[{
   "id":"articles",
   "icon":"view_column",               // Material Symbols Rounded name
   "title":"Artikel",                  // short German label
   "hint":"der · die · das",           // one-line teaser for the hub tile
   "sections":[{
     "title":"Bestimmt",               // optional
     "blocks":[
       {"type":"table",
        "cols":[{"label":"m","gender":"m"},{"label":"f","gender":"f"},{"label":"n","gender":"n"},{"label":"pl","gender":"pl"}],
        "rows":[{"label":"Nom","cells":["der","die","das","die"]}, …]},
       {"type":"pairs", "items":[["mit","with"],["nach","after, to"]]},      // de, en
       {"type":"slots", "items":[{"role":"1","text":"Heute"},{"role":"V","text":"gehe"},{"role":"S","text":"ich"},{"role":"…","text":"ins Kino"}], "en":"Today I'm going to the cinema"},
       {"type":"note", "text":"…"}
     ]}]}]}
```

Optional extras: a `table` block may carry `"title"` (a small caption, used where one section stacks
several tables, e.g. Präsens / Präteritum). `slots[].role` is a short free-form tag shown above the slot;
the content uses `1` (first position), `V` (finite verb), `S` (subject), `…` (middle field), `E` (clause-final
part: infinitive, participle, separable prefix), `K` (subordinating conjunction) and `wann`/`wie`/`wo`.

Inline markup inside any cell/text: `[..]` = emphasis (the ending or the part that changes), e.g. `gut[er]`.
`cols[].gender` / `rows[].gender` (optional) colour that axis with the gender palette.

## 4. Design tokens

`design/tokens.json` is the single source. `design/build_tokens.py` (stdlib only, run with `uv run`)
generates `design/tokens.css` and `app/src/main/kotlin/app/wortlaut/ui/theme/Theme.kt` (package
`app.wortlaut.ui.theme`; plain Kotlin objects for colours light+dark, type, spacing, radii, motion, icon
sizes, plus a `WortlautTheme` composable wrapping `MaterialTheme`). Both outputs are committed and carry a
"generated, do not edit" header. Fonts live in `app/src/main/res/font/`, Material Symbols vector drawables
in `app/src/main/res/drawable/ic_<symbol_name>.xml`.

### Runtime tie-break on the typed text (Kotlin only)

If the query contains ä, ö or ü, exact hits whose matched text (the form for kind 1, else the lemma)
equals the trimmed, lower-cased query are moved ahead of the other exact hits, order otherwise
unchanged. So "schön" lists schön before schon. ASCII input is left alone, because "schon", "gruen"
or "strasse" may well be typed by someone without the umlaut at hand. The Python reference ranking
does not do this; the golden file only asserts `contains` for such queries.
