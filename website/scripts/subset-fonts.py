#!/usr/bin/env python3
"""Subset the site's fonts (Mukta, Tiro Devanagari Hindi, Yatra One, Anek) to the characters it uses.

Full Indic font files run to hundreds of KB, which is too heavy for a fast mobile page. This script scans every .ts and .tsx file under src/, keeps only the characters found
there (plus all of printable ASCII and Latin-1 for Latin), and writes small woff2 files to
public/fonts/, the matching @font-face rules to src/styles/fonts.css, and the covered code
points to src/fonts.coverage.json. src/fonts.test.ts fails when copy uses a character that is
not covered, which is the signal to run this again:

    npm run fonts        (needs Python 3 with fonttools and brotli: pip install fonttools brotli)

Shaping stays intact: every OpenType layout feature is kept. When uharfbuzz is installed
(pip install uharfbuzz), each run of Indic text on the page is shaped with HarfBuzz at several
weights, and only the glyphs those runs produce are kept, which makes the Devanagari
file about a tenth of the size. Without uharfbuzz, the subsetter keeps every glyph reachable
from the kept characters (correct for any text, but much larger).
"""

from __future__ import annotations

import io
import json
import pathlib
import re
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

try:
    import uharfbuzz as hb
except ImportError:  # the larger, closure-based subset still renders correctly
    hb = None

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src"
NODE_MODULES = ROOT / "node_modules"
OUT_FONTS = ROOT / "public" / "fonts"
OUT_CSS = SRC / "styles" / "fonts.css"
OUT_COVERAGE = SRC / "fonts.coverage.json"

# All of printable ASCII stays, so new English copy never needs a rerun. Beyond ASCII, only the
# characters the page uses are kept.
LATIN_BASE = set(range(0x20, 0x7F)) | {0xA0}
JOINERS = {0x200C, 0x200D, 0x25CC}

# Anek's weight axis is trimmed to 400..800, which roughly halves the files.
WEIGHT_AXIS = {"wght": (400, 800)}


def indic(lo: int, hi: int):
    return lambda used: {c for c in used if lo <= c <= hi} | JOINERS


def deva(used: set[int]) -> set[int]:
    # The Devanagari files also carry the rupee sign, and the danda used by Bengali and Odia.
    return {c for c in used if 0x0900 <= c <= 0x097F or 0xA8E0 <= c <= 0xA8FF or c == 0x20B9} | JOINERS | {0x0964, 0x0965}


def latin(used: set[int]) -> set[int]:
    return LATIN_BASE | {c for c in used if 0x80 <= c < 0x250 or 0x2000 <= c <= 0x206F}


FS = "@fontsource/"
FSV = "@fontsource-variable/"

# (output name, family, source under node_modules, weight axis or static weight, style, code points to keep)
# Mukta is the body face, Tiro Devanagari Hindi the display face, Yatra One the accent. Anek
# covers the other Indian scripts in the language demo; a face with no text on the page is skipped.
FACES = [
    *[(f"mukta-latin-{w}", "Mukta", f"{FS}mukta/files/mukta-latin-{w}-normal.woff2", w, "normal", latin) for w in (400, 500, 600, 700)],
    *[(f"mukta-devanagari-{w}", "Mukta", f"{FS}mukta/files/mukta-devanagari-{w}-normal.woff2", w, "normal", deva) for w in (400, 500, 600, 700)],
    ("tiro-latin", "Tiro Devanagari Hindi", f"{FS}tiro-devanagari-hindi/files/tiro-devanagari-hindi-latin-400-normal.woff2", 400, "normal", latin),
    ("tiro-latin-italic", "Tiro Devanagari Hindi", f"{FS}tiro-devanagari-hindi/files/tiro-devanagari-hindi-latin-400-italic.woff2", 400, "italic", latin),
    ("tiro-devanagari", "Tiro Devanagari Hindi", f"{FS}tiro-devanagari-hindi/files/tiro-devanagari-hindi-devanagari-400-normal.woff2", 400, "normal", deva),
    ("yatra-latin", "Yatra One", f"{FS}yatra-one/files/yatra-one-latin-400-normal.woff2", 400, "normal", latin),
    ("yatra-devanagari", "Yatra One", f"{FS}yatra-one/files/yatra-one-devanagari-400-normal.woff2", 400, "normal", deva),
    ("anek-bangla", "Anek Bangla Variable", f"{FSV}anek-bangla/files/anek-bangla-bengali-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0980, 0x09FF)),
    ("anek-tamil", "Anek Tamil Variable", f"{FSV}anek-tamil/files/anek-tamil-tamil-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0B80, 0x0BFF)),
    ("anek-telugu", "Anek Telugu Variable", f"{FSV}anek-telugu/files/anek-telugu-telugu-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0C00, 0x0C7F)),
    ("anek-kannada", "Anek Kannada Variable", f"{FSV}anek-kannada/files/anek-kannada-kannada-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0C80, 0x0CFF)),
    ("anek-malayalam", "Anek Malayalam Variable", f"{FSV}anek-malayalam/files/anek-malayalam-malayalam-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0D00, 0x0D7F)),
    ("anek-gujarati", "Anek Gujarati Variable", f"{FSV}anek-gujarati/files/anek-gujarati-gujarati-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0A80, 0x0AFF)),
    ("anek-gurmukhi", "Anek Gurmukhi Variable", f"{FSV}anek-gurmukhi/files/anek-gurmukhi-gurmukhi-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0A00, 0x0A7F)),
    ("anek-odia", "Anek Odia Variable", f"{FSV}anek-odia/files/anek-odia-oriya-wght-normal.woff2", WEIGHT_AXIS, "normal", indic(0x0B00, 0x0B7F)),
]


def source_text() -> str:
    parts: list[str] = []
    for path in sorted(SRC.rglob("*")):
        if path.suffix in {".ts", ".tsx"} and not path.name.endswith(".test.ts") and not path.name.endswith(".test.tsx"):
            parts.append(path.read_text(encoding="utf-8"))
    return "\n".join(parts)


def used_code_points() -> set[int]:
    return {ord(ch) for ch in source_text()}


# Axis positions the page uses. FeatureVariations can swap glyphs by axis position, so shape at
# each and keep the union.
LOCATIONS_WGHT = [{"wght": w} for w in (400, 500, 600, 700)]


def face_runs(wanted: list[int], text: str) -> list[str]:
    """Maximal runs of this face's characters: what the browser shapes with this face."""
    char_class = "[" + "".join(re.escape(chr(c)) for c in sorted(wanted)) + "]+"
    return sorted({m.group(0) for m in re.finditer(char_class, text)})


def shaped_glyphs(source: pathlib.Path, runs: list[str]) -> set[str] | None:
    """Glyph names HarfBuzz touches while shaping each run, at every axis position used."""
    if hb is None:
        return None
    if not runs:
        return set()
    ttf = TTFont(source)
    ttf.flavor = None
    raw = io.BytesIO()
    ttf.save(raw)
    order = ttf.getGlyphOrder()
    face = hb.Face(raw.getvalue())
    hb_font = hb.Font(face)
    axes = {a.axisTag for a in ttf["fvar"].axes} if "fvar" in ttf else set()
    locations = LOCATIONS_WGHT if axes else [{}]
    # Indic shaping builds conjuncts through intermediate glyphs (half forms, reph, pre-base
    # forms) that a later lookup replaces, so the final output alone is not enough: record the
    # buffer after every lookup. Before GSUB starts, the buffer still holds Unicode values.
    ids: set[int] = set()
    for loc in locations:
        if loc:
            hb_font.set_variations(loc)
        for run in runs:
            buf = hb.Buffer()
            buf.add_str(run)
            buf.guess_segment_properties()
            state = {"glyphs": False}

            def on_message(message: str, buf=buf, state=state) -> bool:
                if message.startswith("start table GSUB"):
                    state["glyphs"] = True
                if state["glyphs"]:
                    ids.update(info.codepoint for info in buf.glyph_infos)
                return True

            buf.set_message_func(on_message)
            hb.shape(hb_font, buf)
            ids.update(info.codepoint for info in buf.glyph_infos)
    return {order[i] for i in ids if i < len(order)}


def to_ranges(points: list[int]) -> str:
    ranges: list[str] = []
    start = prev = points[0]
    for cp in points[1:] + [None]:  # type: ignore[list-item]
        if cp is not None and cp == prev + 1:
            prev = cp
            continue
        ranges.append(f"U+{start:04X}" if start == prev else f"U+{start:04X}-{prev:04X}")
        if cp is not None:
            start = prev = cp
    return ", ".join(ranges)


def main() -> int:
    text = source_text()
    used = used_code_points()
    OUT_FONTS.mkdir(parents=True, exist_ok=True)
    css = [
        "/* Generated by scripts/subset-fonts.py. Do not edit by hand: run `npm run fonts`. */",
        "/* Mukta and Anek by Ek Type, Tiro Devanagari Hindi by Tiro Typeworks, Yatra One by Catherine Leigh Schmidt."
        " All SIL Open Font License 1.1 (https://openfontlicense.org). */",
    ]
    coverage: dict[str, dict[str, list]] = {}
    if hb is None:
        print("uharfbuzz is not installed: Indic files keep the full glyph closure and come out much larger")
    for name, family, rel, weight_spec, style, pick in FACES:
        source = NODE_MODULES / rel
        font = TTFont(source)
        cmap = font.getBestCmap()
        wanted = sorted(cp for cp in pick(used) if cp in cmap)
        if set(wanted) <= JOINERS:  # no text in this script on the page
            continue
        options = subset.Options()
        options.flavor = "woff2"
        options.layout_features = ["*"]
        options.name_IDs = ["*"]
        options.name_languages = ["*"]
        options.notdef_outline = True
        options.hinting = False
        options.drop_tables += ["DSIG"]
        # Latin keeps the full closure (ASCII and Latin-1 are kept whole anyway). Indic faces keep
        # exactly the glyphs HarfBuzz shaped for the page's text, when HarfBuzz is available.
        complex_script = "latin" not in name
        runs = face_runs(wanted, text) if complex_script else []
        glyphs = shaped_glyphs(source, runs) if complex_script else None
        if glyphs is not None:
            options.layout_closure = False
        subsetter = subset.Subsetter(options=options)
        if glyphs is not None:
            subsetter.populate(unicodes=wanted, glyphs=sorted(glyphs | {".notdef"}))
        else:
            subsetter.populate(unicodes=wanted)
        subsetter.subset(font)
        if isinstance(weight_spec, dict):
            font = instancer.instantiateVariableFont(font, weight_spec)
            weight = "{} {}".format(*weight_spec["wght"])
        else:
            weight = str(weight_spec)
        out = OUT_FONTS / f"{name}.woff2"
        font.flavor = "woff2"
        font.save(out)
        coverage[name] = {"codepoints": wanted, "runs": runs}
        css.append(
            f"""@font-face {{
  font-family: "{family}";
  font-style: {style};
  font-display: swap;
  font-weight: {weight};
  src: url("/fonts/{name}.woff2") format("woff2");
  unicode-range: {to_ranges(wanted)};
}}"""
        )
        print(f"{out.relative_to(ROOT)}: {len(wanted)} characters, {out.stat().st_size / 1024:.1f} KB")
    OUT_CSS.write_text("\n\n".join(css) + "\n", encoding="utf-8")
    OUT_COVERAGE.write_text(json.dumps(coverage, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    missing = sorted(cp for cp in used if cp > 0x7F and not any(cp in v["codepoints"] for v in coverage.values()))
    # Characters that no face carries (emoji, arrows) fall back to system fonts; list them.
    if missing:
        print("not in any face:", " ".join(f"U+{cp:04X}" for cp in missing))
    return 0


if __name__ == "__main__":
    sys.exit(main())
