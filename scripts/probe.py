import urllib.request
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
B="https://mf-data.b-cdn.net/27/"
def head(u):
    try:
        r=urllib.request.urlopen(urllib.request.Request(B+u,headers=UA),timeout=20); d=r.read(); return f"{r.status} {len(d)} {r.headers.get('Content-Type')}"
    except Exception as e: return "ERR "+str(e)[:60]
for u in ["Badges/Nations/nation_large_18.png","Badges/Clubs/club_large_325.png","Badges/Clubs/club_large_131681.png",
          "Badges/Leagues/league_large_13.png","Badges/Leagues/league_13.png","Badges/Leagues/league_small_13.png","Badges/Leagues/league_large_68.png","Badges/League/league_large_13.png","Leagues/league_large_13.png",
          "Colors/hall_of_fut_small_27.png","Colors/icon_small_27.png","Colors/rare_gold_small_27.png","Colors/winter_wildcards_small_27.png","Colors/winter_wildcards_icon_small_27.png","Colors/thunderstruck_small_27.png"]:
    print("CDN",u,head(u))
import json,re
try:
    h=urllib.request.urlopen(urllib.request.Request("https://www.ea.com/games/ea-sports-fc/ratings",headers=UA),timeout=40).read().decode()
    nd=json.loads(re.search(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>',h,re.S).group(1))
    it=nd["props"]["pageProps"]["ratingDetails"]["items"][0]; print("EAKEYS",sorted(it.keys())); print("EATEAM",json.dumps(it.get("team"))[:400]); print("EALEAGUE",it.get("leagueName"),it.get("league"))
except Exception as e: print("EAERR",e)
