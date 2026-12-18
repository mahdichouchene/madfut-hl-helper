#!/usr/bin/env python3
"""Merges MADFUT 27's own card list (madfutdata.com) into cards.tsv.

- MADFUT's list is the main source: exact MADFUT stats and card types (icon, hero, ...).
- Cards already in cards.tsv (FUT Mind / EA) that MADFUT's list does not have are kept,
  so EA promos MADFUT copies are still there. FUT Mind card types are renamed to the
  MADFUT type they match, so one card-type icon = one type.
Writes cards.tsv and types.tsv (type id -> name). Keeps the old file if anything fails."""
import collections
import json
import os
import sys
import urllib.request
import zlib

OUT = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
URL = "https://madfutdata.com/27/json/realm27.json"
UA = {"User-Agent": "Mozilla/5.0 (compatible; madfut-hl-helper build; +https://github.com/mahdichouchene/madfut-hl-helper)"}
BASE = {"rare_bronze", "rare_silver", "rare_gold", "bronze", "silver", "gold", "common_bronze", "common_silver", "common_gold"}


def conv(v):
    if not isinstance(v, dict):
        return v
    for k, f in (("stringValue", str), ("integerValue", int), ("doubleValue", float), ("booleanValue", bool)):
        if k in v:
            return f(v[k])
    if "nullValue" in v:
        return None
    if "arrayValue" in v:
        return [conv(x) for x in v["arrayValue"].get("values", [])]
    if "mapValue" in v:
        return {k: conv(x) for k, x in v["mapValue"].get("fields", {}).items()}
    return v


def type_id(color):
    if color in BASE:
        return 0
    return 1000 + zlib.crc32(color.encode()) % 100000


def face(row):
    # (pos, rating, six stats) identifies a card
    return (row[3], int(row[2]), tuple(int(x) for x in row[7:13]))


def main():
    raw = None
    for attempt in range(5):  # big file (~50 MB): retry on network errors
        try:
            raw = urllib.request.urlopen(urllib.request.Request(URL, headers=UA), timeout=300).read()
            break
        except Exception as e:  # noqa: BLE001
            print(f"  retry {attempt + 1}: {e}", flush=True)
            import time
            time.sleep(10 + 20 * attempt)
    if raw is None:
        sys.exit("could not download MADFUT's card list")
    doc = json.loads(raw)
    players = conv(doc["fields"]["players"]) if "fields" in doc else doc.get("players", doc)
    if isinstance(players, dict):
        players = list(players.values())
    print("MADFUT cards:", len(players), flush=True)

    rows, names = [], {0: "normal"}
    for p in players:
        try:
            pos = str(p.get("position", "")).upper()
            stats = [int(p[k]) for k in ("PAC", "SHO", "PAS", "DRI", "DEF", "PHY")]
            color = str(p.get("color") or "")
            t = type_id(color)
            if t:
                names[t] = color
            rid = p.get("itemId") or p.get("baseId") or 0
            rows.append([int(rid), str(p.get("name", "")).replace("\t", " "), int(p["rating"]), pos,
                         int(p.get("nationId", -1)), int(p.get("clubId", -1)), 1 if pos == "GK" else 0]
                        + stats + [t, 0 if p.get("man", True) else 1, int(p.get("leagueId", -1) or -1)])
        except (KeyError, TypeError, ValueError):
            continue
    if len(rows) < 15000:
        sys.exit(f"only {len(rows)} MADFUT cards, keeping the old list")
    print("MADFUT types:", collections.Counter(names.get(r[13], r[13]) for r in rows).most_common(60), flush=True)

    # cards from the other sources
    path = os.path.join(OUT, "cards.tsv")
    old = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            r = line.rstrip("\n").split("\t")
            if r[0] == "id" or len(r) < 13:
                continue
            while len(r) < 15:
                r.append("0" if len(r) == 14 else "-1")
            old.append(r)

    known = {face(r): r for r in rows}
    # league of each club, from MADFUT's own cards (used for cards from the other sources)
    votes_l = collections.defaultdict(collections.Counter)
    for r in rows:
        if r[15] != -1:
            votes_l[str(r[5])][r[15]] += 1
    club_league_id = {k: c.most_common(1)[0][0] for k, c in votes_l.items()}
    # rename other sources' types to the MADFUT type they match
    votes = collections.defaultdict(collections.Counter)
    for r in old:
        m = known.get(face(r))
        if m is not None:
            votes[int(r[13])][m[13]] += 1
    rename = {}
    for t, c in votes.items():
        best, n = c.most_common(1)[0]
        if t > 1 and n >= 0.5 * sum(c.values()):
            rename[t] = best
    added = 0
    for r in old:
        if face(r) in known:
            continue
        t = int(r[13])
        if t <= 1:
            continue  # normal cards: MADFUT's own list is complete
        t = rename.get(t, t)
        if t <= 1:
            continue
        if t not in names:
            names[t] = f"promo #{t}"
        row = [r[0], r[1], int(r[2]), r[3], r[4], r[5], r[6]] + r[7:13] + [t, r[14], club_league_id.get(str(r[5]), -1)]
        rows.append(row)
        known[face(row)] = row
        added += 1
    print("extra promo cards from FUT Mind:", added, " renamed types:", rename, flush=True)

    with open(path, "w", encoding="utf-8") as f:
        f.write("id\tname\tovr\tpos\tnation\tclub\tgk\ts1\ts2\ts3\ts4\ts5\ts6\trare\tgender\tleague\n")
        for r in rows:
            f.write("\t".join(str(x) for x in r) + "\n")
    # league names: from EA's club -> league names
    names_l = {}
    try:
        with open(os.path.join(OUT, "club_league.tsv"), encoding="utf-8") as f:
            cl = dict(line.rstrip("\n").split("\t", 1) for line in f if "\t" in line)
        lv = collections.defaultdict(collections.Counter)
        for r in rows:
            if r[15] != -1 and str(r[5]) in cl:
                lv[r[15]][cl[str(r[5])]] += 1
        names_l = {k: c.most_common(1)[0][0] for k, c in lv.items()}
    except OSError:
        pass
    with open(os.path.join(OUT, "leagues.tsv"), "w", encoding="utf-8") as f:
        for k in sorted({r[15] for r in rows if r[15] != -1}):
            f.write(f"{k}\t{names_l.get(k, 'league ' + str(k))}\n")
    with open(os.path.join(OUT, "types.tsv"), "w", encoding="utf-8") as f:
        for t, n in sorted(names.items()):
            f.write(f"{t}\t{n}\n")
    men = [r for r in rows if int(r[14]) == 0]
    print("cards written:", len(rows), " men:", len(men),
          " men gold:", sum(1 for r in men if int(r[13]) == 0 and int(r[2]) >= 75),
          " men specials:", sum(1 for r in men if int(r[13]) > 1), flush=True)


if __name__ == "__main__":
    main()
