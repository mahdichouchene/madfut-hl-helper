#!/usr/bin/env python3
"""Downloads every FC 27 card (gold + all special cards) from FUT Mind's player list and
replaces cards.tsv with it. Each card keeps its card type (rareflag), so the app can tell
which special cards a card-type hint means. Polite: 2 requests at a time, small pauses.
If anything goes wrong the EA-only cards.tsv from fetch_db.py is kept."""
import json
import os
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor

OUT = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
URL = "https://futmind.com/api/beta/players?page={page}&limit=100"
UA = {"User-Agent": "Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)",
      "Accept": "application/json"}


def get(page, tries=4):
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(URL.format(page=page), headers=UA), timeout=60) as r:
                data = json.loads(r.read())
            time.sleep(0.3)
            return data
        except Exception as e:  # noqa: BLE001
            print(f"  retry {i + 1} page {page}: {e}", flush=True)
            time.sleep(3 + 5 * i)
    raise RuntimeError(f"page {page} failed")


def clean(s):
    return (s or "").replace("\t", " ").replace("\n", " ").strip()


def main():
    first = get(1)
    last = first["last_page"]
    print("FUT Mind cards:", first["total"], "pages:", last, flush=True)
    items = list(first["data"])
    with ThreadPoolExecutor(2) as ex:
        for d in ex.map(get, range(2, last + 1)):
            items.extend(d["data"])
    print("downloaded:", len(items), flush=True)

    rows, seen, rares = [], set(), {}
    for it in items:
        if it.get("itemType", "player") != "player":
            continue
        gender = it.get("gender", 0)
        rid = it.get("resourceId") or it.get("id")
        if rid in seen:
            continue
        seen.add(rid)
        pos = (it.get("preferredPosition") or it.get("position") or "").upper()
        face = it.get("attributeArrayGk") if pos == "GK" and it.get("attributeArrayGk") else it.get("attributeArray")
        if not face or len(face) < 6:
            continue
        name = clean(it.get("surname")) or clean(it.get("lastname")) or clean(it.get("firstname"))
        rare = it.get("rareflag", -1)
        same = (name, it.get("rating"), pos, tuple(face[:6]), rare)
        if same in seen:
            continue  # the same card listed twice
        seen.add(same)
        rares[rare] = rares.get(rare, 0) + 1
        rows.append([rid, name, it.get("rating", 0), pos, it.get("nation", -1), it.get("teamid", -1),
                     1 if pos == "GK" else 0] + [int(x) for x in face[:6]] + [rare, gender])

    if len(rows) < 15000:
        sys.exit(f"only {len(rows)} cards, keeping the EA list")
    with open(os.path.join(OUT, "cards.tsv"), "w", encoding="utf-8") as f:
        f.write("id\tname\tovr\tpos\tnation\tclub\tgk\ts1\ts2\ts3\ts4\ts5\ts6\trare\tgender\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")
    print("cards written:", len(rows), flush=True)
    for g in (0, 1):
        b = [r for r in rows if r[-1] == g and r[-2] <= 1]
        print(f"gender {g}: gold {sum(r[2] >= 75 for r in b)}  silver {sum(65 <= r[2] < 75 for r in b)}"
              f"  bronze {sum(r[2] < 65 for r in b)}  specials {sum(1 for r in rows if r[-1] == g and r[-2] > 1)}", flush=True)
    print("cards per type (rareflag):", sorted(rares.items(), key=lambda x: -x[1])[:40], flush=True)


if __name__ == "__main__":
    main()
