import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players")
bm=[c for c in set(re.findall(r'(?:src|href)="(/_next/static/[^"]+\.js)"',h)) if "buildManifest" in c][0]
t=get("https://futmind.com"+bm)
for m in re.findall(r'.{0,30}"/players(?:/\[[^"]*\])?"\s*:\s*\[[^\]]*\]',t): print("BM",m[:500])
pages=re.findall(r'static/chunks/pages/players[^"]*\.js',t); print("PAGES",pages)
for pg in set(pages):
    c=get("https://futmind.com/_next/"+pg); print("CHUNK",pg,len(c))
    for m in set(re.findall(r'https?://[a-zA-Z0-9.-]+[^"\'`\s]{0,80}',c)): print("URL",m[:200])
    for m in set(re.findall(r'.{0,60}fetch\(.{0,160}',c)): print("FETCH",m[:260])
    for m in set(re.findall(r'["\'`]/(?:v\d|api|players)[^"\'`]{0,80}["\'`]',c)): print("PATH",m)
