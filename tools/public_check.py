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
for kind,id in (('book','2567698'),('movie','1292052'),('tv','1393859')):
    time.sleep(1)
    ref='https://m.douban.com/'+kind+'/subject/'+id+'/'
    prefix=base+kind+'/'+id
    data=obj(get(kind,prefix,ref))
    print('FIELDS',kind,list((data.get('cover') or {}).keys()),[(k,str(data.get(k))[:118]) for k in ['info_url','header_bg_color','photos_count','subject_collections','photo','photos_url']])
    for order in ['latest','new']:
        time.sleep(1)
        l=obj(get(order,prefix+'/interests?start=0&count=20&order_by='+order,ref))
        items=l.get('interests',[])
        print('DATA',kind,order,len(items),[i.get('create_time') for i in items[:3]])
    if kind=='book':
        desk='https://book.douban.com/subject/'+id+'/'
        h=get('web',desk,'https://book.douban.com/').decode('utf-8','ignore')
        print('DATA',re.findall(r'[^<>\n]{0,70}(?:works/|其他版本|其它版本|其它版本|其他译本|其它译本|versions|editions)[^<>\n]{0,75}',h)[:8])
        r=re.search('https://book.douban.com/works/[0-9]+/?',h)
        if r:
            time.sleep(1)
            listing=get('editions',r[0],desk).decode('utf-8','ignore')
            i=listing.find('class="subject-list"')
            if i<0:i=listing.find('class="item"')
            print('DATA editions',i,re.sub(r'\s+',' ',listing[i:i+1600])[:850])
    else:
        print('DATA',[(k,str(v)[:96]) for k,v in data.get('cover',{}).items() if k in ['url','image','large','pic','height','width']])
        print('DATA',[(k,str(v)[:160]) for k,v in data.items() if k in ['trailers','head_info','still','stills','photos']])
