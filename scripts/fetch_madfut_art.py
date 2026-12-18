#!/usr/bin/env python3
"""Downloads MADFUT 27's own pictures (from madfutdata.com's image server) for every nation,
club, league and card type in cards.tsv, so the app can recognise the hint icons exactly as
the game draws them. Only fingerprints of these pictures end up in the app (see BuildRefs).
Files: N_<nation>.png, C_<club>.png, L_<league>.png, T_<type>.png
(T_-4 / T_-2 / T_-1 = normal gold / silver / bronze)."""
import io
import os
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor

ASSETS = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
OUT = sys.argv[2] if len(sys.argv) > 2 else "refimg_mf"
CDN = "https://mf-data.b-cdn.net/27/"
UA = {"User-Agent": "Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}


def main():
    os.makedirs(OUT, exist_ok=True)
    nations, clubs, leagues = set(), set(), set()
    with open(os.path.join(ASSETS, "cards.tsv"), encoding="utf-8") as f:
        for line in f:
            r = line.rstrip("\n").split("\t")
            if r[0] == "id" or len(r) < 13:
                continue
            nations.add(r[4])
            clubs.add(r[5])
            if len(r) > 15 and r[15] not in ("-1", ""):
                leagues.add(r[15])
    jobs = [(f"N_{n}", f"Badges/Nations/nation_large_{n}.png") for n in nations if n.lstrip("-").isdigit() and int(n) > 0]
    jobs += [(f"C_{c}", f"Badges/Clubs/club_large_{c}.png") for c in clubs if c.lstrip("-").isdigit() and int(c) > 0]
    jobs += [(f"L_{lg}", f"Badges/Leagues/league_large_{lg}.png") for lg in leagues]
    jobs += [("T_-4", "Colors/rare_gold_small_27.png"), ("T_-2", "Colors/rare_silver_small_27.png"),
             ("T_-1", "Colors/rare_bronze_small_27.png")]
    with open(os.path.join(ASSETS, "types.tsv"), encoding="utf-8") as f:
        for line in f:
            t, _, name = line.rstrip("\n").partition("\t")
            if t != "0" and name and not name.startswith("promo #"):
                jobs.append((f"T_{t}", f"Colors/{name.replace(' ', '_')}_small_27.png"))

    def dl(job):
        out, path = job
        try:
            with urllib.request.urlopen(urllib.request.Request(CDN + path, headers=UA), timeout=40) as r:
                data = r.read()
            from PIL import Image
            Image.open(io.BytesIO(data)).convert("RGBA").save(os.path.join(OUT, out + ".png"), "PNG")
            return out[0]
        except Exception:  # noqa: BLE001
            return None

    got = {}
    with ThreadPoolExecutor(8) as ex:
        for k in ex.map(dl, jobs):
            if k:
                got[k] = got.get(k, 0) + 1
    print(f"MADFUT pictures: {got} of {len(jobs)} asked", flush=True)


if __name__ == "__main__":
    main()
