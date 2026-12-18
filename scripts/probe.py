import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"}
def get(u):
    return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
h=get("https://www.ea.com/games/ea-sports-fc/ratings?page=2")
nd=json.loads(re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',h,re.S).group(1))
pp=nd["props"]["pageProps"]
def walk(o,path,depth=0):
    if depth>4: return
    if isinstance(o,dict):
        for k,v in o.items():
            if isinstance(v,list) and v and isinstance(v[0],dict) and "overallRating" in v[0]:
                print("ITEMS",path+"."+k,len(v),v[0].get("lastName"),v[0].get("overallRating"),v[0].get("rank"))
            walk(v,path+"."+k,depth+1)
    elif isinstance(o,list):
        for i,v in enumerate(o[:3]): walk(v,path+f"[{i}]",depth+1)
print("PPKEYS",list(pp.keys()))
walk(pp,"pp")
for k,v in pp.items():
    if isinstance(v,(int,str)) : print("PP",k,str(v)[:100])
    if isinstance(v,dict): print("PPD",k,list(v.keys())[:15])
print("BUILD",nd.get("buildId"))
js=[m for m in re.findall(r'src="([^"]+ratings-[^"]+\.js)"',h)]
for j in js:
    t=get("https://www.ea.com"+j)
    for m in set(re.findall(r'.{60}rating/.{100}',t)): print("JSR",m)
for j in re.findall(r'src="(/_next/static/chunks/[^"]+\.js)"',h):
    t=get("https://www.ea.com"+j)
    for m in set(re.findall(r'.{80}drop-api.{120}',t)): print("JSD",j,m)
