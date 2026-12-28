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

for t,tags in [('book','历史'),('movie','2024,美国,剧情'),('tv','2023,剧情')]:
    for offset in [0,12]:
        j=obj(read(t,t+'/recommend?'+parse.urlencode(dict(start=offset,count=12,tags=tags,sort='S',score_range='8,10',refresh=0)),'https://m.douban.com/'+t+'/'))
        rows=j.get('items',[])
        print('DATA',t,offset,j.get('total'),j.get('count'),j.get('start'),len(rows),[(i.get('title'),i.get('type'),i.get('year'),(i.get('rating') or {}).get('value'),(i.get('rating') or {}).get('count')) for i in rows[:4]])
        if not offset:
            print('PROBE',t,str(j.get('sorts'))[:280],str(j.get('filters'))[:430],str(j.get('recommend_categories'))[:180])
for t,q in [('movie','诺兰'),('book','鲁迅')]:
    j=obj(read(t+' search','search?q='+parse.quote(q)+'&count=8','https://m.douban.com/search/'))
    print('DATA',t,list(j))
    for k,v in j.items():
        if isinstance(v,dict) and v.get('items'):
            x=v['items'][0]
            print('DETAIL',k,x.get('target_type'),list(x.get('target') or {})[:20])
    j=obj(read(t+' suggestions','https://'+t+'.douban.com/j/subject_suggest?q='+parse.quote(q),'https://'+t+'.douban.com/'))
    if isinstance(j,list):print('PROBE',t,[(i.get('type'),i.get('title'),i.get('sub_title'),i.get('url','')[:50]) for i in j[:3]])

