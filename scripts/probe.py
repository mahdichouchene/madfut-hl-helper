import json, urllib.request, collections
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
raw=urllib.request.urlopen(urllib.request.Request("https://madfutdata.com/27/json/realm27.json",headers=UA),timeout=60).read()
print("SIZE",len(raw))
d=json.loads(raw)
print("TOP",type(d).__name__, list(d.keys())[:20] if isinstance(d,dict) else len(d))
pl=d.get("players") if isinstance(d,dict) else d
if pl is None and isinstance(d,dict) and "fields" in d: print("FIRESTORE fields", list(d["fields"].keys())[:20])
if isinstance(pl,list):
    print("N",len(pl)); print("P0",json.dumps(pl[0])[:1500]); print("P1",json.dumps(pl[-1])[:800])
    c=collections.Counter(p.get("color") for p in pl); print("COLORS",c.most_common(50))
