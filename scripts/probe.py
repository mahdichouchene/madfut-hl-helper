import re, urllib.request, json
from concurrent.futures import ThreadPoolExecutor
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players")
chunks=set(re.findall(r'(?:src|href)="(/_next/static/[^"]+\.js)"',h))
bm=[c for c in chunks if "buildManifest" in c][0]; t=get("https://futmind.com"+bm)
allc=sorted(set("/_next/"+x for x in re.findall(r'"(static/chunks/[^"]+\.js)"',t))|chunks)
with ThreadPoolExecutor(4) as ex: texts=list(ex.map(lambda j:get("https://futmind.com"+j),allc))
eps=set()
for j,c in zip(allc,texts):
    for x in re.findall(r'[`"](/v\d+/[^`"]{0,80})[`"]',c): eps.add(x)
    for x in set(re.findall(r'.{0,100}[`"]/v\d+/players?[`"/?$][^;]{0,160}',c)): print("CTX",j[-22:],x[:320])
print("EPS",sorted(eps))
