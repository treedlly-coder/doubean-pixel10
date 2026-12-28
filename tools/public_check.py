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

def read(name,path,ref='https://movie.douban.com/explore'):
    time.sleep(1)
    return get(name,path if path.startswith('https') else 'https://m.douban.com/rexxar/api/v2/'+path,ref)

for tags in ['2000年代','00年代','2010年代','10年代','2020年代','20年代','30年代','tv:90年代','tv:剧情,英国','book:1990年代','book:90年代']:
    k,_,t=tags.partition(':')
    if not t: k,t='movie',k
    u=k+'/recommend?refresh=0&start=0&count=24&tags='+parse.quote(t,safe='')+'&sort=S&score_range=0%2C10'
    v=obj(read(k,u,'https://m.douban.com/'+k+'/'))
    print('DATA',tags,v.get('total'),[(t.get('card_subtitle','')[:26]) for t in v.get('items',[])[:2]])
    if tags in ['2000年代','tv:90年代','book:1990年代']: print('TAG',str(v.get('filters'))[:810],str(v.get("sorts"))[:170])

