import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players")
chunks=set(re.findall(r'(?:src|href)="(/_next/static/[^"]+\.js)"',h))
bm=[c for c in chunks if "buildManifest" in c][0]; t=get("https://futmind.com"+bm)
allc=set("/_next/"+x for x in re.findall(r'"(static/chunks/[^"]+\.js)"',t))|chunks
print("NCHUNKS",len(allc))
for j in sorted(allc):
    c=get("https://futmind.com"+j)
    for x in set(re.findall(r'.{0,50}(?:baseURL|NEXT_PUBLIC_API|apiUrl|API_URL|/players/search|players/list|/v1/|/v2/)[^;]{0,120}',c)): print("HIT",j[-24:],x[:240])
    for x in set(re.findall(r'["\'`](https://[a-z0-9.-]+\.[a-z]{2,}[^"\'`\s]{0,60})["\'`]',c)):
        if "futmind" in x or "api" in x: print("URL",j[-24:],x)
s=get("https://futmind.com/sitemap_en.xml"); urls=[u for u in re.findall(r'<loc>([^<]+)</loc>',s) if re.search(r'/players/\d+',u)]
print("PLAYERURLS",len(urls),urls[:3])
if urls:
    p=get(urls[0]); m=re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',p,re.S)
    if m:
        pp=json.loads(m.group(1))["props"]["pageProps"]; print("PKEYS",list(pp.keys()))
        for k,v in pp.items():
            if k!="locales": print("PV",k,json.dumps(v)[:900])
