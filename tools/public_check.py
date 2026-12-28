"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

blocked=set()
def get(label, url, referer):
    if parse.urlsplit(url).hostname in blocked: return b""
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.25.0 (Android; public catalog)"})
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
for kind,id in (('book','2567698'),('book','35955251'),('movie','1292052'),('tv','1393859')):
    time.sleep(1)
    ref='https://m.douban.com/'+kind+'/subject/'+id+'/'
    prefix=base+kind+'/'+id
    data=obj(get(kind,prefix,ref))
    print('DATA',kind,list(data.keys())[:110])
    if kind=='book':
        print('FIELDS',[(k,str(data.get(k))[:145]) for k in ['author','binding','press','pubdate','pages','translator','isbn','isbn13','other_version','other_versions_count','works','work_id','catalog','author_intro','url']])
    else: print('FIELDS',[(k,str(data.get(k))[:120]) for k in ['directors','photos','cover_url','pic','header_bg_image','cover','poster','trailer']])
    if id=='35955251': continue
    for order in ['hot','time']:
        time.sleep(1)
        l=obj(get(order,prefix+'/interests?start=0&count=20&order_by='+order,ref))
        items=l.get('interests',[])
        print('DATA',kind,order,len(items),list(items[0].keys()) if items else [],[i.get('create_time') for i in items[:3]],l.get('total'))
