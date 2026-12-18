import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
s=get("https://futmind.com/sitemap_en.xml"); urls=[u for u in re.findall(r'<loc>([^<]+)</loc>',s) if "/players" in u]
print("PURL",len(urls),urls[:12])
cand=[u for u in urls if re.search(r'/players/\d',u)]
print("CAND",cand[:5])
for u in (cand[:1] or []):
    p=get(u); m=re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',p,re.S)
    if m:
        pp=json.loads(m.group(1))["props"]["pageProps"]
        for k,v in pp.items():
            if k!="locales": print("PV",k,json.dumps(v)[:1500])
c=get("https://futmind.com/_next/static/chunks/25-ya86sc1psc.js")
for x in sorted(set(re.findall(r'.{0,40}`/v\d[^`]{0,80}`.{0,40}',c)))[:40]: print("TPL",x[:200])
for x in sorted(set(re.findall(r'.{0,80}player.{0,80}',c)))[:30]: print("PL",x[:200])
