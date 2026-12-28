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

for tags in ['剧情,美国,1990年代','剧情,美国,90年代','剧情,美国,1990','剧情,美国','1990年代','90年代','剧情,英国','']:
    k='tv' if tags=='剧情,英国' else 'movie'
    u=k+'/recommend?refresh=0&start=0&count=24&tags='+parse.quote(tags,safe='')+'&sort=U&score_range=8%2C10'
    v=obj(read(k,u,'https://m.douban.com/'+k+'/'))
    print("DATA",k,tags,list(v.keys())[:12],v.get('total'),[(t.get('title'),t.get('year'),t.get('card_subtitle','')[:10],t.get('rating',{}).get('value')) for t in v.get('items',[])[:3]])

