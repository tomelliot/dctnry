# Entry: critique

Renders: `../screens/entry/{a-editorial,b-cards,c-facing}-{noun,verb,en}-{light,dark}.png`

| Direction | Opinion |
|---|---|
| **A · Editorial** | One flat typographic column: headword on its side, the answer on the other, then every sense as a line; depth comes from type size, not boxes. |
| **B · Card stack** | Each layer of the hierarchy is a card, and the reference layer expands in place instead of leaving the screen. |
| **C · Facing pages** | The screen is a bilingual spread: German in the left half, English in the right half, reference behind a tab strip in the thumb zone. |

## Round 0

| | Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted /84 |
|---|---|---|---|---|---|---|---|
| A · Editorial | 3 | 3 | 4 | 4 | 4 | 3 | **72** |
| B · Card stack | 3 | 2 | 2 | 3 | 2 | 2 | 51 |
| C · Facing pages | 4 | 3 | 3 | 2 | 3 | 3 | 66 |

**A.** Lemma, coloured article, plural and genitive, then the translations on the right edge: the whole
glance layer ends at 215dp. Senses are single lines, label left, translation right, so the detail layer is
visible without a tap. Weaknesses: the answer (22sp) is visibly smaller than the word the user just typed
(34sp), which is backwards; the labelled facts block repeats what the meta line already says (plural and
genitive appear twice); sense numbers carry no information.

**B.** Translation chips are easy to hit, and the accordion keeps the reference layer on the same screen.
But the English translations sit inside the German card on the German edge, so the side rule is broken in
the most important place; the cards add four outlines and two headings ("BEDEUTUNGEN") before any content;
five senses no longer fit above the fold; long tables inside an accordion inside a scroll is the wrong
container for a conjugation table.

**C.** "das Haus | house" at the same size on the same line is the fastest glance of the three. It falls
apart with real data: "aufstehen | to get up" already touches the fold, German translations wrap after two
words in a half column (English entry), and a three-way tab strip must hide or disable itself for the many
entries that have no tables.

**Decision: A, with C's equal-size answer.** Reference stays a pushed page behind one dock icon.

## Round 1: merged winner (`../final/entry.html`)

Changes: first translation at display size (34sp, weight 600), the next two at title size; facts block and
sense numbers removed (the meta line carries plural · genitive, principal parts, or comparison); edge slots
so sense rows share the ledger's 27dp columns; English entries mirror exactly, each German translation with
its own gender edge; reference page designed (conjugation, declension with gender-tinted Singular/Plural
columns, examples as left-edge German / right-edge English pairs, link to the grammar topic); states for
adjective and a 29-letter lemma.

| Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted |
|---|---|---|---|---|---|---|
| 4 | 3 | 4 | 4 | 4 | 4 | 79 |

Speed stays at 3: translations (the tappable links) are in the top half, away from the thumb. Accepted:
the glance layer must be where the eye lands, and following a translation is the rarer action.

Findings from the render:

- P2 · Imperative forms used the German/English "pairs" block with `du`/`ihr` on the right, which reads as
  "English" under the side rule → replaced by a two-row table.
- P3 · the lower half of a short entry is empty. Left empty: filling it with the reference layer would
  break "one tap further", and the answer is already given.

## Round 2: audit and polish

- 29-letter lemma wraps to two lines (three at 360dp wide) and the answer is still above the fold.
- Touch: sense rows 48dp, dock buttons 48dp.
- Declension tints: text on tint ≥ 11.6:1, gender header on its tint ≥ 4.75:1.
- Dock gets its e1 shadow only while content is scrolled under it.

Re-critique of the re-render found nothing significant.
