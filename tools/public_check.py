"""Opt-in, anonymous public content checks. Never print page bodies, query strings or cookies."""
import json
from urllib import request, error, parse
import re

blocked=set()
def get(label, url, referer):
    if parse.urlsplit(url).hostname in blocked: return b""
    req = request.Request(url, headers={"Referer": referer, "User-Agent": "Doubean/0.22.0 (Android; public catalog)"})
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

def rating(label, row):
    fields = {k: sorted(v) if isinstance(v,dict) else type(v).__name__ for k,v in row.items() if k in ["rating","rate_info","rating_data","null_rating_reason"]}
    print("SMOKE",label,"score",fields, "value", (row.get("rating") or {}).get("value"), "votes",(row.get("rating") or {}).get("count"))

base = "https://m.douban.com/rexxar/api/v2/"
ref = "https://m.douban.com/movie/"
# Bounded anonymous catalogue contract tests. Stop each host on a rate limit or denial.
import time
def verify_ratings():
 for category, sid in (("book","1007305"), ("movie","1292052"), ("tv","1393859")):
    site = "book" if category=="book" else "movie"
    home = "https://"+site+".douban.com/"
    url=home+"subject/"+sid+"/"
    body=get(category+" html",url,home).decode('utf-8','ignore')
    print("SMOKE",category,"desktop",re.findall(r'rating_per[^>]*>\s*([.0-9]+%)',body)[:5],
        [k for k in ('recommendations','author-intro','dir_','catalog','intro','rating_wrap','rating_per') if k in body])
    page="https://m.douban.com/"+category+"/subject/"+sid+"/"
    detail=obj(get(category+" json",base+category+"/"+sid,page))
    if not detail: continue
    print("SMOKE",category,"detail",sorted(detail.keys()))
    print("SMOKE",category,"rating",detail.get("rating"), str(detail.get('rating_stats',''))[:130])
    ratings=obj(get(category+" chart",base+category+"/"+sid+"/rating",page))
    print("SMOKE",category,"chart",sorted(ratings.keys()),str(ratings.get('stats',''))[:160],str(ratings.get("rating",""))[:130])
    time.sleep(.4)

def verify_lists():
 for category, shelves in [('book',['book_latest','book_hot','book_top250']), ('movie',['movie_showing','movie_hot_gaia','movie_top250','movie_soon']), ('tv',['tv_hot','tv_domestic','tv_american'])]:
    for shelf in shelves:
        time.sleep(.4)
        feed=obj(get(shelf,base+"subject_collection/"+shelf+"/items?start=0&count=3","https://m.douban.com/"+category+"/"))
        items=feed.get("subject_collection_items") or []
        print("SMOKE",shelf,len(items),[str(i.get("type")) for i in items])

 for category,sid in [("book","1007305"),("movie","1292052"),("tv","1393859")]:
    ref="https://m.douban.com/"+category+"/subject/"+sid+"/"
    time.sleep(.45)
    data=obj(get(category+" related",base+category+"/"+sid+"/recommendations?count=6",ref))
    if isinstance(data,dict):
        print("SMOKE related",category,sorted(data.keys()),[(k,len(v),sorted(v[0].keys())[:16]) for k,v in data.items() if isinstance(v,list) and v and isinstance(v[0],dict)])
    elif isinstance(data,list):
        print("SMOKE related",category,len(data),sorted(data[0]) if data else [])
 for tag in ["book_fiction","book_nonfiction","tv_japanese","tv_korean"]:
    cat=tag.split("_")[0]
    time.sleep(.45)
    data=obj(get(tag,base+"subject_collection/"+tag+"/items?start=0&count=3","https://m.douban.com/"+cat+"/"))
    print("SMOKE extra",tag,len(data.get("subject_collection_items",[])),(data.get("subject_collection") or {}).get("name"))
for kind,q in [('book','鲁迅'),('book','9787536692930'),('movie','星际穿越'),('tv','绝命毒师')]:
    host='https://'+('movie' if kind=='tv' else kind)+'.douban.com/'
    time.sleep(.45)
    data=obj(get('suggest',host+"j/subject_suggest?q="+parse.quote(q),host))
    if isinstance(data,list):print("SMOKE suggest",kind,len(data),sorted(data[0]) if data else [])
    data=obj(get('search',base+'search?type='+kind+'&q='+parse.quote(q)+'&count=10','https://m.douban.com/search/'))
    if isinstance(data,dict):
        items=data.get('subjects') or []
        print("SMOKE search",kind,sorted(items) if isinstance(items,dict) else len(items))
        if isinstance(items,dict):
            for k,v in items.items():
                if isinstance(v,list) and v and isinstance(v[0],dict):
                    print("SMOKE schema",kind,k,len(v),sorted(v[0]),sorted(v[0].get("target") or {}), v[0].get('type'))
        print("SMOKE subject fields", str(items)[:190])
for isbn in ['9787536692930','9787101003048']:
    url="https://book.douban.com/isbn/"+isbn+"/"
    try:
        with request.urlopen(request.Request(url,headers={"User-Agent":"Doubean/0.22.0 (Android; public catalog)"}),timeout=9) as res:
            print("SMOKE isbn",parse.urlsplit(res.url).hostname,parse.urlsplit(res.url).path[:48])
    except error.HTTPError as e:
        print("SMOKE isbn", e.code)
        if e.code in (403,429):break
    except Exception:pass
