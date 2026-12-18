import urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)","Accept":"application/json"}
def get(u):
    try: return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
    except Exception as e: return "ERR "+str(e)
for q in ["","?page=1","?page=2","?page=1&limit=100"]:
    t=get("https://futmind.com/api/beta/players"+q); print("RESP",q,len(t),t[:300].replace("\n"," "))
    try:
        d=json.loads(t)
        if isinstance(d,dict):
            print("KEYS",q,{k:(type(v).__name__, len(v) if hasattr(v,'__len__') else v) for k,v in d.items()})
            for k,v in d.items():
                if isinstance(v,list) and v: print("ITEM",q,k,json.dumps(v[0])[:2500]); break
        elif isinstance(d,list): print("LIST",len(d),json.dumps(d[0])[:2500])
    except Exception as e: print("NOJSON",e)
