"""Inspect the *packaged* single-DEX ART 010 profile, after R8 rewriting."""
from pathlib import Path
import re
from struct import unpack_from
import sys
from zipfile import ZipFile
import zlib


def covered_types(apk):
    with ZipFile(apk) as z:
        profile = z.read("assets/dexopt/baseline.prof")
        assert z.read("assets/dexopt/baseline.profm")[:4] == b"prm\0"
        assert profile[:8] == b"pro\0" + b"010\0"
        count, size, compressed = unpack_from("<BII", profile, 8)
        assert count == 1 and compressed == len(profile)-17
        raw = zlib.decompress(profile[17:])
        assert len(raw) == size
        n, classes, hot, checksum, methods = unpack_from("<HHIII", raw)
        assert raw[16:16+n] == b"classes.dex"
        dex = z.read("classes.dex")
        assert checksum == z.getinfo("classes.dex").CRC
        assert unpack_from("<I", dex, 8)[0] == zlib.adler32(dex[12:])
        assert methods == unpack_from("<I", dex, 88)[0]
        strings = unpack_from("<I", dex, 60)[0]
        types, table = unpack_from("<II", dex, 64)
        pos = 16+n+hot
        assert pos+classes*2+(2*methods+7)//8 == size
        found = set()
        idx = 0
        for delta in unpack_from("<"+str(classes)+"H", raw, pos):
            idx += delta
            assert idx < types
            string_index = unpack_from("<I", dex, table+4*idx)[0]
            offset = unpack_from("<I", dex, strings+4*string_index)[0]
            while dex[offset] >= 128:
                offset += 1
            found.add(dex[offset+1:dex.index(b"\0",offset+1)].decode("utf-8","replace"))
        assert len(found) == classes
        print("PASS profile matches DEX checksum and method count, prof bytes", len(profile),
              "profiled types", classes, "hot region bytes", hot)
        return found


if __name__ == "__main__":
    covered = covered_types(sys.argv[1])
    package = "com.github.bumblebee202111.doubean."
    if len(sys.argv) == 2:
        print("MainActivity sampled:", "L"+package.replace(".", "/")+"MainActivity;" in covered)
        sys.exit(0)
    mapped = {}
    for line in Path(sys.argv[2]).read_text().splitlines():
        m = re.fullmatch(r"([^ ]+) -> ([^ ]+):", line)
        if m and m[1].startswith(package) and "L"+m[2].replace(".", "/")+";" in covered:
            mapped[m[1][len(package):]] = m[2]
    print("MEASURE mapped app types found in profile", len(mapped), sorted(mapped)[:25])
    assert "MainActivity" in mapped and any(key.startswith("ui.") for key in mapped)
    print("PASS R8 output contains app-specific startup and UI profile entries")
