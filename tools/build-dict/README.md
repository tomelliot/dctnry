# build-dict

Builds `dict.db`, the read-only SQLite dictionary that ships in the Wortlaut APK
(`data/src/main/assets/dict.db`, git-ignored). Schema, normalisation and ranking are specified in
[`docs/CONTRACTS.md`](../../docs/CONTRACTS.md); the numbers of the current build are in [`REPORT.md`](REPORT.md).

```bash
cd tools/build-dict
```

```bash
uv run build-dict all
```

That is download → parse → build → report. Needs `uv`, Python 3.13, about 1 GB of disk for the
cache and roughly 6 minutes on 4 cores (download time aside).

## Stages

| command | does | output | time |
|---|---|---|---|
| `uv run build-dict download` | fetches the seven source files, checks them against `sources.lock.json` | `cache/*` | network |
| `uv run build-dict parse` | streams each dump into a small JSONL (4 processes) | `cache/stage/*.jsonl` (~250 MB) | ~2 min |
| `uv run build-dict build` | merges, ranks, writes the DB and copies it into the app | `out/dict.db`, `data/src/main/assets/dict.db` | ~2 min, ~4 GB RAM |
| `uv run build-dict report` | statistics and host-side timings | `REPORT.md` | ~10 s |
| `uv run build-dict verify-determinism` | builds twice in separate processes, compares sha256 | | ~4 min |
| `uv run build-dict query ging "steht auf"` | runs the runtime ranking | | |
| `uv run build-dict show Haus` | prints entries with senses and grammar | | |

`uv run pytest` checks the normaliser against `shared/normalize_vectors.json`, the ranking against
`shared/golden_queries.json` and the schema invariants on the built DB. `uv run pytest -m slow` adds the
determinism rebuild.

## Sources and pinning

`sources.lock.json` records URL, size, sha256 and version of every input. The kaikki.org URLs are
overwritten with every new Wiktionary dump, so a fresh machine may be served newer files; `download`
then stops with a hash mismatch. `uv run build-dict download --update` moves the pins (and changes the DB).
Same inputs give a byte-identical DB (given the same SQLite library version): nothing depends on the
clock, `build_date` is the newest source date and `build_id` is a hash of the input hashes.

Downloaded files are treated as data only: gzip/xz streams are JSON- or XML-decoded, never extracted or executed.

## What the merge does

- **Wiktionary is authoritative** for lemmas, POS, gender, plural, genitive, declension, conjugation,
  comparison and examples (English Wiktionary's German entries; German Wiktionary fills gaps).
- **Translations** of German words come from English Wiktionary glosses (split into short equivalents,
  the parenthetical becomes the sense label), then German Wiktionary's translation tables, then FreeDict.
  English words use Wiktionary translation tables, German glosses turned round, then FreeDict.
  Translations are de-duplicated per sense, and supplementary sources only add what an entry lacks.
- **Inflected-form pages** and inflection tables become `kind=1` search keys, not entries. FreeDict
  headwords that are inflected forms are skipped.
- **FreeDict-only entries** are kept for German words and phrases up to three words, and English single
  words. The ~217k English multi-word headwords of the reversed Ding list (technical compounds) are left out.
- **Entries without a translation are dropped.** A German word whose only glosses are definitions keeps
  the first one, trimmed to 90 characters, as its translation.
- **Frequency** (FrequencyWords 2018, OpenSubtitles): an entry's score is the corpus count of its lemma
  plus its inflected forms; homographs share a count and are ordered by how common the word is that
  translates straight back to them. `freq` (= `id`) is the resulting total order across both languages.
  English senses are re-ordered so that the meaning confirmed by a frequent German word comes first.
- **Weights**: band 0 lemmas of the 20,000 most frequent entries, band 1 their inflected forms, band 2
  everything else. So `ging` finds gehen before the English dialect noun "ging".
