"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

def get(label, url, referer):
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.20.1 (Android; public catalog)"})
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

base = "https://m.douban.com/rexxar/api/v2/"
ref = "https://m.douban.com/movie/"
feed = obj(get("feed", base + "subject_collection/movie_showing/items?start=0&count=3", ref))
rows = feed.get("subject_collection_items") or []
if rows:
    row = rows[0]
    print("SMOKE feed fields", sorted(row.keys()))
    for field in ["pic", "cover", "cover_url"]:
        value = row.get(field)
        print("SMOKE", field, sorted(value.keys()) if isinstance(value,dict) else type(value).__name__)
    url = (row.get("pic") or {}).get("normal") or (row.get("cover") or {}).get("url")
    if url and re.fullmatch(r'https://[a-zA-Z0-9-]+\.doubanio\.com/[^ ]+',url):
        get("poster", url, "https://movie.douban.com/")
    sid = str(row["id"])
    if re.fullmatch(r'[0-9]+',sid):
        data = obj(get("detail", base+"movie/"+sid, ref))
        print("SMOKE detail fields",sorted(data.keys())[:85], "intro",bool(data.get("intro")))
        html = get("desktop", "https://movie.douban.com/subject/"+sid+"/", "https://movie.douban.com/")
        print("SMOKE desktop info", b'id="info"' in html)
