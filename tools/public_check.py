"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

blocked=set()
def get(label, url, referer):
    if parse.urlsplit(url).hostname in blocked: return b""
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.22.0 (Android; public catalog)"})
    try:
        with request.urlopen(req, timeout=10) as res:
            body = res.read(1800000)
            print("SMOKE", label, res.status, parse.urlsplit(res.url).hostname, res.headers.get_content_type(), len(body))
            return body
    except error.HTTPError as e:
        if e.code in (403,429): blocked.add(parse.urlsplit(url).hostname)
        print("SMOKE", label, "HTTP", e.code)
    except Exception as e:
        print("SMOKE", label, type(e).__name__)
    return b""

def obj(body):
    try: return json.loads(body)
    except Exception: return {}

import time
base = "https://m.douban.com/rexxar/api/v2/"
for kind, sid, q in [('book','1007305','9787536692930'),('movie','1292052','星际穿越'),('tv','1393859','绝命毒师')]:
    ref = "https://m.douban.com/" + kind + "/subject/" + sid + "/"
    rating = obj(get(kind+" chart",base+kind+"/"+sid+"/rating",ref))
    stats = rating.get("stats",[])
    assert len(stats)==5 and all(0<=x<=1 for x in stats) and abs(sum(stats)-1)<.003
    print("SMOKE",kind,"five stats",stats)
    time.sleep(.75)
    result = obj(get(kind+" search",base+'search?type='+kind+'&q='+parse.quote(q)+'&count=24','https://m.douban.com/search/'))
    entries = result.get("subjects",{}).get("items",[])
    matched = 0
    for entry in entries:
        target = entry.get("target") or {}
        if entry.get("layout") != "subject": continue
        uri = re.match(r"^douban://douban.com/(book|movie|tv)/",target.get("uri") or "")
        resolved = uri.group(1) if uri else entry.get("target_type") or target.get("type")
        if resolved == kind and str(target.get("id")).isdigit() and target.get("title"): matched += 1
    print("SMOKE",kind,"search matches",matched,len(entries))
    assert matched>0
    time.sleep(.75)
