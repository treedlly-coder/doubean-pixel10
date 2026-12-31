"""Check the fixed light/dark Compose palettes, excluding device-supplied dynamic colors."""
from pathlib import Path
import re

source = (Path(__file__).resolve().parents[1] / "app/src/main/java/com/github/"
          "bumblebee202111/doubean/core/theme/Color.kt").read_text()
colors = dict(re.findall(r'val (\w+) = Color\(0xFF([0-9A-F]{6})\)', source))
assert colors["DoubanGreen"] == "00B51D" and colors["SoyYellow"] == "F9C84B"


def luminance(hexcode):
    rgb = [v / 255 for v in bytes.fromhex(hexcode)]
    linear = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055)**2.4 for v in rgb]
    return sum(v * w for v, w in zip(linear, (0.2126, 0.7152, 0.0722)))


def check(foreground, background, minimum=4.5):
    a, b = sorted(map(luminance, (palette[foreground], palette[background])))
    ratio = (b + 0.05) / (a + 0.05)
    assert ratio >= minimum, (mode, foreground, background, ratio)
    checked.append(ratio)


for mode in ("Light", "Dark"):
    palette = {name.removesuffix(mode): color for name, color in colors.items() if name.endswith(mode)}
    block = source.split(f"val {mode}DoubeanExtendedColors = DoubeanExtendedColors(")[1].split("\n)")[0]
    palette.update(ratingBadge=colors["SoyYellow"], onRatingBadge=colors["Roast"])
    for field, literal, ref in re.findall(r'(\w+) = (?:Color\(0xFF([0-9A-F]{6})\)|(\w+)),', block):
        palette[field] = literal or colors[ref]
    palette.setdefault("starInk", palette["ratingStar"])
    checked = []
    for role in ("Primary", "Secondary", "Tertiary", "Error", "Surface", "SurfaceVariant",
                 "PrimaryContainer", "SecondaryContainer", "TertiaryContainer", "ErrorContainer",
                 "RatingBadge"):
        check("on" + role, role[0].lower() + role[1:])
    for surface in ("surface", "surfaceContainerHigh", "surfaceContainerHighest",
                    "primaryContainer", "secondaryContainer", "tertiaryContainer"):
        check("onSurface", surface)
        check("primary", surface)
        check("onSurfaceVariant", surface)
        check("ratingStar", surface, 3)
    check("starInk", "surface")
    print(f"{mode}: {len(checked)} palette contrast checks passed")
