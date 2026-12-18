import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
c=get("https://futmind.com/_next/static/chunks/25-ya86sc1psc.js")
for x in sorted(set(re.findall(r'.{0,60}"/v\d/player[^"]*".{0,80}',c))): print("EP",x[:260])
i=c.find("https://futmind.com/api"); print("BASE",c[max(0,i-300):i+400])
