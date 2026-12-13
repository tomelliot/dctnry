# About / licences: critique

Renders: `../screens/about/{a-colophon,b-cards,c-licence}-about-{light,dark}.png`

| Direction | Opinion |
|---|---|
| **A · Colophon** | The last page of a book: one ledger of sources (what, version, licence), licence texts one tap away. |
| **B · Source cards** | Each source is an object with a description and a licence badge, so attribution reads as credit, not small print. |
| **C · Licence first** | The legal obligation is the point of the screen, so the licence text leads and the sources are footnotes. |

| | Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted /84 |
|---|---|---|---|---|---|---|---|
| A · Colophon | 4 | 3 | n/a | 4 | 4 | 4 | **79** (of 84, encoding counted as 4) |
| B · Source cards | 3 | 3 | n/a | 3 | 2 | 2 | 64 |
| C · Licence first | 2 | 3 | n/a | 2 | 3 | 3 | 58 |

Language/gender encoding does not apply here (no dictionary content); the neutral 4 keeps totals comparable.

**A.** Name left, licence right, version beneath: the same two-column ledger as everything else, six sources
in 390dp, and "which licence covers this" is answered without a tap. **B** spends a card and a sentence per
source to say the same thing and introduces a pill badge used nowhere else. **C** makes the screen a reading
view for a 5,000-word licence nobody opens the screen to read, and pushes "what is in this build" into a
footnote.

**Decision: A; from C, the licence text typography (label size, regular weight, bold headings) for the
expanded state.**

## Rounds 1 and 2 (`../final/about.html`)

Round 1: licences expand in place under their row (`expand_more`/`expand_less`), all four licences listed
(GPL, CC BY-SA, OFL, Apache); the subtitle carries build date, entry count and DB size from the `meta` table.
Round 2 audit: rows 60dp; body copy of the licence text is 14sp secondary at 7.3:1 / 9.5:1; the date digits use
the font's slashed zero, which is slightly busy in "2026-12-01" but unambiguous, kept. Nothing significant
left.
