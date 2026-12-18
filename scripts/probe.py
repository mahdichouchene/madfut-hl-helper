import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players")
bm=[c for c in set(re.findall(r'(?:src|href)="(/_next/static/[^"]+\.js)"',h)) if "buildManifest" in c][0]
t=get("https://futmind.com"+bm)
m=re.search(r'"/players"\s*:\s*\[(.*?)\]',t,re.S); print("BMP",m.group(1).replace("\n"," ")[:600] if m else None)
files=re.findall(r'"(static/chunks/[^"]+\.js)"',m.group(1)) if m else []
for f in files:
    c=get("https://futmind.com/_next/"+f)
    for x in set(re.findall(r'https?://[a-zA-Z0-9.-]+[^"\'`\s]{0,80}',c)): print("URL",f[-25:],x[:200])
    for x in set(re.findall(r'.{0,80}fetch\(.{0,200}',c)): print("FETCH",f[-25:],x[:300])
idx=get("https://futmind.com/sitemap.xml")
locs=re.findall(r'<loc>([^<]+)</loc>',idx); print("SITEMAPS",[l for l in locs if "_ar" not in l][:40])
en=[l for l in locs if l.endswith("sitemap_en.xml") or l.endswith("sitemap.xml")]
for l in locs:
    if "articles" in l or not any(x in l for x in ["_en","players"]): continue
    s=get(l); urls=re.findall(r'<loc>([^<]+)</loc>',s); pl=[u for u in urls if "/players/" in u]
    print("SM",l,len(urls),"players:",len(pl),pl[:3])
