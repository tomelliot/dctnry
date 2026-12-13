# Grammar hub and topic: critique

Renders: `../screens/grammar/{a-grid,b-index,c-scroll}-{hub,topic}-{light,dark}.png`

| Direction | Opinion |
|---|---|
| **A · Icon grid** | Eight big tiles you hit by position, not by reading; on topic pages the gender axis is a tinted column. |
| **B · Index** | A book's table of contents: one dense line per topic, anchored to the bottom under the thumb; tables stay plain. |
| **C · One scroll** | No hub at all: grammar opens directly in the tables, an icon rail jumps between topics. |

## Round 0

| | Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted /84 |
|---|---|---|---|---|---|---|---|
| A · Icon grid | 4 | 3 | 4 | 3 | 3 | 3 | **73** |
| B · Index | 3 | 4 | 2 | 3 | 4 | 4 | 67 |
| C · One scroll | 3 | 3 | 3 | 2 | 2 | 3 | 58 |

**A.** The tinted columns make "which gender am I in" answerable without reading the header; this is the
clearest gender encoding in the whole project. Hub tiles are large and learnable by position. Weaknesses:
the grid hangs from the top, so the first row is the furthest reach; table columns have different widths in
each of the three tables on the page (auto layout), which makes the eye re-find `f` every time.

**B.** Bottom-anchored list is the best reach, and it looks like the search ledger. But the brief asks for
an icon-led grid, the icons shrink to bullets, and zebra-striped tables with gender only in the header
letters are the weakest encoding of the three.

**C.** Zero taps to the first table is attractive. The rail fails the "icon only where unambiguous" rule:
nobody can tell adjective endings from prepositions by glyph alone, and with no labels there is no hub to
learn them from. Colouring only the first table's cells by gender made the colour look like decoration.

**Decision: A's grid and tinted columns, B's bottom anchoring.**

## Round 1: merged winner (`../final/grammar.html`)

Changes: grid anchored above the dock (four rows of 116dp; the top row is now at mid-screen); fixed table
layout so every table on a page shares column positions; second topic state covering the other block types:
`slots` (sentence positions, the verb slot filled with `accentSoft`), `pairs` (German left bold, English
right), `note`.

| Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted |
|---|---|---|---|---|---|---|
| 4 | 4 | 4 | 3 | 4 | 3 | 80 |

Findings from the render:

- P2 · the "Grammatik" title floated alone in the empty upper half and said nothing the tiles do not →
  removed.
- P3 · "Plural & n-Deklination" fills its tile width exactly; titles are single-line with ellipsis, so the
  grammar content should keep titles ≤ 22 characters.

## Round 2: audit and polish

- Text on gender tints ≥ 11.6:1 in both themes; header letters on their tint ≥ 4.75:1.
- At 360dp wide the four-gender table still fits with 12dp cell padding (tightest cell: "keinem").
- Tiles are 116dp tall and half the screen wide; no touch target concerns.

Re-critique after the title removal: hierarchy 4, restraint 4 (84/84 on the weighted scale would overstate
it; the upper half of the hub is simply empty by choice). Nothing significant left.
