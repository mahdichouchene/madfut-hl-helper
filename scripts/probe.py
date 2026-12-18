import re, urllib.request
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
h=get("https://futmind.com/players"); print("FM len",len(h))
print("HOSTS",sorted(set(re.findall(r'https?://[a-z0-9.-]*futmind[a-z0-9.-]*',h))))
i=h.find("__NEXT_DATA__"); print("NEXT",i, h[i:i+300] if i>=0 else "")
for m in sorted(set(re.findall(r'self\.__next_f\.push\(\[1,"([^"]{0,200})',h)))[:5]: print("RSC",m)
for j in sorted(set(re.findall(r'(?:src|href)="(/_next/static/chunks/[^"]+\.js)"',h)))[:80]:
    t=get("https://futmind.com"+j)
    for m in set(re.findall(r'[^\s"\'`]{0,60}(?:api\.futmind\.com|/api/)[^"\'`\s]{0,100}',t)): print("JS",j[-40:],m[:200])
s=get("https://futmind.com/sitemap.xml"); print("SITEMAP",len(s),s[:600])
