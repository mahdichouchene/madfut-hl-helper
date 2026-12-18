import re, urllib.request, json
UA={"User-Agent":"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124 Safari/537.36"}
def get(u):
    return urllib.request.urlopen(urllib.request.Request(u,headers=UA),timeout=40).read().decode("utf-8","replace")
h=get("https://www.ea.com/games/ea-sports-fc/ratings")
print("len",len(h))
for m in sorted(set(re.findall(r'drop-api\.ea\.com[^"\'\s<>]{0,120}',h)))[:20]: print("API",m)
for m in sorted(set(re.findall(r'["\'](/[a-z0-9_/-]*rating[a-z0-9_/?=&.-]*)["\']',h)))[:20]: print("PATH",m)
for k in ["__NEXT_DATA__","overallRating","Beier","Salah","buildId","ratingApi","apiUrl","game\":"]:
    i=h.find(k); print("KEY",k,i, h[max(0,i-150):i+250].replace("\n"," ") if i>=0 else "")
for m in sorted(set(re.findall(r'src="([^"]+\.js)"',h)))[:40]: print("JS",m)
