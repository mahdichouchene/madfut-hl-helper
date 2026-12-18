package com.mahdi.hlhelper.core;

/**
 * One card. s[0] = overall rating, s[1..6] = the six face stats in card order
 * (PAC SHO PAS DRI DEF PHY, or DIV HAN KIC REF SPD POS for goalkeepers).
 */
public final class Card {
    public int id = -1;
    public String name;
    public int[] s = new int[7];
    public String pos;           // primary position, e.g. "ST"
    public int nation = -1;      // EA nation id, -1 = unknown
    public int club = -1;        // EA club id, -1 = unknown
    public int league = -1;      // league id, -1 = unknown
    public boolean custom;       // learned while playing (special card), not from the EA database
    public String typeKey;       // card-type icon key for learned cards (null = unknown)
    public int rare = -1;        // card type id (FUT rareflag); 0/1 = normal gold/silver/bronze, -1 = unknown

    public boolean isSpecial() { return rare > 1; }

    public static final String[] LABELS = {"RATING", "PAC", "SHO", "PAS", "DRI", "DEF", "PHY"};
    public static final String[] GK_LABELS = {"RATING", "DIV", "HAN", "KIC", "REF", "SPD", "POS"};

    /** Stat slot asked by the question word (RATING, PAC, DIV ...), -1 if unknown. */
    public static int slotOf(String word) {
        if (word == null) return -1;
        String w = word.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z]", "");
        if (w.startsWith("RAT") || w.equals("OVR") || w.equals("OVERALL")) return 0;
        for (int i = 1; i < 7; i++) {
            if (w.equals(LABELS[i]) || w.equals(GK_LABELS[i])) return i;
        }
        return -1;
    }

    /** True when both cards show the same rating, position and six stats. */
    public boolean sameFace(Card o) {
        if (o == null || pos == null || o.pos == null || !pos.equals(o.pos)) return false;
        for (int i = 0; i < 7; i++) if (s[i] != o.s[i]) return false;
        return true;
    }

    public String faceKey() {
        StringBuilder b = new StringBuilder(pos == null ? "?" : pos);
        for (int v : s) b.append(':').append(v);
        return b.toString();
    }

    @Override
    public String toString() {
        return (name == null ? "?" : name) + " " + s[0] + " " + pos;
    }
}
