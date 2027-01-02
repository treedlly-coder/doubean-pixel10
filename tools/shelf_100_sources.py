"""Small anonymous collection probe. Never reads private data or prints response bodies."""
import json
import re
import time
from urllib import request, error

# Keep first pages for the three defaults first. Shared sources are queried only once.
sources = {
    "book_latest": ("新书速递",),
    "movie_showing": ("正在热映",),
    "tv_hot": ("热门剧集", "近期新剧", "高分"),
    "book_hot": ("近期热门",),
    "book_fiction": ("虚构",),
    "book_nonfiction": ("非虚构",),
    "book_top250": ("Top250", "高分"),
    "movie_hot_gaia": ("近期热门",),
    "movie_top250": ("Top250", "高分"),
    "movie_soon": ("即将上映",),
    "tv_domestic": ("国产剧",),
    "tv_american": ("美剧",),
    "tv_japanese": ("日剧",),
    "tv_korean": ("韩剧",),
}
assert sum(map(len, sources.values())) == 18


class Denied(Exception):
    pass


class NoRedirect(request.HTTPRedirectHandler):
    def redirect_request(self, *args):
        raise Denied("redirect")


def fetch(source, start):
    kind = source.split("_")[0]
    url = f"https://m.douban.com/rexxar/api/v2/subject_collection/{source}/items?start={start}&count=36"
    req = request.Request(url, headers={"Referer": f"https://m.douban.com/{kind}/",
                                         "User-Agent": "Doubean/1.0.0 (Android; public catalog)"})
    time.sleep(1.5)
    with request.build_opener(NoRedirect).open(req, timeout=7) as response:
        body = response.read(1_800_000).decode("utf-8-sig").lstrip()
    if body.startswith("<"):
        raise Denied("html")
    data = json.loads(body)
    if str(data.get("code")) in ("403", "429") or data.get("banned") not in (None, False, "false", "0", 0, ""):
        raise Denied("restricted")
    rows = data["subject_collection_items"]
    assert isinstance(rows, list)
    return rows, int(data.get("total", -1)), int(data.get("start", start))


def visible(rows, label):
    for row in rows:
        key = str(row.get("id", ""))
        if not re.fullmatch("[0-9]{1,16}", key) or not str(row.get("title") or "").strip():
            continue
        if label == "高分" and float((row.get("rating") or {}).get("value") or 0) < 8:
            continue
        if label == "近期新剧" and not re.search(r"\b(?:19|20)\d\d\b",
                str(row.get("year") or "")+" "+str(row.get("card_subtitle") or row.get("info") or row.get("description"))):
            continue
        yield key


done = 0
for source, labels in sources.items():
    try:
        a, total, first = fetch(source, 0)
        if first != 0:
            print("PROBE", source, "unexpected start", first)
            continue
        more = bool(a) and (total <= 0 or total > len(a))
        b, _, start = fetch(source, len(a)) if more else ([], total, len(a))
        for label in labels:
            before, after = set(visible(a, label)), set(visible(b, label))
            print("PROBE", source, label, "total", total, "raw", len(a), len(b), "visible", len(before),
                  "new", len(after - before), "cursor", start, "offsetOK", start == len(a), "secondRequested", more)
            done += 1
    except Denied as exc:
        print("STOP", source, str(exc))
        break
    except error.HTTPError as exc:
        print("HTTP", source, exc.code)
        if exc.code in (401, 403, 429, 503):
            break
    except (error.URLError, OSError, KeyError, TypeError, ValueError, AssertionError) as exc:
        print("UNVERIFIED", source, type(exc).__name__)
print("PUBLIC PROBE covered", done, "of 18 entries. This is not a UI or complete pagination test.")
