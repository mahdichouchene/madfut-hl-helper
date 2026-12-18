import json, urllib.request, collections
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
def conv(v):
    if not isinstance(v, dict): return v
    for k,f in (("stringValue",str),("integerValue",int),("doubleValue",float),("booleanValue",bool)):
        if k in v: return f(v[k])
    if "nullValue" in v: return None
    if "arrayValue" in v: return [conv(x) for x in v["arrayValue"].get("values", [])]
    if "mapValue" in v: return {k: conv(x) for k, x in v["mapValue"].get("fields", {}).items()}
    return v
d=json.loads(urllib.request.urlopen(urllib.request.Request("https://madfutdata.com/27/json/realm27.json",headers=UA),timeout=60).read())
pl=conv(d["fields"]["players"]); 
if isinstance(pl,dict): pl=list(pl.values())
print("N",len(pl))
for p in pl[:2]: print("P",json.dumps(p)[:1800])
print("KEYS",collections.Counter(k for p in pl for k in p).most_common(80))
print("COLORS",collections.Counter(p.get("color") for p in pl).most_common(80))
for nm in ["Foden","Henry","Beier","Torres","Lizarazu","Tagliafico"]:
    for p in pl:
        if nm.lower() in json.dumps(p).lower() and p.get("rating",0)>=80: print("FIND",nm,json.dumps(p)[:500]); break
