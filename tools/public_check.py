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
for route,kind,q,start in [('search','book','三体',0),('search','movie','三体',0),('search','tv','三体',0),('search','book','三体',5),('search/subjects','book','三体',0),('search/subjects','book','三体',5),('search/subjects','movie','星际穿越',0),('search/subjects','tv','绝命毒师',0),('search/subjects','book','鲁迅',0)]:
    time.sleep(.85)
    result=obj(get(kind+" "+route+" "+str(start),base+route+'?type='+kind+'&q='+parse.quote(q)+'&start='+str(start)+'&count=5','https://m.douban.com/search/'))
    if blocked:break
    if not isinstance(result,dict):continue
    rows=result.get("subjects",result)
    print("SCHEMA",list(result),[(k,str(v)[:110]) for k,v in rows.items() if k in ['total','count','start','uri','more','has_more','title','next','url','more_url','more_uri','msg','code']])
    items=rows.get('items',[])
    print('ROWS',kind,start,len(items),[(x.get('layout'),x.get('target_type'),(x.get('target') or x).get('type'),(x.get('target') or x).get('title'),(x.get('target') or x).get('uri','')[:45]) for x in items[:7]])
    if items:print('KEYS',sorted(items[0]),sorted(items[0].get('target',{})))
