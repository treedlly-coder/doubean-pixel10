"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

def get(label, url, referer):
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.20.2 (Android; public catalog)"})
    try:
        with request.urlopen(req, timeout=10) as res:
            body = res.read(1800000)
            print("SMOKE", label, res.status, parse.urlsplit(res.url).hostname, res.headers.get_content_type(), len(body))
            return body
    except error.HTTPError as e:
        print("SMOKE", label, "HTTP", e.code)
    except Exception as e:
        print("SMOKE", label, type(e).__name__)
    return b""

def obj(body):
    try: return json.loads(body)
    except Exception: return {}

def rating(label, row):
    fields = {k: sorted(v) if isinstance(v,dict) else type(v).__name__ for k,v in row.items() if k in ["rating","rate_info","rating_data","null_rating_reason"]}
    print("SMOKE",label,"score",fields, "value", (row.get("rating") or {}).get("value"), "votes",(row.get("rating") or {}).get("count"))

base = "https://m.douban.com/rexxar/api/v2/"
ref = "https://m.douban.com/movie/"
feed = obj(get("feed", base + "subject_collection/movie_showing/items?start=0&count=3", ref))
rows = feed.get("subject_collection_items") or []
if rows:
    row = rows[0]
    rating("movie feed", row)
    for field in ["pic", "cover", "cover_url"]:
        value = row.get(field)
        print("SMOKE", field, sorted(value.keys()) if isinstance(value,dict) else type(value).__name__)
    url = (row.get("pic") or {}).get("normal") or (row.get("cover") or {}).get("url")
    if url and re.fullmatch(r'https://[a-zA-Z0-9-]+\.doubanio\.com/[^ ]+',url):
        get("poster", url, "https://movie.douban.com/")
    sid = str(row["id"])
    if re.fullmatch(r'[0-9]+',sid):
        data = obj(get("detail", base+"movie/"+sid, ref))
        rating("movie detail", data)
        html = get("desktop", "https://movie.douban.com/subject/"+sid+"/", "https://movie.douban.com/")
        print("SMOKE desktop info", b'id="info"' in html)

# Sample each of the other two shelves, using public pages only.
for category, shelf in (("tv", "tv_hot"), ("book", "book_latest")):
    referer = "https://m.douban.com/" + category + "/"
    feed = obj(get(shelf, base + "subject_collection/" + shelf + "/items?start=0&count=2", referer))
    entries = feed.get("subject_collection_items") or []
    print("SMOKE", category, "row count", len(entries))
    if entries and re.fullmatch(r'[0-9]+', str(entries[0].get("id"))):
        subject_id = str(entries[0]["id"])
        info = obj(get(category+" subject", base + category + "/" + subject_id, referer))
        rating(category+" feed",entries[0])
        rating(category+" detail",info)
        print("SMOKE", category, "id matches", str(info.get("id")) == subject_id, "intro", bool(info.get("intro")))
books = get("book latest", "https://book.douban.com/latest", "https://book.douban.com/")
print("SMOKE books with subject links", b'/subject/' in books)

# Anonymous landing checks. No identifiers, no cookies and no sign-in submissions.
for domain in ("m", "movie", "book", "www"):
    get("landing-" + domain, "https://" + domain + ".douban.com/mine/", "https://" + domain + ".douban.com/")

# Check the public short comment response shape, without logging text or identities.
for category, sid in (("movie","1292052"),("tv","1393859"),("book","1007305")):
    info = obj(get(category+" comments", base + category + "/" + sid + "/interests?start=0&count=20&order_by=hot", "https://m.douban.com/"+category+"/subject/"+sid+"/"))
    items = info.get("interests") or []
    print("SMOKE",category,"comments",sorted(info.keys()),len(items),sorted(items[0]) if items else [],sum(bool(i.get("comment")) for i in items))
    if items:
        print("SMOKE", category, "star fields", sorted(items[0].get("rating") or {}))
