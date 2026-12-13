# Search: critique

Renders: `../screens/search/{a-ledger,b-cards,c-answer}-{typing,empty}-{light,dark}.png`

| Direction | Opinion |
|---|---|
| **A · Ledger** | The result list is itself the dictionary: one line per word, German always in the left column, English always in the right, best hit nearest the thumb. |
| **B · Cards** | The familiar pattern: search on top, each word a roomy two-line card sitting on its language's side. |
| **C · Answer first** | The best hit is almost always the word you meant, so show it as a full glance entry and demote the rest. |

## Round 0: three directions

| | Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted /84 |
|---|---|---|---|---|---|---|---|
| A · Ledger | 4 | 4 | 4 | 3 | 4 | 4 | **81** |
| B · Cards | 2 | 2 | 3 | 3 | 2 | 2 | 49 |
| C · Answer first | 3 | 3 | 3 | 4 | 3 | 3 | 66 |

**A.** Ten words and their translations are readable above the keyboard without a tap; for a query like
"ha" the answer to most plausible intents is already on screen. Because German is always left and English
always right, a mixed list reads as one bilingual table and the edge only has to say which side is the
headword. Best-hit-nearest-the-field puts the likeliest row under the thumb and next to where the eyes are
while typing. Weaknesses seen in the render: English rows start 15dp further left than German rows (no edge
slot), so the German column is ragged; the top hit has no more weight than the tenth; "‹ half" for a form
match is cryptic.

**B.** Six and a half cards fit. The zig-zag of left and right cards does encode language but turns the list
into a pattern to decode; badges ("VERB", "NOMEN") add reading without adding answers. A rounded card with a
coloured side stripe is also the exact "side-tab on a rounded card" cliché Impeccable's detector flags.
Top-anchored field means the thumb crosses the whole screen to reach results. Favourites as chips lose their
translations.

**C.** When the top hit is right, this is the best screen of the three: principal parts and two senses with
zero taps. When it is wrong (and at two typed letters it often is) 170dp are spent on the wrong word, the hero
resizes on every keystroke, and only six alternatives fit. The hero sits at the top, the furthest point from
the thumb.

**Decision: A, with C's idea folded in as a bounded variant**: only when the best row is an *exact* match
does it grow a second line with the grammar facts. No layout jump while a prefix is still ambiguous.

## Round 1: merged winner (`../final/search.html`)

Changes: invisible edge slot on the non-headword side so both text columns sit on the same 27dp inset;
exact-match best row (76dp, title-size lemma, facts line); form matches read `ging → gehen` with the
`arrow_forward` icon; states added for exact match (verb form, noun), swipe-to-remove, no result, first launch.

| Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted |
|---|---|---|---|---|---|---|
| 4 | 4 | 4 | 4 | 4 | 4 | 84 |

Findings from the render:

- P2 · the arrow glyph inside the form hint used a hard-coded 16px size → icon token `sm`.
- P3 · `info` sits close to the favourites mark in the empty state. Left as is: it is out of the thumb zone
  on purpose and never overlaps.
- Checked and kept: the 2dp ink ring on the focused field (the only interactive-state signal on the screen);
  "Kein Treffer" as text (no icon says "nothing found" unambiguously).

## Round 2: audit and polish

- Contrast (computed, `../contrast-report.txt`): row summary text 7.3:1 light / 9.5:1 dark; form hint and
  marks (tertiary) 4.7:1 / 6.1:1; gender articles ≥ 5.2:1 light, ≥ 7.5:1 dark.
- Touch: rows 52dp, clear and grammar buttons 48dp.
- Narrow phone (360×800): eight rows instead of ten, nothing truncates except long summaries (ellipsis by design).
- Micro type raised from 11 to 12sp across the system.

Re-critique of the re-render found nothing significant. Remaining known trade-off: with the best hit at the
bottom, the list reads upward; accepted because the eye is on the field while typing.
