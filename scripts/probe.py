import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players")
nd=json.loads(re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',h,re.S).group(1))
pp=nd["props"]["pageProps"]; print("PPKEYS",[(k,type(v).__name__,len(v) if hasattr(v,'__len__') else v) for k,v in pp.items()])
print("PAGE",nd.get("page"),"BUILD",nd.get("buildId"))
for k,v in pp.items():
    if k!="locales": print("PPV",k,json.dumps(v)[:700])
chunks=set(re.findall(r'(?:src|href)="(/_next/static/[^"]+\.js)"',h))
bm=[c for c in chunks if "buildManifest" in c]
if bm:
    t=get("https://futmind.com"+bm[0]); 
    for m in re.findall(r'"/players"\s*:\s*\[([^\]]*)\]',t): print("BMPLAYERS",m[:400]); chunks|=set("/_next/"+x.strip('"') for x in m.split(",") if x.strip().endswith('.js"'))
for j in sorted(chunks):
    t=get("https://futmind.com"+j)
    for m in set(re.findall(r'.{0,80}["\'`]/api/[^"\'`]{0,120}.{0,60}',t)): print("API",j[-30:],m[:300])
