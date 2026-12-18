package com.mahdi.hlhelper.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Card database + learning + odds. No Android code here.
 */
public final class Engine {

    /** Hint icon kinds. */
    public static final char NATION = 'N', CLUB = 'C', TYPE = 'T', LEAGUE = 'L', UNKNOWN = '?';

    static final class Ref {
        char kind;
        int id;
        Fingerprint fp;
        int count = 1; // learned memories: how many reveals agreed
        Ref(char kind, int id, Fingerprint fp) { this.kind = kind; this.id = id; this.fp = fp; }
    }

    /** EA flag / badge match closer than this is trusted over anything learned. */
    public double clearMatch = 20;
    /** No EA flag / badge closer than this: the icon is not recognised. */
    public double poorMatch = 40;

    static final class TypeInfo {
        String key;
        Fingerprint fp;
        int base, custom;
        int tierMask; // bit0 bronze, bit1 silver, bit2 gold, for base cards seen with this icon
        int rare = -1; // card type (rareflag) this icon stands for, once a revealed card told us
        int confirm;   // how many revealed cards agreed with 'rare'
        boolean fixed; // known from MADFUT's own picture of this card type: never relearned
        final Map<Integer, Integer> votes = new HashMap<>(); // card type -> revealed cards of that type
    }

    private static String votes(TypeInfo t) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : t.votes.entrySet()) {
            b.append(b.length() > 0 ? "," : "").append(e.getKey()).append(':').append(e.getValue());
        }
        return b.length() == 0 ? "-" : b.toString();
    }

    /** A hint after the icon was recognised. */
    public static final class Clue {
        public char kind;     // 'P' position, N, C, T
        public String pos;
        public int id = -1;   // nation / club id
        public String typeKey;
        public Fingerprint fp;
        public double dist;
    }

    public static final class Odds {
        public int slot, value, n, hi, lo;
        public List<Clue> clues = new ArrayList<>();
        public String poolNote = "";
        public List<Card> pool = new ArrayList<>();
    }

    // ---- data ----
    final List<Card> base = new ArrayList<>();
    final Map<String, List<Card>> baseByFace = new HashMap<>();
    final Map<Integer, String> nations = new HashMap<>(), clubs = new HashMap<>(), leagues = new HashMap<>();
    final List<Ref> refs = new ArrayList<>();
    final List<Ref> learnedRefs = new ArrayList<>();
    final Map<String, TypeInfo> types = new HashMap<>();
    final List<Card> customs = new ArrayList<>();
    final Map<String, Card> customByFace = new HashMap<>();
    public boolean dirty;
    final Map<Integer, Card> byId = new HashMap<>();
    final java.util.Set<Integer> fixedIds = new java.util.HashSet<>();
    private String pendingKey;
    private int pendingCount;
    /** MADFUT's Higher or Lower only deals gold and special cards; lowest base rating allowed in the pool. */
    public int minBaseOvr = 0;

    // thresholds (tuned on screenshots; real EA images may need adjustment)
    public double refMatch = 34, learnedMatch = 22, typeMatch = 15;

    // last question, used to learn when the answer is revealed
    private List<Clue> lastClues;
    private Card lastCurrent;
    private String learnedFor;

    public int baseCount() { return base.size(); }
    public int customCount() { return customs.size(); }
    public int typeCount() { return types.size(); }
    public int refCount() { return refs.size(); }

    // ---------------- loading ----------------

    /** cards.tsv: id name ovr pos nation club gk s1..s6 */
    public void loadCards(Reader in) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            if (p.length < 13 || p[0].equals("id")) continue;
            if (p.length > 14 && p[14].trim().equals("1")) continue; // women's cards are not in Higher or Lower
            try {
                Card c = new Card();
                c.id = Integer.parseInt(p[0]);
                c.name = p[1];
                c.s[0] = Integer.parseInt(p[2]);
                c.pos = p[3];
                c.nation = Integer.parseInt(p[4]);
                c.club = Integer.parseInt(p[5]);
                for (int i = 0; i < 6; i++) c.s[i + 1] = Integer.parseInt(p[7 + i]);
                if (p.length > 13) c.rare = Integer.parseInt(p[13].trim());
                if (p.length > 15) c.league = Integer.parseInt(p[15].trim());
                base.add(c);
                baseByFace.computeIfAbsent(c.faceKey(), k -> new ArrayList<>()).add(c);
                if (c.id > 0) byId.put(c.id, c);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** leagues.tsv: id name */
    public void loadLeagueNames(Reader in) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            if (p.length < 2) continue;
            try {
                leagues.put(Integer.parseInt(p[0]), p[1]);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** nations.tsv / clubs.tsv: id name */
    public void loadNames(Reader in, boolean nation) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            if (p.length < 2) continue;
            try {
                (nation ? nations : clubs).put(Integer.parseInt(p[0]), p[1]);
            } catch (NumberFormatException ignored) {
            }
        }
    }

    final Map<Integer, String> typeNames = new HashMap<>();

    /** types.tsv: type id, MADFUT type name */
    public void loadTypeNames(Reader in) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            if (p.length < 2) continue;
            try {
                typeNames.put(Integer.parseInt(p[0]), p[1].replace('_', ' '));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    /** refs.tsv: kind id fingerprint */
    public void loadRefs(Reader in) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            if (p.length < 3) continue;
            try {
                refs.add(new Ref(p[0].charAt(0), Integer.parseInt(p[1]), Fingerprint.decode(p[2])));
            } catch (RuntimeException ignored) {
            }
        }
    }

    // ---------------- learned state ----------------

    /** Fingerprint of the card list (ids + types). Learned card-type icons are only valid for the same list. */
    public String dbVersion() {
        return "format4"; // bump to make every phone forget its learned icons / fixes once
    }

    public void loadLearned(Reader in) throws IOException {
        BufferedReader br = new BufferedReader(in);
        String line;
        boolean sameDb = false; // learned with the same card list?
        String version = dbVersion();
        while ((line = br.readLine()) != null) {
            String[] p = line.split("\t");
            try {
                switch (p[0]) {
                    case "V":
                        sameDb = p[1].equals(version);
                        break;
                    case "M": // old setting (gold-only pool), no longer used
                        break;
                    case "U": {
                        if (!sameDb) break;
                        Unknown u = new Unknown();
                        u.fp = Fingerprint.decode(p[1]);
                        if (p.length > 2 && !p[2].equals("-")) {
                            for (String kv : p[2].split(",")) {
                                int i = kv.lastIndexOf('=');
                                u.votes.put(kv.substring(0, i), Integer.parseInt(kv.substring(i + 1)));
                            }
                        }
                        unknowns.add(u);
                        break;
                    }
                    case "O": { // a card corrected from a reveal
                        if (!sameDb) break; // fixes from the old, too loose matching: forget them
                        Card c = byId.get(Integer.parseInt(p[1]));
                        if (c == null) break;
                        String[] st = p[2].split(",");
                        int[] ns = new int[7];
                        for (int i = 0; i < 7; i++) ns[i] = Integer.parseInt(st[i]);
                        // MADFUT's list is trusted for nation, club and card type: only stats and position are fixed
                        update(c, ns, p[3], c.nation, c.club, c.rare);
                        fixedIds.add(c.id);
                        break;
                    }
                    case "R": {
                        if (!sameDb) break; // memories from an older version: forget them
                        Ref ref = new Ref(p[1].charAt(0), Integer.parseInt(p[2]), Fingerprint.decode(p[3]));
                        if (p.length > 4) ref.count = Integer.parseInt(p[4]);
                        learnedRefs.add(ref);
                        break;
                    }
                    case "T": {
                        if (!sameDb) break; // icon memories from another card list: forget them
                        TypeInfo t = new TypeInfo();
                        t.key = p[1];
                        t.fixed = t.key.startsWith("R");
                        t.base = Integer.parseInt(p[2]);
                        t.custom = Integer.parseInt(p[3]);
                        t.tierMask = Integer.parseInt(p[4]);
                        t.fp = Fingerprint.decode(p[5]);
                        if (p.length > 6) t.rare = Integer.parseInt(p[6]);
                        if (p.length > 8) {
                            for (String v : p[8].split(",")) {
                                String[] kv = v.split(":");
                                if (kv.length == 2) t.votes.put(Integer.parseInt(kv[0]), Integer.parseInt(kv[1]));
                            }
                        }
                        types.put(t.key, t);
                        break;
                    }
                    case "C": {
                        Card c = new Card();
                        c.custom = true;
                        c.name = p[1];
                        c.pos = p[2];
                        c.nation = Integer.parseInt(p[3]);
                        c.club = Integer.parseInt(p[4]);
                        c.typeKey = p[5].equals("-") ? null : p[5];
                        String[] st = p[6].split(",");
                        for (int i = 0; i < 7; i++) c.s[i] = Integer.parseInt(st[i]);
                        addCustom(c);
                        break;
                    }
                    default:
                }
            } catch (RuntimeException ignored) {
            }
        }
    }

    public void saveLearned(Writer out) throws IOException {
        out.write("V\t" + dbVersion() + "\n");
        for (Ref r : learnedRefs) out.write("R\t" + r.kind + "\t" + r.id + "\t" + r.fp.encode() + "\t" + r.count + "\n");
        for (TypeInfo t : types.values()) {
            out.write("T\t" + t.key + "\t" + t.base + "\t" + t.custom + "\t" + t.tierMask + "\t" + t.fp.encode() + "\t" + t.rare + "\t" + t.confirm + "\t" + votes(t) + "\n");
        }
        for (Unknown u : unknowns) {
            StringBuilder v = new StringBuilder();
            for (Map.Entry<String, Integer> e : u.votes.entrySet()) v.append(v.length() > 0 ? "," : "").append(e.getKey()).append('=').append(e.getValue());
            out.write("U\t" + u.fp.encode() + "\t" + (v.length() == 0 ? "-" : v) + "\n");
        }
        for (int id : fixedIds) {
            Card c = byId.get(id);
            if (c == null) continue;
            StringBuilder st = new StringBuilder();
            for (int i = 0; i < 7; i++) st.append(i == 0 ? "" : ",").append(c.s[i]);
            out.write("O\t" + id + "\t" + st + "\t" + c.pos + "\t" + c.nation + "\t" + c.club + "\t" + c.rare + "\n");
        }
        for (Card c : customs) {
            StringBuilder st = new StringBuilder();
            for (int i = 0; i < 7; i++) st.append(i == 0 ? "" : ",").append(c.s[i]);
            out.write("C\t" + (c.name == null ? "special" : c.name) + "\t" + c.pos + "\t" + c.nation + "\t"
                    + c.club + "\t" + (c.typeKey == null ? "-" : c.typeKey) + "\t" + st + "\n");
        }
        dirty = false;
    }

    private void addCustom(Card c) {
        Card old = customByFace.get(c.faceKey());
        if (old != null) {
            if (old.typeKey == null) old.typeKey = c.typeKey;
            if (old.nation < 0) old.nation = c.nation;
            if (old.club < 0) old.club = c.club;
            return;
        }
        customs.add(c);
        customByFace.put(c.faceKey(), c);
    }

    // ---------------- recognising hints ----------------

    public Clue classify(ScreenParser.Hint h) {
        Clue c = new Clue();
        if (h.pos != null) {
            c.kind = 'P';
            c.pos = h.pos;
            return c;
        }
        c.fp = h.fp;
        // 1) icons already confirmed while playing
        Ref best = null;
        double bd = Double.MAX_VALUE;
        for (Ref r : learnedRefs) {
            double d = r.fp.distance(h.fp);
            if (d < bd) { bd = d; best = r; }
        }
        if (best != null && bd < learnedMatch) {
            c.kind = best.kind;
            c.id = best.id;
            c.dist = bd;
            return c;
        }
        // 2) known card-type icons
        TypeInfo bt = null;
        double btd = Double.MAX_VALUE;
        for (TypeInfo t : types.values()) {
            double d = t.fp.distance(h.fp);
            if (d < btd) { btd = d; bt = t; }
        }
        // 3) EA flags and badges
        Ref br = null;
        double brd = Double.MAX_VALUE;
        for (Ref r : refs) {
            double d = r.fp.distance(h.fp);
            if (d < brd) { brd = d; br = r; }
        }
        if (bt != null && btd < typeMatch && btd <= brd) {
            c.kind = TYPE;
            c.typeKey = bt.key;
            c.dist = btd;
            return c;
        }
        if (br != null && brd < refMatch) {
            c.kind = br.kind;
            c.id = br.id;
            c.dist = brd;
            return c;
        }
        // unknown icon: most likely a card-type icon (they are not flags or badges)
        c.kind = TYPE;
        c.dist = btd;
        if (bt != null && btd < typeMatch) {
            c.typeKey = bt.key;
        } else {
            TypeInfo t = new TypeInfo();
            t.key = "T" + (types.size() + 1);
            while (types.containsKey(t.key)) t.key = t.key + "x";
            t.fp = h.fp;
            types.put(t.key, t);
            dirty = true;
            c.typeKey = t.key;
        }
        return c;
    }

    /** Flags are wide rectangles; badges and card-type icons are about as wide as tall. */
    static boolean looksLikeFlag(Fingerprint fp) {
        return fp.aspect > 1.3f;
    }

    /**
     * MADFUT always lists the hints in the same order: card type, club, nation, position
     * (any of them can be missing). Use that order plus the icon shape to decide what each icon is.
     */
    /** Icons nothing could name yet, with what the revealed cards said they were ("N:18", "L:13", ...). */
    static final class Unknown {
        Fingerprint fp;
        final Map<String, Integer> votes = new HashMap<>();
    }

    final List<Unknown> unknowns = new ArrayList<>();

    /** Each icon is compared with every flag, club badge, league logo and card type: the best real match wins. */
    public List<Clue> classifyAll(List<ScreenParser.Hint> hints) {
        List<Clue> out = new ArrayList<>();
        for (ScreenParser.Hint h : hints) {
            if (h.pos != null) {
                Clue c = new Clue();
                c.kind = 'P';
                c.pos = h.pos;
                out.add(c);
            } else {
                out.add(classifyIcon(h.fp));
            }
        }
        return out;
    }

    Clue classifyIcon(Fingerprint fp) {
        // 1) MADFUT's / EA's own pictures
        Ref best = null;
        double bd = Double.MAX_VALUE;
        for (Ref r : refs) {
            double d = r.fp.distance(fp);
            if (d < bd) { bd = d; best = r; }
        }
        if (best != null && bd < clearMatch) return fromRef(best.kind, best.id, bd, fp);
        // a card-type picture only counts when it is a clear match (card designs look alike)
        if (best != null && best.kind == TYPE && bd >= typeRefMatch) bd = poorMatch;
        boolean poor = bd >= poorMatch;
        // 2) what reveals taught (2 agreeing reveals, or 1 when no picture looks like it)
        Ref lb = null;
        for (Ref r : learnedRefs) {
            if (r.fp.distance(fp) >= learnedMatch || (r.count < 2 && !poor)) continue;
            if (lb == null || r.count > lb.count) lb = r;
        }
        if (lb != null) return fromRef(lb.kind, lb.id, lb.fp.distance(fp), fp);
        Unknown u = nearestUnknown(fp);
        if (u != null) {
            String key = decided(u);
            if (key != null) {
                return fromRef(key.charAt(0), Integer.parseInt(key.substring(2)), u.fp.distance(fp), fp);
            }
        }
        if (!poor) return fromRef(best.kind, best.id, bd, fp);
        // 3) not recognised: no filter on this hint, learn it from the reveal
        Clue c = new Clue();
        c.kind = UNKNOWN;
        c.fp = fp;
        c.dist = bd;
        return c;
    }

    /** MADFUT's "Icons" and "Heroes" clubs: their badge is the icon / hero card-type icon. */
    static final int ICONS_CLUB = 112658, HEROES_CLUB = 114605;
    public double typeRefMatch = 25;

    private int typeIdByName(String name) {
        for (Map.Entry<Integer, String> e : typeNames.entrySet()) if (e.getValue().equals(name)) return e.getKey();
        return Integer.MIN_VALUE;
    }

    private Clue fromRef(char kind, int id, double dist, Fingerprint fp) {
        if (kind == CLUB && (id == ICONS_CLUB || id == HEROES_CLUB)) {
            int t = typeIdByName(id == ICONS_CLUB ? "icon" : "hero");
            if (t != Integer.MIN_VALUE) { kind = TYPE; id = t; }
        }
        Clue c = new Clue();
        c.fp = fp;
        c.dist = dist;
        if (kind == TYPE) {
            String key = "R" + id;
            TypeInfo t = types.get(key);
            if (t == null) {
                t = new TypeInfo();
                t.key = key;
                t.fp = fp;
                t.rare = id >= 0 ? id : 0;
                t.tierMask = id >= 0 ? 0 : -id;
                types.put(key, t);
            }
            t.fixed = true;
            c.kind = TYPE;
            c.typeKey = key;
        } else {
            c.kind = kind;
            c.id = id;
        }
        return c;
    }

    private Unknown nearestUnknown(Fingerprint fp) {
        Unknown best = null;
        double bd = learnedMatch;
        for (Unknown u : unknowns) {
            double d = u.fp.distance(fp);
            if (d < bd) { bd = d; best = u; }
        }
        return best;
    }

    /**
     * What the reveals say this icon is: the answer seen most often. On a tie, club beats card type beats
     * league beats nation (every league and nation has a MADFUT picture, so an icon without a matching
     * picture is most likely a club badge or a card type).
     */
    private static String decided(Unknown u) {
        String top = null;
        int n1 = 0;
        for (Map.Entry<String, Integer> e : u.votes.entrySet()) {
            int n = e.getValue();
            if (n > n1 || (n == n1 && rank(e.getKey()) < rank(top))) { n1 = n; top = e.getKey(); }
        }
        return top;
    }

    private static int rank(String key) {
        if (key == null) return 99;
        // the Icons / Heroes "club" is only a general card type: a specific card type comes first
        if (key.equals("C:" + ICONS_CLUB) || key.equals("C:" + HEROES_CLUB)) return 2;
        return new int[]{0, 1, 3, 4}["CTLN".indexOf(key.charAt(0))];
    }

    /** Card type key as used for card-type pictures: special type id, or -4/-2/-1 for normal gold/silver/bronze. */
    static int typeRef(Card c) {
        return c.rare > 1 ? c.rare : -tierBit(c.s[0]);
    }

    private final Map<Integer, Integer> clubLeague = new HashMap<>();

    /** League of a card; cards from other sources take their club's league. */
    int league(Card c) {
        if (c.league >= 0) return c.league;
        if (clubLeague.isEmpty()) {
            Map<Integer, Map<Integer, Integer>> v = new HashMap<>();
            for (Card x : base) if (x.league >= 0) v.computeIfAbsent(x.club, k -> new HashMap<>()).merge(x.league, 1, Integer::sum);
            for (Map.Entry<Integer, Map<Integer, Integer>> e : v.entrySet()) {
                clubLeague.put(e.getKey(), java.util.Collections.max(e.getValue().entrySet(), Map.Entry.comparingByValue()).getKey());
            }
            if (clubLeague.isEmpty()) clubLeague.put(Integer.MIN_VALUE, -1);
        }
        return clubLeague.getOrDefault(c.club, -1);
    }

    private Clue match(Fingerprint fp, char kind) {
        Clue c = new Clue();
        c.kind = kind;
        c.fp = fp;
        c.dist = Double.MAX_VALUE;
        for (Ref r : refs) {
            if (r.kind != kind) continue;
            double d = r.fp.distance(fp);
            if (d < c.dist) { c.dist = d; c.id = r.id; }
        }
        if (c.dist < clearMatch) return c; // clear match with EA's own picture
        // otherwise use a learned memory: 2 agreeing reveals, or 1 when EA's pictures don't match at all
        boolean eaPoor = c.dist >= poorMatch;
        Ref best = null;
        for (Ref r : learnedRefs) {
            if (r.kind != kind || r.fp.distance(fp) >= learnedMatch) continue;
            if (r.count < 2 && !eaPoor) continue;
            if (best == null || r.count > best.count) best = r;
        }
        if (best != null) {
            c.id = best.id;
            c.dist = best.fp.distance(fp);
        } else if (eaPoor) {
            c.id = -1; // nothing really looks like it: don't guess (MADFUT's own badge art, etc.)
        }
        return c;
    }

    private TypeInfo nearestType(Fingerprint fp) {
        TypeInfo best = null;
        double bd = Double.MAX_VALUE;
        for (TypeInfo t : types.values()) {
            double d = t.fp.distance(fp);
            if (d < bd) { bd = d; best = t; }
        }
        return best;
    }

    private Clue typeClue(Fingerprint fp) {
        Clue c = new Clue();
        c.kind = TYPE;
        c.fp = fp;
        TypeInfo t = nearestType(fp);
        if (t != null && t.fp.distance(fp) < typeMatch) {
            c.typeKey = t.key;
            c.dist = t.fp.distance(fp);
        } else {
            c.typeKey = typeFor(c).key;
            dirty = true;
        }
        return c;
    }

    private final Map<Integer, Integer> rareCounts = new HashMap<>();

    String describeType(TypeInfo t) {
        if (t.rare <= 1) return "normal " + tierName(t.tierMask);
        if (rareCounts.isEmpty()) for (Card c : base) rareCounts.merge(c.rare, 1, Integer::sum);
        return typeNames.getOrDefault(t.rare, "special #" + t.rare) + " (" + rareCounts.getOrDefault(t.rare, 0) + " cards)";
    }

    static int tierBit(int ovr) {
        return ovr >= 75 ? 4 : ovr >= 65 ? 2 : 1;
    }

    // ---------------- odds ----------------

    public Odds question(ScreenParser.Read r) {
        Odds o = new Odds();
        o.slot = r.slot;
        o.value = r.current.s[r.slot];
        String pos = null, typeKey = null;
        int nation = -1, club = -1, league = -1;
        boolean unknownIcon = false;
        for (Clue c : classifyAll(r.hints)) {
            o.clues.add(c);
            if (c.kind == 'P') pos = c.pos;
            else if (c.kind == NATION) nation = c.id;
            else if (c.kind == CLUB) club = c.id;
            else if (c.kind == LEAGUE) league = c.id;
            else if (c.kind == TYPE) typeKey = c.typeKey;
        }
        lastClues = o.clues;
        lastCurrent = r.current;

        List<Card> baseHits = new ArrayList<>(), customHits = new ArrayList<>();
        for (Card c : base) {
            if ((c.isSpecial() || c.s[0] >= minBaseOvr) && matches(c, pos, nation, club, league)) baseHits.add(c);
        }
        for (Card c : customs) if (matches(c, pos, nation, club, league)) customHits.add(c);

        List<Card> pool = new ArrayList<>();
        if (typeKey != null) {
            TypeInfo t = types.get(typeKey);
            List<Card> typed = new ArrayList<>();
            for (Card c : customHits) if (typeKey.equals(c.typeKey)) typed.add(c);
            if (t != null && t.rare >= 0) {
                for (Card c : baseHits) {
                    if (c.rare != t.rare && !(t.rare <= 1 && c.rare <= 1)) continue;
                    // normal cards: the icon is gold, silver or bronze
                    if (t.rare <= 1 && t.tierMask != 0 && (tierBit(c.s[0]) & t.tierMask) == 0) continue;
                    pool.add(c);
                }
                pool.addAll(typed);
                o.poolNote = describeType(t);
            } else if (t != null && t.base > 0 && t.base >= 2 * t.custom) {
                for (Card c : baseHits) if ((tierBit(c.s[0]) & t.tierMask) != 0) pool.add(c);
                pool.addAll(typed);
                o.poolNote = "base cards (" + tierName(t.tierMask) + ")";
            } else if (!typed.isEmpty()) {
                pool.addAll(typed);
                o.poolNote = "special type " + typeKey + ", learned " + typed.size();
            } else {
                pool.addAll(baseHits);
                pool.addAll(customHits);
                o.poolNote = "new card-type icon: learns it after one reveal";
                unknownIcon = true;
            }
        } else {
            pool.addAll(baseHits);
            pool.addAll(customHits);
        }
        for (Card c : pool) {
            if (c.sameFace(r.current)) continue;
            int v = c.s[r.slot];
            if (v > o.value) o.hi++;
            else if (v < o.value) o.lo++;
            else continue;
            o.pool.add(c);
        }
        o.n = o.hi + o.lo;
        if (o.n == 0) {
            // nothing fits all hints: drop the least certain hint (card type, then club, league, nation)
            int[][] tries = {{nation, club, league}, {nation, -1, league}, {nation, club, -1}, {-1, club, league},
                    {nation, -1, -1}, {-1, -1, league}, {-1, club, -1}, {-1, -1, -1}};
            String[] what = {"the card type", "the club", "the league", "the nation", "club and league",
                    "club and nation", "league and nation", "every icon"};
            for (int i = 0; i < tries.length && o.n == 0; i++) {
                if (i == 0 && typeKey == null) continue;
                int[] t = tries[i];
                if (i > 0 && t[0] == nation && t[1] == club && t[2] == league) continue;
                for (Card c : base) {
                    if ((c.isSpecial() || c.s[0] >= minBaseOvr) && matches(c, pos, t[0], t[1], t[2])) count(o, c, r);
                }
                for (Card c : customs) if (matches(c, pos, t[0], t[1], t[2])) count(o, c, r);
                o.n = o.hi + o.lo;
                if (o.n > 0) o.poolNote = "nothing fits every hint: odds ignore " + what[i] + " (less sure)";
            }
        }
        if (unknownIcon && o.poolNote.isEmpty()) o.poolNote = "icon not recognised";
        return o;
    }

    private static void count(Odds o, Card c, ScreenParser.Read r) {
        if (c.sameFace(r.current)) return;
        int v = c.s[r.slot];
        if (v > o.value) o.hi++;
        else if (v < o.value) o.lo++;
        else return;
        o.pool.add(c);
    }

    private static boolean matches(Card c, String pos, int nation, int club) {
        if (pos != null && !pos.equals(c.pos)) return false;
        if (nation >= 0 && c.nation != nation) return false;
        if (club >= 0 && c.club != club) return false;
        return true;
    }

    private boolean matches(Card c, String pos, int nation, int club, int league) {
        if (!matches(c, pos, nation, club)) return false;
        return league < 0 || league(c) == league;
    }

    static String tierName(int mask) {
        StringBuilder b = new StringBuilder();
        if ((mask & 4) != 0) b.append("gold");
        if ((mask & 2) != 0) b.append(b.length() > 0 ? "/" : "").append("silver");
        if ((mask & 1) != 0) b.append(b.length() > 0 ? "/" : "").append("bronze");
        return b.length() == 0 ? "?" : b.toString();
    }

    // ---------------- learning from the reveal ----------------

    /** Call on a CORRECT / WRONG screen. Returns a short note of what was learned or fixed, or null. */
    public String reveal(ScreenParser.Read r) {
        if (lastClues == null || r.revealed == null) return null;
        String key = r.revealed.faceKey() + "|" + (lastCurrent == null ? "" : lastCurrent.faceKey());
        if (key.equals(learnedFor)) return null;
        if (r.revealedPrev != null && lastCurrent != null && !r.revealedPrev.sameFace(lastCurrent)) return null;
        // only trust a reading seen on 3 frames in a row (a misread must not "fix" a correct card)
        if (!key.equals(pendingKey)) {
            pendingKey = key;
            pendingCount = 1;
            return null;
        }
        if (++pendingCount < 3) return null;
        learnedFor = key;
        dirty = true;

        Card seen = r.revealed;
        Card match = exact(seen);
        boolean exactMatch = match != null;
        StringBuilder note = new StringBuilder();
        if (match == null) {
            match = closest(seen);
            if (match != null) {
                String what = diff(match, seen);
                update(match, seen.s, seen.pos, match.nation, match.club, match.rare);
                if (!match.custom) fixedIds.add(match.id);
                note.append("fixed ").append(name(match)).append(": ").append(what);
            }
        }
        if (match == null) {
            Card custom = new Card();
            custom.custom = true;
            custom.name = "special";
            System.arraycopy(seen.s, 0, custom.s, 0, 7);
            custom.pos = seen.pos;
            for (Clue c : lastClues) {
                if (c.kind == NATION) custom.nation = c.id;
                else if (c.kind == CLUB) custom.club = c.id;
                else if (c.kind == TYPE) {
                    TypeInfo t = typeFor(c);
                    t.custom++;
                    custom.typeKey = t.key;
                }
            }
            addCustom(custom);
            return "new card saved (" + customs.size() + " added)";
        }
        String icons = exactMatch ? learnIcons(match) : ""; // only learn icons from a sure match
        if (note.length() == 0) note.append(name(match)).append(" ✔");
        if (!icons.isEmpty()) note.append("\n").append(icons);
        return note.toString();
    }

    private Card exact(Card seen) {
        List<Card> hits = baseByFace.get(seen.faceKey());
        if (hits != null && !hits.isEmpty()) return hits.get(0);
        return customByFace.get(seen.faceKey());
    }

    /** The saved card that is most likely the same card with a few wrong numbers. */
    private Card closest(Card seen) {
        int nation = -1, club = -1, rare = -1;
        for (Clue c : lastClues) {
            if (c.kind == NATION) nation = c.id;
            if (c.kind == CLUB) club = c.id;
            if (c.kind == TYPE && c.typeKey != null) {
                TypeInfo t = types.get(c.typeKey);
                if (t != null && t.confirm >= 2) rare = t.rare;
            }
        }
        Card best = null;
        int bestEq = 0, bestDiff = Integer.MAX_VALUE;
        List<Card> all = new ArrayList<>(base);
        all.addAll(customs);
        for (Card c : all) {
            int eq = 0, diff = 0;
            for (int i = 0; i < 7; i++) {
                if (c.s[i] == seen.s[i]) eq++;
                diff += Math.abs(c.s[i] - seen.s[i]);
            }
            boolean samePos = seen.pos.equals(c.pos);
            if (!samePos || eq < 6 || diff > 4) continue; // one number off by a few points at most
            if (nation >= 0 && c.nation >= 0 && c.nation != nation) continue;
            if (club >= 0 && c.club >= 0 && c.club != club) continue;
            if (rare >= 0 && c.rare >= 0 && c.rare != rare && !(rare <= 1 && c.rare <= 1)) continue;
            if (eq > bestEq || (eq == bestEq && diff < bestDiff)) {
                best = c;
                bestEq = eq;
                bestDiff = diff;
            }
        }
        return best;
    }

    private static String diff(Card old, Card seen) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (old.s[i] != seen.s[i]) {
                b.append(b.length() > 0 ? ", " : "").append(Card.LABELS[i]).append(' ')
                        .append(old.s[i]).append('→').append(seen.s[i]);
            }
        }
        if (!seen.pos.equals(old.pos)) b.append(b.length() > 0 ? ", " : "").append(old.pos).append('→').append(seen.pos);
        return b.toString();
    }

    private static String name(Card c) {
        return c.name == null ? "card" : c.name;
    }

    /** Changes a saved card and keeps the lookup by face up to date. */
    private void update(Card c, int[] s, String pos, int nation, int club, int rare) {
        if (c.custom) customByFace.remove(c.faceKey());
        else {
            List<Card> l = baseByFace.get(c.faceKey());
            if (l != null) l.remove(c);
        }
        System.arraycopy(s, 0, c.s, 0, 7);
        c.pos = pos;
        c.nation = nation;
        c.club = club;
        c.rare = rare;
        if (c.custom) customByFace.put(c.faceKey(), c);
        else baseByFace.computeIfAbsent(c.faceKey(), k -> new ArrayList<>()).add(c);
        rareCounts.clear();
    }

    /**
     * Compares the hints of the question with the card that came. Wrong icon memories are replaced;
     * when an icon is very clearly recognised, the card's own nation / club / type is corrected instead.
     */
    private String learnIcons(Card card) {
        StringBuilder note = new StringBuilder();
        for (Clue c : lastClues) {
            if (c.kind == 'P' || c.fp == null) continue;
            if (c.kind == NATION) {
                if (c.id != card.nation) replaceRef(NATION, card.nation, c.fp);
                continue;
            }
            if (c.kind == CLUB) {
                if (c.id != card.club) replaceRef(CLUB, card.club, c.fp);
                continue;
            }
            if (c.kind == LEAGUE) {
                int lg = league(card);
                if (lg >= 0 && c.id != lg) replaceRef(LEAGUE, lg, c.fp);
                continue;
            }
            if (c.kind == UNKNOWN) {
                // could be any kind not already shown by another hint of this question
                java.util.Set<Character> shown = new java.util.HashSet<>();
                for (Clue o : lastClues) if (o != c) shown.add(o.kind);
                Unknown u = nearestUnknown(c.fp);
                if (u == null) {
                    u = new Unknown();
                    u.fp = c.fp;
                    unknowns.add(u);
                }
                if (!shown.contains(NATION) && card.nation >= 0) u.votes.merge("N:" + card.nation, 1, Integer::sum);
                if (!shown.contains(CLUB) && card.club >= 0) u.votes.merge("C:" + card.club, 1, Integer::sum);
                int lg = league(card);
                if (!shown.contains(LEAGUE) && lg >= 0) u.votes.merge("L:" + lg, 1, Integer::sum);
                if (!shown.contains(TYPE) && card.rare >= 0) u.votes.merge("T:" + typeRef(card), 1, Integer::sum);
                if (decided(u) != null) note.append("new icon learned ");
                continue;
            }
            if (c.kind != TYPE || card.rare < 0) continue;
            TypeInfo t = typeFor(c);
            if (t.fixed) continue; // known from MADFUT's own picture
            t.base++;
            int vote = card.rare <= 1 ? 0 : card.rare;
            t.votes.merge(vote, 1, Integer::sum);
            int best = t.rare, bestN = -1;
            for (Map.Entry<Integer, Integer> e : t.votes.entrySet()) {
                if (e.getValue() > bestN) { best = e.getKey(); bestN = e.getValue(); }
            }
            if (best != t.rare) t.tierMask = 0;
            t.rare = best;
            t.confirm = bestN;
            if (vote == 0 && best == 0) t.tierMask |= tierBit(card.s[0]);
        }
        return note.toString().trim();
    }

    /** One more reveal says this icon is (kind, id): count it. */
    private void replaceRef(char kind, int id, Fingerprint fp) {
        if (id < 0) return;
        for (Ref r : learnedRefs) {
            if (r.kind == kind && r.id == id && r.fp.distance(fp) < learnedMatch) {
                r.count++;
                return;
            }
        }
        learnedRefs.add(new Ref(kind, id, fp));
    }

    private TypeInfo typeFor(Clue c) {
        if (c.typeKey != null && types.containsKey(c.typeKey)) return types.get(c.typeKey);
        TypeInfo t = new TypeInfo();
        t.key = "T" + (types.size() + 1);
        while (types.containsKey(t.key)) t.key = t.key + "x";
        t.fp = c.fp;
        types.put(t.key, t);
        c.typeKey = t.key;
        return t;
    }

    private double refDist(char kind, int id, Fingerprint fp) {
        double best = Double.MAX_VALUE;
        for (Ref r : refs) if (r.kind == kind && r.id == id) best = Math.min(best, r.fp.distance(fp));
        return best;
    }

    // ---------------- text for the overlay ----------------

    public String describe(Clue c) {
        switch (c.kind) {
            case 'P': return c.pos;
            case NATION: return c.id < 0 ? "nation ?" : nations.getOrDefault(c.id, "nation " + c.id);
            case CLUB: return c.id < 0 ? "club ?" : clubs.getOrDefault(c.id, "club " + c.id);
            case LEAGUE: return c.id < 0 ? "league ?" : leagues.getOrDefault(c.id, "league " + c.id);
            case UNKNOWN: return "icon ?";
            default: {
                TypeInfo t = c.typeKey == null ? null : types.get(c.typeKey);
                if (t == null) return "type ?";
                if (t.rare >= 0) return describeType(t);
                if (t.base > 0 && t.base >= 2 * t.custom) return "type " + tierName(t.tierMask);
                return "type ? (new)";
            }
        }
    }

    public String format(Odds o, boolean details) {
        String stat = Card.LABELS[o.slot];
        StringBuilder b = new StringBuilder();
        if (o.n == 0) {
            b.append(stat).append(' ').append(o.value).append(": no matching cards yet");
        } else {
            boolean higher = o.hi >= o.lo;
            int pct = Math.round(100f * Math.max(o.hi, o.lo) / o.n);
            b.append(higher ? "▲ HIGHER " : "▼ LOWER ").append(pct).append('%')
                    .append("  (").append(Math.max(o.hi, o.lo)).append('/').append(o.n).append(')');
            b.append("\n").append(stat).append(' ').append(o.value);
            if (pct < 60 && o.n >= 3) b.append(" · close call: SKIP?");
            if (o.n < 5) b.append(" · few cards");
        }
        b.append("\n");
        for (int i = 0; i < o.clues.size(); i++) b.append(i == 0 ? "" : " · ").append(describe(o.clues.get(i)));
        if (!o.poolNote.isEmpty() && b.indexOf(o.poolNote) < 0) b.append("\n").append(o.poolNote);
        if (details && !o.pool.isEmpty()) {
            List<Card> sorted = new ArrayList<>(o.pool);
            sorted.sort((x, y) -> y.s[o.slot] - x.s[o.slot]);
            b.append("\n");
            int shown = 0;
            for (Card c : sorted) {
                if (shown++ >= 12) { b.append("\n…").append(sorted.size() - 12).append(" more"); break; }
                b.append(String.format(Locale.ROOT, "\n%2d  %s (%d %s)", c.s[o.slot],
                        c.name == null ? "?" : c.name, c.s[0], c.pos));
            }
        }
        return b.toString();
    }
}
