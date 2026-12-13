# Wortlaut: information architecture

Method: Impeccable `shape` (job → boundaries → direction → brief), done by hand from the public command
documentation at impeccable.style/docs because the skill text itself could not be installed here
(see DESIGN.md, "Provenance"). This is the confirmed brief the mock-ups were built from.

## Job

One person, mid-reading or mid-conversation, hits a word they don't know. Phone comes out, word goes in,
meaning is understood, phone goes away. Target: about two seconds. Everything that is not that lookup
(grammar tables, licences) must cost the lookup nothing.

## Boundaries

- One activity, four destinations, no tabs, no drawer, no settings.
- Text only for dictionary content. Navigation is icons.
- Language is encoded by side (German left, English right) everywhere; gender is the only hue.
- No pronunciation, no audio, no network.

## Navigation model

```
                    ┌────────────┐  menu_book   ┌─────────────┐  tile   ┌───────────────┐
 launch / widget ──▶│   Search   │─────────────▶│ Grammar hub │────────▶│ Grammar topic │
                    │  (home)    │◀─── back ────│             │◀─ back ─│               │
                    └─────┬──────┘              └─────────────┘         └───────▲───────┘
                 row tap  │   ▲ back / dock tap                                │ menu_book
                          ▼   │                                                │ (related topic)
                    ┌────────────┐  table_rows  ┌──────────────────────┐       │
                    │   Entry    │─────────────▶│ Entry reference      │───────┘
                    │            │◀─── back ────│ (tables, examples)   │
                    └─────┬──────┘              └──────────────────────┘
        translation tap   │  (pushes another Entry; back returns)
                          ▼
                       Entry …
 Search ── info ──▶ About / licences
```

- **Search is home and is the only root.** Back from anywhere eventually lands on it with the field focused.
- **The dock** is the one persistent element: a bar in the thumb zone at the bottom of every screen.
  On Search it is the live text field (keyboard up) plus the grammar icon. On every other screen it is
  `back · search pill · screen action`: tapping the pill returns to Search with an empty focused field,
  so a new lookup is always exactly one tap away, from any depth.
- **About** is behind an `info` icon in the top corner of the empty Search state: out of the thumb zone on
  purpose, it is opened perhaps once.
- Depth is at most three pushes for a lookup (Search → Entry → Reference) and the answer is expected at
  depth zero (the result row) or one (the entry's first screenful).

## What lives where

| Destination | Contains | Does not contain |
|---|---|---|
| Search, empty | favourites, recents (max 30, swipe to remove), `info` | any chrome above the list |
| Search, typing | up to 50 ranked rows, both languages mixed; each row already shows lemma, gender, top translations, and the matched form when the hit came via an inflection | language toggle, filters |
| Entry | glance + detail layers (below) | full tables |
| Entry reference | conjugation / declension tables, examples, link to the related grammar topic | senses |
| Grammar hub | eight topic tiles | prose |
| Grammar topic | sections of table / pairs / slots / note blocks | |
| About | sources with version and licence, expandable licence texts, build id | settings |
| Widget | search bar → focused Search; large size adds the last three recents → their entries | |

## Entry hierarchy

1. **Glance** (always above the fold, no scrolling, readable in under a second):
   article + lemma (article in gender colour), plural, part of speech; the top 1–3 translations at the
   largest size on the opposite language side.
2. **Detail** (same screen, directly below, no tap needed if it fits, otherwise a scroll):
   every sense as one row: usage label on the headword's side, translations on the other side;
   then the grammar facts line: genitive for nouns; Präteritum, Partizip II, auxiliary and separable
   prefix for verbs; comparative and superlative for adjectives.
3. **Reference** (one tap, `table_rows` in the dock): full conjugation or declension tables, examples,
   and a `menu_book` link to the grammar topic that explains the pattern.

Translations are links: tapping one pushes that word's entry, mirrored to the other side.

## States that must be designed

Search: empty with nothing stored (first launch) · empty with recents/favourites · typing with results ·
typing with a form match · no results. Entry: German noun · German verb · English entry · long sense list.
Reference: verb conjugation · noun declension. Grammar: hub · topic with gender axis. About. Widget: 4×1, 4×2.
