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

for path in ['2026/01/15/4382','2025/01/07/4363','2024/01/10/4324','2023/02/07/4297']:
    html=read('annual','https://blog.douban.com/douban/'+path+'/','https://blog.douban.com/').decode(errors='ignore')
    tables=re.split('<table',html)
    for i,part in enumerate(tables[1:6]):
        title=re.sub('<[^>]+>','',tables[i][-300:]).strip().splitlines()[-1:]
        rows=re.findall('<tr.*?</tr>',part,flags=re.S)
        print('ANNUAL',path,i,title,len(rows),part.count('/subject/'),[re.sub('<[^>]+>','',r).strip().replace('\\n',' ')[:62] for r in rows[:2]])
    print('TAG',len(tables),str(re.findall('20[0-9]{2}(?:年度|评分)[^<>]{2,14}',html))[:230])

