import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"}
def get(u):
    return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
h=get("https://www.ea.com/games/ea-sports-fc/ratings")
nd=json.loads(re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',h,re.S).group(1))
pp=nd["props"]["pageProps"]; b=nd["buildId"]
print("TOTAL",pp["ratingDetails"]["totalItems"])
print("ITEMKEYS",sorted(pp["ratingDetails"]["items"][0].keys()))
rf=pp["ratingsFilters"]
for k in ["iterations","classLevels","teamGroups","bigMovers","gender"]:
    print("FILTER",k,json.dumps(rf.get(k))[:900])
print("AUXIT",json.dumps(pp["auxData"]["defaultLocaleFilters"].get("iterations"))[:600])
try:
    d=json.loads(get(f"https://www.ea.com/_next/data/{b}/games/ea-sports-fc/ratings.json?franchiseSlug=ea-sports-fc&page=3"))
    it=d["pageProps"]["ratingDetails"]["items"]; print("NEXTDATA ok",len(it),it[0]["rank"],it[0]["lastName"])
except Exception as e: print("NEXTDATA fail",e)
