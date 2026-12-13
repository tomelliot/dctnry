# Widget: critique

Renders: `../screens/widget/{a-pill,b-block,c-bare}-widget-{light,dark}.png` (4×1 and 4×2 on a stand-in launcher)

All three are drawn within Glance's limits: system font, solid fills, one corner radius per container,
rows and columns only.

| Direction | Opinion |
|---|---|
| **A · Dock on the home screen** | The widget is the app's search dock lifted onto the launcher; the large size stacks the last three ledger rows on top of it. |
| **B · App tile** | A labelled block that announces itself as the dictionary, recents as chips. |
| **C · Bare line** | No container: a glyph and a rule drawn on the wallpaper, recents as plain words. |

| | Glance | Speed | Encoding | Hierarchy | System | Restraint | Weighted /84 |
|---|---|---|---|---|---|---|---|
| A · Dock | 4 | 4 | 4 | 4 | 4 | 3 | **83** |
| B · App tile | 2 | 3 | 2 | 3 | 2 | 2 | 50 |
| C · Bare line | 2 | 4 | 2 | 2 | 2 | 4 | 54 |

**A.** The large size answers "what did that word mean again" on the home screen without opening the app:
lemma, gender and translation are all there. It is recognisably the app. **B** shows recents without their
translations, so every one costs a tap, and spends its strongest contrast on the app's name. **C** is the
most restrained but depends on the wallpaper for contrast (the gender edge all but disappears on the mock
wallpaper) and gives recents no translations either.

**Decision: A.**

## Rounds 1 and 2 (`../final/widget.html`)

Round 1: rows get the edge slot so columns match the app; order matches the app (most recent nearest the
bar); inner bar radius 16 so it nests inside the 22dp container. Round 2 audit: row text set to 16/14sp
system font (was 15/14, off-scale); rows 44dp (the brief's minimum), bar 56dp / 48dp; grammar button 48dp.
Light and dark both keep the widget's own surface, so wallpaper contrast is irrelevant. Nothing significant
left.
