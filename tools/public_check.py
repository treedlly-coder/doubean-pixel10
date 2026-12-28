"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

blocked=set()
def get(label, url, referer):
    if parse.urlsplit(url).hostname in blocked: return b""
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.24.0 (Android; public catalog)"})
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
seen = set()
for kind,q,start,expect in [('book','三体',0,'book'),('book','三体',15,'book'),('movie','三体',0,'tv'),('movie','三体',15,None),('book','9787536692930',0,'book'),('movie','Breaking Bad',0,'tv')]:
    time.sleep(1)
    raw = get(kind+" "+str(start),base+'search/subjects?type='+kind+'&q='+parse.quote(q)+'&start='+str(start)+'&count=15','https://m.douban.com/search/')
    assert raw and not blocked, 'Public data unavailable or restricted'
    rows = obj(raw)['subjects']
    assert rows.get('start',start)==start
    items=rows['items']
    found={(x.get('target_type'),str(x.get('target',{}).get('id'))) for x in items if x.get('layout')=='subject'}
    assert found and (not expect or any(k==expect for k,_ in found))
    if start: assert found - seen
    seen.update(found)
    print('SEARCH OK',kind,start,len(found),rows.get('total'),sorted({str(k) for k,_ in found}))
