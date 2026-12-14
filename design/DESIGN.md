# dctnry design system

Single source of tokens: [`tokens.json`](tokens.json) → `uv run design/build_tokens.py` →
[`tokens.css`](tokens.css) (mock-ups) and `app/src/main/kotlin/app/wortlaut/ui/theme/Theme.kt` (app).
Canonical component reference: [`final/final.css`](final/final.css) and `final/<screen>.html`.
Information architecture: [`IA.md`](IA.md). Reasoning for every choice: [`critiques/`](critiques/).

## Provenance (Impeccable)

The brief asked for the Impeccable skill. It could not be installed in the build environment: the GitHub
repository was blocked by the session's network policy, and the `impeccable` npm package turned out to be
a launcher for a closed binary that does not contain the skill text in readable form (the binary was not
executed). The methods were therefore applied by hand from the public command documentation at
impeccable.style/docs:

| Artefact | Impeccable command it follows |
|---|---|
| `IA.md` | `shape` (job → boundaries → direction → brief) |
| `critiques/*.md`, round 0 and re-critiques | `critique` (design review, 0–4 scores with reasons, priorities) |
| "audit" paragraphs in the critiques, `contrast-report.txt` | `audit` (contrast, touch targets, theming, narrow screens; P0–P3) |
| `final/*.html` rounds 1–2 | `polish` |
| `tokens.json`, `final/final.css`, this file | `extract` / `document` |

One rule of Impeccable's detector is knowingly broken: it flags coloured side stripes as an AI cliché. Here
the stripe is the brief's language encoding. It is kept honest by three constraints: it is a separate 3dp
bar, never a border on a rounded card; it appears on exactly one side per row and means exactly one thing;
and its only colours are the neutral `edge` and the four gender hues.

## Encoding rules

1. **Language is a side.** German is left: start-aligned text, edge bar at the left. English is right:
   end-aligned text, edge bar at the right. In any row or block that holds both, German is in the left
   column and English in the right column, always; the edge bar marks which of the two is the headword.
   This holds for result rows, entry headers, translation blocks, sense rows, examples, `pairs` blocks,
   and widget rows. Nothing that is not English may be right-aligned next to German text (this is why the
   imperative uses a table and not a pairs block).
2. **Gender is the only hue.** `genderM` blue, `genderF` crimson, `genderN` green, `genderPl` ochre. It
   appears on: the article (`der`, `die`, `das`, plural `die`), the edge bar of a German noun, and gender
   axes in tables (header letter in the hue, column filled with the `…Soft` tint). Non-nouns and English
   use the neutral `edge` colour. Colour is never the only carrier: the article word or the header letter
   always says the same thing.
3. **The accent is ink.** Interactive state (focused field ring, caret, filled favourite star, selected
   slot) uses `accent`, which is the text colour itself, with `accentSoft` as its fill. There is no fifth
   hue on screen, so gender colour never competes with a brand colour.
4. Light and dark follow the system. No dynamic colour.

## Tokens

| Group | Tokens |
|---|---|
| Colour (light / dark) | `bg` `surface` `sunken` `line` `edge` `text` `textSecondary` `textTertiary` `accent` `onAccent` `accentSoft` `scrim` `genderM/F/N/Pl` `genderM/F/N/PlSoft` |
| Type (sp) | `display` 34/40 w700 · `title` 22/28 w600 · `body` 17/24 w400 · `label` 14/20 w500 · `micro` 12/16 w700 +0.05em caps. Weight variants are applied at use (headwords are `body` w600). Tables use `Wort.type.tabular` (`tnum`). |
| Space (dp) | `s1` 4 · `s2` 8 · `s3` 12 · `s4` 16 · `s5` 24 · `s6` 32 · `s7` 48 |
| Radius (dp) | `edge` 2 · `sm` 8 · `md` 14 · `lg` 22 · `full` |
| Size (dp) | `touch` 48 · `row` 52 · `field` 52 · `edgeWidth` 3 · `hairline` 1 |
| Icon (dp) | `sm` 18 · `md` 24 · `lg` 32 |
| Elevation | `e0` flat everywhere · `e1` (3dp) for the dock only while content is scrolled under it |
| Motion | `fast` 150 ms · `base` 180 ms · `slow` 220 ms · easings `enter` (0.05, 0.7, 0.1, 1) · `exit` (0.3, 0, 0.8, 0.15) · `shared` (0.2, 0, 0, 1) |

Contrast is enforced by the generator (it fails the build): text ≥ 7:1, secondary and tertiary text and
every gender hue ≥ 4.5:1 on `bg` and `surface`, gender hue on its own tint ≥ 4.5:1, gender hues ≥ 50° apart
in hue. Current numbers are in [`contrast-report.txt`](contrast-report.txt).

In Kotlin: `Wort.colors.genderM`, `Wort.colors.gender("f")`, `Wort.colors.genderSoft("pl")`,
`Wort.type.body`, `Wort.space.s3`, `Wort.radius.md`, `Wort.size.row`, `Wort.icon.md`, `Wort.motion.enter`,
`WortlautTheme { … }`.

**Font:** Atkinson Hyperlegible Next, variable weight 200–800, SIL OFL 1.1, 115 KB
(`app/src/main/res/font/atkinson_hyperlegible_next.ttf`). Chosen for unambiguous letterforms (I/l/1, rn/m,
clear umlaut dots), full German coverage including ẞ and „“, tabular figures, and its size. It has no `→`
glyph; arrows are always the `arrow_forward` icon.

**Icons:** Material Symbols Rounded, weight 400, optical size 24, unfilled; `FILL 1` only for an active
favourite (`ic_star_fill`). Mock-ups use `assets/material-symbols-rounded.subset.woff2` (built by
`assets/subset_symbols.py` from the drawable list, so the two cannot drift); the app uses
`res/drawable/ic_<name>.xml` (960 viewport, white fill, tinted at use).

| Used for | Icon |
|---|---|
| search field / pill | `search` |
| clear query | `close` |
| grammar hub; link to grammar topic | `menu_book` |
| about | `info` |
| back | `arrow_back` |
| entry reference (tables, examples) | `table_rows` |
| favourite off / on; favourites mark | `star` / `star` filled |
| recents mark | `history` |
| form-of hint | `arrow_forward` |
| swipe to remove | `delete` |
| row disclosure; licence expand | `chevron_right`; `expand_more` / `expand_less` |
| grammar tiles (suggested) | `person` `view_column` `text_format` `explore` `autorenew` `reorder` `stacks` `replay` |
| available, unused in the finals | `balance` `database` `description` `format_quote` `keyboard_arrow_down` `north_west` `swap_horiz` `translate` `widgets` |

`grammar.json` may name any Material Symbols icon; a topic icon without a drawable needs
`ic_<name>.xml` added (and `assets/subset_symbols.py` re-run for the mock-ups).

## Layout grid

- Screen inset `s3` (12). The edge bar sits at the inset; text starts `s3` after the bar. So the German
  text column starts at **27dp** and the English text column ends **27dp** from the right, on every screen.
  Pages without an edge (grammar, about, reference tables) use the same 27dp as plain padding.
- A row that shows only one edge still reserves the 3dp slot on the other side.

## Components

### Dock
Bottom bar, present on every screen. Padding `s2` all round; children separated by `s1`.

| Variant | Content |
|---|---|
| **Search** (home) | text field (flex) · `menu_book` button |
| **Navigation** (all other screens) | `arrow_back` · search pill (flex) · 0–2 action buttons (`table_rows`, `star`) |

- Field: height `field` 52, radius `md`, fill `surface`, 2dp inset ring `accent` (focused is its only state
  on home), leading `search` 24 `textSecondary`, text `title` in `text`, caret `accent` 2dp, trailing
  `close` button (48) only when there is text. Horizontal margin `s1`.
- Pill: same box, fill `sunken`, no ring, only the `search` icon. Tap → Search with empty focused field.
- Buttons: 48×48, icon 24 `text`; active favourite uses the filled star.
- Background `bg`; `e1` shadow only while content can scroll under it (entry, reference, grammar topic,
  about). Never on Search (the list is anchored to it).
- The dock sits directly above the IME (`imePadding`) or the navigation bar.

### Ledger row (result, recent, favourite)
Height `row` 52 (min), horizontal: edge/slot 3 · gap `s3` · content · gap `s3` · slot/edge 3; list inset `s3`.

- German row: `[edge] [headword] ……… [summary, end-aligned] [slot]`, with the type under the headword
- English row: `[slot] [summary, start-aligned] ……… [headword] [edge]`, with the type under the headword, end-aligned
- Edge bar: 3×36, radius `edge`, colour `gender(g)` for German nouns, else `edge`.
- Headword: `body` w600 `text`, single line, max 62% of the row, ellipsis. German nouns are preceded by the
  article in `gender(g)` w600 (`der Hals`).
- Summary: `body` w400 `textSecondary`, single line, ellipsis, takes the remaining width.
- Form match: before the headword, the matched form in `label` `textTertiary` followed by `arrow_forward`
  (18): `ging → gehen`. Gap 6.
- Type: every row has a second line under the headword, on the headword's side, 16 high. It holds the short part of speech (`noun` `verb` `adj` `adv` `name` `interj` …) in `micro` at w400 without tracking, `textTertiary`: the quietest text on the row. The line stays empty for a German noun with an article, because der, die or das already says noun. The empty line keeps all headwords at one height. The two lines together are centred in the row.
- **Best row, exact match only** (the first result when its key equals the query): min height 76; line 1
  as above but headword in `title` and summary in `text`; line 2 starts with the type, styled as above, then the grammar facts in `label` `textSecondary`: nouns
  `die Häuser · des Hauses` (plural article in `genderPl`), verbs `geht · ging · ist gegangen`, adjectives
  `besser · am besten`; edge bar 3×52. English best rows mirror, line 2 end-aligned.
- Pressed state: fill `sunken` across the row (radius `sm`).
- Swipe to remove (recents only): the row slides left revealing a `sunken` strip (radius `sm`, 4dp vertical
  inset) with `delete` (24, `textSecondary`) at the end; release past 40% removes.

### List (Search)
Rows are anchored to the dock and grow upward: the **best result is the bottom row**, next to the field.
Empty query: recents directly above the dock (most recent lowest), then a mark, then favourites, then a
mark. Mark: 28dp high, icon 18 `textTertiary` (`history`, filled `star`) at the 27dp column, hairline `line`
filling the rest. `info` button 48 in the top right corner, `textSecondary`, only in the empty state.
No results: one centred `label` line "Kein Treffer" in `textTertiary` where the best row would be.

### Entry
Scrolling column above a navigation dock (`table_rows` if the entry has reference content, `star`).

1. Header block, top padding `s5`, on the headword's side: edge bar the full height of the block;
   lemma `display` (article in `gender(g)` w600; separable prefix split by a `textTertiary` middle dot:
   `auf·stehen`); meta line `label` `textSecondary`, `s1` below: nouns `die Häuser · des Hauses`, verbs
   `steht auf · stand auf · ist aufgestanden`, adjectives `besser · am besten`, English `noun · houses`.
2. Answer block, `s5` below, on the opposite side with its own edge bar, bottom padding `s5`:
   - English answers (German entry): first translation `display` w600, the next two joined by ", " in
     `title` w400 `textSecondary`.
   - German answers (English entry): one line per translation, each with its own gender edge (3×36 / 3×30)
     and coloured article; first `display` w600 (min height 48), the next two `title` w400
     `textSecondary` (min height 44).
   - Every translation is a link to that entry.
3. Hairline `line`, inset `s3`.
4. Sense rows: min height `touch` 48, padding 6 vertical, 27dp columns, gap `s4`. German entry: label
   (`label` `textTertiary`, max 42%) left, translations (`body`, end-aligned) right. English entry mirrored,
   German translations with coloured articles (w500). Each translation is its own tap target.

The glance layer (1 + 2) ends at about 230dp for a one-line lemma, 310dp for a three-line lemma on a
360dp-wide screen.

### Entry reference
Pushed page, navigation dock with `star`. Header: edge + lemma in `title` (same side rule). Then, in this
order and only if present: conjugation or declension tables, examples, grammar link.

- Example: German sentence `body` with a neutral left edge; English beneath, `textSecondary`, end-aligned
  with a right edge; `s3` between examples.
- Grammar link: 56dp row between hairlines, `menu_book` · topic title w600 · `chevron_right`.

### Table (reference and grammar)
Fixed layout, full width of the 27dp column. Row height 40, header row 32, cell padding `s3` horizontal,
start-aligned, `Wort.type.tabular`. Row header column 52dp (76dp for person labels such as `er·sie·es`),
`label` `textTertiary`. Column header `label` w700 `textSecondary`. A column with a gender: header letter
in `gender(g)`, whole column filled with `genderSoft(g)`. `[..]` emphasis renders w700. Section title above
a table: `label` `textSecondary`, `s5` above, `s2` below.

### Grammar blocks
- `table`: as above.
- `pairs`: two columns, rows min 36: German `body` w600 left, English `body` `textSecondary` end-aligned.
- `slots`: a row of cells (2dp gaps, outer corners `sm`), fill `surface`, padding `s2`×`s3`; role in
  `micro` `textTertiary` above the text; the verb slot (`role == "V"`) is filled `accentSoft` with w700
  text. The English line beneath is `label` `textSecondary`, end-aligned.
- `note`: `label` w400 `textSecondary`, `s3` above.

### Grammar hub
2×4 grid anchored above the dock, in the 27dp column, hairline `line` between cells and above the grid.
Tile height 116: icon `lg` 32 at the top, title `body` w600 single line, hint `label` `textSecondary`
single line. No screen title. Topic page: title in `title` at `s5` from the top, then sections.

### About
Title `title` "dctnry"; subtitle `label` `textSecondary`: build date · entry count · DB size. Source row:
min 60, hairline above: name `body` w600 with version in `label` beneath; licence short name end-aligned in
`label` `textSecondary`. "Lizenztexte" section: one 60dp row per licence with `expand_more`; expanded text
is `label` w400 `textSecondary` with bold headings, in place.

### Widget (Glance)
System font (RemoteViews cannot use the bundled font); colours from the same tokens via day/night
`ColorProvider`s.

- 4×1: bar 56dp high, corner 28, fill `surface`; `search` 24 `textSecondary` at 18dp; `menu_book` button
  48 at the end. Tap bar → Search focused; tap `menu_book` → grammar hub.
- 4×2: container corner `lg` 22, fill `bg`, padding 8; three recents rows (44dp, padding 10, 16sp w600
  headword, 14sp `textSecondary` summary, edge 3×20, same German-left / English-right rule, most recent
  nearest the bar); then the bar at 48dp, corner 16, fill `surface`. Tap row → that entry.

## Motion

All durations and easings are tokens. Nothing blocks input: the search field stays focused and editable
during every transition that starts or ends on Search.

| Transition | Spec |
|---|---|
| Typing → results | none. Rows swap in place with no animation; animating 50 rows per keystroke costs frames and delays reading. |
| Result row → Entry | **Shared element:** the row's headword text (article + lemma) moves to the entry header and scales `body` w600 → `display` w700; the edge bar moves and grows with it (shared bounds). `slow` 220 ms, `shared` easing. The rest of the entry fades in over `fast` 150 ms with `enter`, starting at 70 ms; the list fades out over `fast` with `exit`. The dock cross-fades field → pill in place over `fast`; the keyboard hides. |
| Entry → back | the same in reverse, `base` 180 ms. |
| Entry → Entry (translation tap) | outgoing content fades out `fast` / `exit`; incoming header slides in 24dp from its language's side and fades in, `base` / `enter`. |
| Entry → Reference, hub → topic, Search → hub / about | incoming page fades in and rises 16dp, `base` / `enter`; outgoing fades out `fast` / `exit`. The dock does not move. |
| Favourite toggle | star fill cross-fades over `fast`; no bounce. |
| Swipe to remove | row follows the finger; on release it slides out over `fast` / `exit` and the rows above close the gap over `base` / `shared`. |
| Licence expand | height animates over `base` / `shared`. |

## Implementation notes for Compose

- **Reversed list.** Search is `LazyColumn(reverseLayout = true)` with the best result as item 0, so it is
  glued to the dock and stays put when the IME resizes. Emit sections in the order: results, or recents
  then `history` mark then favourites then `star` mark. Give every item a stable `key` (entry id; marks
  get constant keys).
- **Ledger row.** One `Row`: `Edge`/`Spacer(3.dp)`, headword `Text(maxLines = 1)` with
  `Modifier.weight(1f, fill = false)` capped at 62% (`widthIn(max = …)`), summary
  `Text(Modifier.weight(1f), textAlign = End or Start)`, then the other slot. English rows are the same
  composable with the children order flipped; do not rely on `LayoutDirection.Rtl` (it would also mirror
  icons and text shaping).
- **Article colour.** Build the headword as one `AnnotatedString` (article span in `gender(g)`) so it is a
  single text node; that node is the shared element.
- **Shared element.** Wrap navigation in `SharedTransitionLayout`; use `sharedBounds` on the headword text
  with key `"hw-$entryId"` and `sharedElement` on the edge bar with `"edge-$entryId"`, `boundsTransform =
  tween(WortMotion.slow, easing = WortMotion.shared)`, and a text-scale resize mode so the text scales
  instead of re-wrapping mid-flight. A translation tap has no shared element (the target word is not the
  same node).
- **Dock.** Keep a single dock composable above the nav host so it does not participate in page
  transitions; switch its content with `AnimatedContent` (fade, `fast`). `Modifier.imePadding()` on Search
  only.
- **Edge heights.** Entry header edge uses `Modifier.height(IntrinsicSize.Min)` on the row plus
  `fillMaxHeight()` on the bar. In lazy rows use the fixed heights (28, 52) to avoid intrinsic measurement.
- **Tables.** Fixed columns: `Row` of `Box(Modifier.weight(1f))` cells; draw gender tints once per column
  behind the rows (a `Row` of tinted boxes under a `Column` of text rows), not per cell, so there are no
  hairline seams between rows.
- **`[..]` markup.** Parse to an `AnnotatedString` with a w700 span once when the grammar JSON is loaded,
  not during composition.
- **Font weights.** `WortFontFamily` maps 400/500/600/700 onto the variable `wght` axis; only those four
  are used.
- **Glance.** No custom font, no shared elements, no hairlines thinner than 1dp. Edge bars are
  `Box(GlanceModifier.width(3.dp).height(20.dp).background(…))`. `cornerRadius` needs API 31+, which the
  target device has. Icons are `Image(ImageProvider(R.drawable.ic_…), colorFilter = ColorFilter.tint(…))`.
  English rows flip child order, as in the app.
- **Screenshot comparison.** `final-light.png` / `final-dark.png` per screen are rendered at 412×915 dp,
  2×; the Search finals include a keyboard placeholder of 286dp plus a 24dp navigation area, which a
  Roborazzi capture will not have: compare the area above the dock, or capture with an equivalent bottom
  inset.

## Final screens

| | Light | Dark |
|---|---|---|
| Search, typing | ![](screens/search/final-light.png) | ![](screens/search/final-dark.png) |
| Search, exact match | ![](screens/search/final-exact-light.png) | ![](screens/search/final-exact-noun-dark.png) |
| Search, empty | ![](screens/search/final-empty-light.png) | ![](screens/search/final-empty-dark.png) |
| Entry, noun | ![](screens/entry/final-light.png) | ![](screens/entry/final-dark.png) |
| Entry, verb | ![](screens/entry/final-verb-light.png) | ![](screens/entry/final-verb-dark.png) |
| Entry, English | ![](screens/entry/final-en-light.png) | ![](screens/entry/final-en-dark.png) |
| Reference, verb | ![](screens/entry/final-ref-verb-light.png) | ![](screens/entry/final-ref-verb-dark.png) |
| Reference, noun | ![](screens/entry/final-ref-noun-light.png) | ![](screens/entry/final-ref-noun-dark.png) |
| Grammar hub | ![](screens/grammar/final-light.png) | ![](screens/grammar/final-dark.png) |
| Grammar topic, gender axis | ![](screens/grammar/final-topic-light.png) | ![](screens/grammar/final-topic-dark.png) |
| Grammar topic, slots and pairs | ![](screens/grammar/final-topic-mixed-light.png) | ![](screens/grammar/final-topic-mixed-dark.png) |
| About | ![](screens/about/final-light.png) | ![](screens/about/final-licence-dark.png) |
| Widget | ![](screens/widget/final-light.png) | ![](screens/widget/final-dark.png) |

Other states (`swipe`, `none`, `first`, `adj`, `long`) and all three round-0 directions per screen are in
`screens/<screen>/`. Re-render everything with `node design/render.mjs`.
