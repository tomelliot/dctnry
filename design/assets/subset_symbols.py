"""Subset Material Symbols Rounded (variable) to the icons the app uses.

Usage: uv run --with fonttools --with brotli python design/assets/subset_symbols.py <full MaterialSymbolsRounded woff2>
The icon list is derived from app/src/main/res/drawable/ic_*.xml, so mock-ups and app share one set.
"""
import os, sys
from fontTools.ttLib import TTFont
from fontTools import subset

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
names = sorted({f[3:-4].removesuffix("_fill") for f in os.listdir(ROOT + "/app/src/main/res/drawable") if f.startswith("ic_") and f.endswith(".xml")})
font = TTFont(sys.argv[1])
order, cmap = set(font.getGlyphOrder()), font.getBestCmap()
skipped = [n for n in names if n not in order]  # drawables that are not Material Symbols (launcher art etc.)
names = [n for n in names if n in order]
if skipped:
    print("not symbols, skipped:", skipped)
opt = subset.Options()
opt.layout_closure = False  # keep only ligatures whose result glyph we ask for
opt.layout_features = ["*"]
opt.glyph_names = True
opt.notdef_outline = True
glyphs = [cmap[ord(c)] for c in set("".join(names)) if ord(c) in cmap] + names
s = subset.Subsetter(opt)
s.populate(glyphs=glyphs)
s.subset(font)
font.flavor = "woff2"
out = ROOT + "/design/assets/material-symbols-rounded.subset.woff2"
font.save(out)
open(ROOT + "/design/assets/icons.txt", "w").write("\n".join(names) + "\n")
print(len(names), "icons,", os.path.getsize(out), "bytes")
