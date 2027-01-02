"""Reproducible offline shelf snapshots for a clean 1.0.0 benchmark emulator.

Usage: python3 tools/bench100_media.py OUT [--day <device LocalDate.toEpochDay()>]
The contents of OUT go under the app's cache directory before first launch.
No external media, web responses or account information are used.
"""

import argparse
import datetime
import hashlib
import json
import math
from pathlib import Path
import struct
import zlib


def chunk(kind, payload):
    body = kind + payload
    return struct.pack(">I", len(payload)) + body + struct.pack(">I", zlib.crc32(body))


def tiles(seed):
    """Create independent 600x900 RGB test rasters, including a visible load marker."""
    w, h = 600, 900
    colors = [bytes((30 + (seed * 13 + j * 47) % 145,
                     60 + (seed * 29 + j * 23) % 178,
                     55 + (seed * 41 + j * 31) % 195)) for j in range(32)]
    rows = bytearray()
    for y in range(h):
        a = (seed * 17 + y // 2) % w
        b = (seed * 31 - y) % w
        x1, x2 = sorted((a, b))
        line = (colors[(y // 90) % 32] * x1 +
                colors[(y // 47 + 7) % 32] * (x2 - x1) +
                colors[(y // 125 + 12) % 32] * (w - x2))
        # A solid pink circle distinguishes an actual decoded image from the fallback icon.
        dy = y - h // 2
        if abs(dy) < 112:
            dx = math.isqrt(112**2 - dy**2)
            line = line[:3*(300-dx)] + bytes.fromhex("ea2876") * (2*dx) + line[3*(300+dx):]
        rows.append(0)
        rows.extend(line)
    header = struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) +
            chunk(b"IDAT", zlib.compress(rows, 3)) + chunk(b"IEND", b""))


def generate(out, day):
    out.mkdir(parents=True, exist_ok=True)
    if any(out.iterdir()):
        raise ValueError("Provide a fresh, empty fixture directory.")
    # Coil 3.7.0 singletonDiskCache, DiskLruCache and RealDiskCache use a two-file
    # journal. NetworkFetcher reads manually cached data with zero-length metadata.
    cache = out / "coil3_disk_cache"
    cache.mkdir()
    journal = ["libcore.io.DiskLruCache", "1", "3", "2", ""]
    total = 0
    labels = [("BOOK", "图书", 3), ("MOVIE", "电影", 4), ("TV", "剧集", 4)]
    for group, (section, name, featured) in enumerate(labels):
        rows = []
        for index in range(1, 37):
            seed = group * 36 + index
            url = f"https://covers.invalid/{section}/{index:02d}.png"
            key = hashlib.sha256(url.encode()).hexdigest()
            data = tiles(seed)
            (cache / (key + ".0")).write_bytes(b"")
            (cache / (key + ".1")).write_bytes(data)
            journal.append(f"CLEAN {key} 0 {len(data)}")
            total += len(data)
            rows.append(dict(id=str(90000000 + seed), title=f"{name}样本{index:02d}",
                             img=url, card_subtitle=f"样本作者{index:02d} / 公开测试素材",
                             year=str(2026 - seed % 19),
                             rating=dict(value=(65 + seed * 11 % 31) / 10,
                                         count=1024 + seed * 1987)))
        shelf = dict(subject_collection_items=rows, next=len(rows), end=True)
        daily = dict(subject_collection_items=rows[:featured], day=day,
                     previous={}, secondary=[])
        for kind, snapshot in (("shelf", shelf), ("daily", daily)):
            (out / f"{kind}-{section}.json").write_text(
                json.dumps(snapshot, ensure_ascii=False), encoding="utf-8")
    (cache / "journal").write_text("\n".join(journal) + "\n", encoding="ascii")
    assert total < 10 * 1024 * 1024
    print(f"Fixture day={day} shelves=3 rows=108 unique_png=108 size=600x900 disk_bytes={total}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("out", type=Path)
    parser.add_argument("--day", type=int, default=(
        datetime.date.today() - datetime.date(1970, 1, 1)).days)
    args = parser.parse_args()
    generate(args.out, args.day)
