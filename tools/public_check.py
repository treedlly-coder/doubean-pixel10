"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

blocked=set()
def get(label, url, referer):
    if parse.urlsplit(url).hostname in blocked: return b""
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.23.0 (Android; public catalog)"})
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
for kind,q,start in [('movie','绝命毒师',0),('movie','三体',0),('movie','三体',15),('book','9787536692930',0),('movie','克里斯托弗·诺兰',0),('movie','张曼玉',0),('book','惨败',0),('movie','Breaking Bad',0),('book','三体',0)]:
    time.sleep(.8)
    result=obj(get(kind+" "+str(start),base+'search/subjects?type='+kind+'&q='+parse.quote(q)+'&start='+str(start)+'&count=15','https://m.douban.com/search/'))
    if blocked:break
    rows=result.get("subjects",{})
    items=rows.get('items',[])
    print('ROWS',kind,start,len(items),rows.get("total"),result.get("banned"),[(x.get('target_type'),(x.get('target') or {}).get('title')) for x in items[:10]])
    if items:
        t=items[0]['target']
        print('SAMPLE',[(k,str(t.get(k))[:88]) for k in ['uri','card_subtitle','abstract','rating','year']])
