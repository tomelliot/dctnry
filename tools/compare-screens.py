# /// script
# requires-python = ">=3.11"
# dependencies = ["pillow"]
# ///
"""Lay each Compose screenshot (Roborazzi) next to the HTML render it implements.

Usage: uv run tools/compare-screens.py     → writes design/compare/<name>-{light,dark}.png
Left: design/screens/<screen>/final-*.png cropped to the app area (no status bar, keyboard, nav pill).
Right: app/src/test/screenshots/<name>-*.png.
"""
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PAIRS = {  # compose name → (design screen, design state, has keyboard)
    "search-typing": ("search", "", True), "search-exact": ("search", "exact", True),
    "search-empty": ("search", "empty", True), "search-none": ("search", "none", True),
    "entry-noun": ("entry", "", False), "entry-verb": ("entry", "verb", False), "entry-en": ("entry", "en", False),
    "reference-verb": ("entry", "ref-verb", False), "reference-noun": ("entry", "ref-noun", False),
    "grammar-hub": ("grammar", "", False), "grammar-topic": ("grammar", "topic", False),
    "grammar-word-order": ("grammar", "topic-mixed", False), "about": ("about", "", False),
}
S = 2  # both sides are 2x
out = ROOT / "design" / "compare"
out.mkdir(exist_ok=True)
for name, (screen, state, kbd) in PAIRS.items():
    for mode in ("light", "dark"):
        shot = ROOT / "app/src/test/screenshots" / f"{name}-{mode}.png"
        ref = ROOT / "design/screens" / screen / f"final-{state + '-' if state else ''}{mode}.png"
        if not shot.exists() or not ref.exists():
            continue
        a = Image.open(ref).convert("RGB")
        a = a.crop((0, 28 * S, a.width, a.height - (24 + (286 if kbd else 0)) * S))
        b = Image.open(shot).convert("RGB")
        canvas = Image.new("RGB", (a.width + b.width + 16, max(a.height, b.height)), (255, 0, 255))
        canvas.paste(a, (0, 0))
        canvas.paste(b, (a.width + 16, 0))
        canvas.save(out / f"{name}-{mode}.png", optimize=True)
        print(f"{name}-{mode}: design {a.size} | compose {b.size}")
