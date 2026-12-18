#!/usr/bin/env python3
"""Downloads the FC 27 player ratings from EA's official ratings site (the same data
its pages show, read from the site's page data) and writes
the app's assets (cards.tsv, nations.tsv, clubs.tsv) plus the flag/badge images
used to recognise the hint icons (refimg/)."""
import json
import math
import os
import re
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor

SITE = "https://www.ea.com/games/ea-sports-fc/ratings"
DATA = "https://www.ea.com/_next/data/{build}/games/ea-sports-fc/ratings.json?franchiseSlug=ea-sports-fc&page={page}"
OUT = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
IMG = sys.argv[2] if len(sys.argv) > 2 else "refimg"
UA = {"User-Agent": "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36",
      "Accept": "application/json"}


def get(url, tries=5):
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=40) as r:
                return r.read()
        except Exception as e:  # noqa: BLE001
            print(f"  retry {i + 1} {url}: {e}", flush=True)
            time.sleep(2 + 3 * i)
    raise RuntimeError("failed: " + url)


NEXT = re.compile(r'<script id="__NEXT_DATA__" type="application/json">(.*?)</script>', re.S)


def html_page(page):
    h = get(f"{SITE}?page={page}").decode("utf-8", "replace")
    return json.loads(NEXT.search(h).group(1))


def details(build, page):
    try:
        d = json.loads(get(DATA.format(build=build, page=page), tries=2))
        return d["pageProps"]["ratingDetails"]
    except Exception:  # noqa: BLE001  fall back to the HTML page
        return html_page(page)["props"]["pageProps"]["ratingDetails"]


def val(stats, key):
    v = stats.get(key)
    if isinstance(v, dict):
        v = v.get("value")
    try:
        return int(v)
    except (TypeError, ValueError):
        return 0


def clean(s):
    return (s or "").replace("\t", " ").replace("\n", " ").strip()


def main():
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(IMG, exist_ok=True)
    first = html_page(1)
    build = first["buildId"]
    rd = first["props"]["pageProps"]["ratingDetails"]
    theme = first["props"]["pageProps"].get("themeSlug")
    total = rd["totalItems"]
    print("site edition:", theme, " total players:", total, flush=True)
    items = list(rd["items"])
    pages = list(range(2, math.ceil(total / len(rd["items"])) + 1))
    with ThreadPoolExecutor(8) as ex:
        for p in ex.map(lambda n: details(build, n), pages):
            items.extend(p["items"])
    print("downloaded:", len(items), flush=True)

    nations, clubs, rows, seen = {}, {}, [], set()
    club_league = {}
    for it in items:
        if (it.get("gender") or {}).get("id", 0) != 0:
            continue  # women's players
        pid = it.get("id")
        if pid in seen:
            continue
        seen.add(pid)
        st = it.get("stats") or {}
        pos = ((it.get("position") or {}).get("shortLabel") or "").upper()
        if pos == "GK":
            face = [val(st, "gkDiving"), val(st, "gkHandling"), val(st, "gkKicking"),
                    val(st, "gkReflexes"), val(st, "pac"), val(st, "gkPositioning")]
        else:
            face = [val(st, k) for k in ("pac", "sho", "pas", "dri", "def", "phy")]
        nat = it.get("nationality") or {}
        team = it.get("team") or {}
        nid, tid = nat.get("id", -1), team.get("id", -1)
        if nid != -1:
            nations[nid] = (clean(nat.get("label")), nat.get("imageUrl"))
        if tid != -1:
            clubs[tid] = (clean(team.get("label")), team.get("imageUrl"))
            if it.get("leagueName"):
                club_league[tid] = clean(it.get("leagueName"))
        name = clean(it.get("commonName")) or clean(it.get("lastName")) or clean(it.get("firstName"))
        rows.append([pid, name, it.get("overallRating", 0), pos, nid, tid, 1 if pos == "GK" else 0] + face)

    with open(os.path.join(OUT, "cards.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tname\tovr\tpos\tnation\tclub\tgk\ts1\ts2\ts3\ts4\ts5\ts6\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")
    for fname, d in (("nations.tsv", nations), ("clubs.tsv", clubs)):
        with open(os.path.join(OUT, fname), "w", encoding="utf-8") as f:
            for k, (label, _) in sorted(d.items()):
                f.write(f"{k}\t{label}\n")
    with open(os.path.join(OUT, "club_league.tsv"), "w", encoding="utf-8") as f:
        for k, v in sorted(club_league.items()):
            f.write(f"{k}\t{v}\n")
    print(f"cards: {len(rows)}  nations: {len(nations)}  clubs: {len(clubs)}", flush=True)

    jobs = [("N", k, u) for k, (_, u) in nations.items() if u] + [("C", k, u) for k, (_, u) in clubs.items() if u]

    def dl(job):
        kind, k, url = job
        try:
            data = get(url, tries=3)
            path = os.path.join(IMG, f"{kind}_{k}.png")
            try:  # re-save as a real PNG (the server may send WebP) so Java can read it
                import io
                from PIL import Image
                Image.open(io.BytesIO(data)).convert("RGBA").save(path, "PNG")
            except Exception:  # noqa: BLE001
                with open(path, "wb") as f:
                    f.write(data)
            return 1
        except Exception:  # noqa: BLE001
            return 0

    with ThreadPoolExecutor(16) as ex:
        ok = sum(ex.map(dl, jobs))
    print(f"images: {ok}/{len(jobs)}", flush=True)
    if len(rows) < 1000:
        sys.exit("too few cards downloaded")


if __name__ == "__main__":
    main()
