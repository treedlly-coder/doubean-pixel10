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
for t,tags in [('movie','美国,科幻,2020年代'),('tv','英国,剧情'),('book','历史')]:
    j=obj(read(t,t+'/recommend?'+parse.urlencode(dict(start=0,count=12,tags=tags,sort='S',score_range='8,10',refresh=0))))
    print('KEYS',t,list(j)[:25])
    rows=j.get('items',[])
    if rows:
        print('DATA',t,list(rows[0]),[(r.get('title'),r.get('card_subtitle','')[:44],r.get('year')) for r in rows[:3]])
raw=read('book-tag','https://book.douban.com/tag/'+parse.quote('历史')+'?start=0&type=S','https://book.douban.com/').decode(errors='ignore')
print('TAG',raw.count('subject-item'),re.findall(r'<div class="pub">\s*(.{1,90})',raw)[:3])
for kind in ['movie','book']:
    host='https://'+kind+'.douban.com'
    raw=read(kind+' annual',host+'/annual/2024/',host+'/').decode(errors='ignore')
    print('ANNUAL',kind,re.findall(r'<title>(.+?)</title>',raw)[:1],re.findall(r'src="([^"]+.js[^"]*)"',raw)[-5:],re.findall(r'(?:subject_collection|annual|data-uri|window\\.)[^ <]{0,85}',raw)[:10])
    j=obj(read(kind+' charts',host+'/j/annual/2024',host+'/annual/2024/'))
    print('CHART',kind,list(j)[:15])
for t in ['book','movie']:
    j=obj(read(t+' search','search/subjects?type='+t+'&count=8&q='+parse.quote('三体'),'https://m.douban.com/search/'))
    entries=j.get('subjects',{}).get('items',[])
    if entries:
        row=entries[0]['target']
        print('FIELDS',list(row),[(k,str(row[k])[:70]) for k in row if k in ['original_title','aka','aliases','genres','countries','year','actors','pubdate']])
