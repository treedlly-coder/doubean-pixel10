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

for t,tags in [('book','历史,日本'),('book','考古'),('book','历史,2020年代'),('movie','剧情,1990年代'),('tv','电视剧,剧情,中国大陆')]:
 j=obj(read(t,t+'/recommend?'+parse.urlencode(dict(start=0,count=24,tags=tags,sort='U',score_range='8.5,10',refresh=0)),'https://m.douban.com/'+t+'/'))
 rows=j.get('items',[])
 print('DATA',t,tags,j.get('total'),len(rows),[(i.get('title'),i.get('card_subtitle','')[:36],(i.get('rating') or {}).get('value')) for i in rows[:3]],set([str((i.get('type'),i.get('item_type'))) for i in rows]))
 print('KEYS',[(x.get('type'),[i.get('text') for i in x.get('data',[])[:12]]) for x in j.get('recommend_categories',[])][:5])
for t,q in [('movie','绝命毒师'),('book','三体')]:
 j=obj(read(t+' suggestions','https://'+t+'.douban.com/j/subject_suggest?q='+parse.quote(q),'https://'+t+'.douban.com/'))
 if isinstance(j,list) and j:print('PROBE',t,list(j[0]),[(i.get('type'),i.get('title'),i.get('sub_title'),i.get('episode')) for i in j[:4]])

