package com.mahdi.hlhelper.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns one screenshot (pixels + OCR text) of MADFUT's Higher or Lower screen into
 * structured data. Positions are fractions of the screen size, measured on a
 * 1080 x 2340 phone.
 */
public final class ScreenParser {

    public enum Kind { NONE, QUESTION, REVEAL }

    public static final class Hint {
        public String pos;            // position text if this hint is a position (e.g. "ST")
        public Fingerprint fp;        // icon fingerprint otherwise
        public int index;             // 0..2 from the top
    }

    public static final class Read {
        public Kind kind = Kind.NONE;
        public int slot = -1;               // asked stat
        public String statWord;
        public Card current;                // card on screen in a question
        public List<Hint> hints = new ArrayList<>();
        public Card revealed;               // right card on a CORRECT / WRONG screen
        public Card revealedPrev;           // left card on a CORRECT / WRONG screen
        public boolean correct;
    }

    public static final Set<String> POSITIONS = new HashSet<>();
    private static final Set<String> STAT_LABELS = new HashSet<>();

    static {
        Collections.addAll(POSITIONS, "GK", "CB", "LB", "RB", "LWB", "RWB", "CDM", "CM", "CAM",
                "LM", "RM", "LW", "RW", "ST", "CF");
        for (int i = 1; i < 7; i++) {
            STAT_LABELS.add(Card.LABELS[i]);
            STAT_LABELS.add(Card.GK_LABELS[i]);
        }
    }

    // ---- geometry (fractions of width / height) ----
    static final float HINT_X = 0.887f;
    static final float[] HINT_Y = {0.3910f, 0.4637f, 0.5350f};
    static final float RING_R = 0.061f;      // ring radius / width
    static final float ICON_R = 0.052f;      // icon area radius / width

    private static final Pattern Q = Pattern.compile("NEXT\\s*([A-Z]{3,6})\\s*BE");

    public Read parse(int w, int h, int[] px, List<OcrEl> lines, List<OcrEl> words) {
        Read r = new Read();
        String all = joinLetters(lines);

        if (all.contains("CORRECT") || all.contains("WRONG")) {
            r.kind = Kind.REVEAL;
            r.correct = all.contains("CORRECT");
            r.revealed = readCard(words, w, h, 0.55f, 0.97f, 0.54f, 0.70f, 0.55f, 0.70f);
            r.revealedPrev = readCard(words, w, h, 0.03f, 0.47f, 0.03f, 0.20f, 0.05f, 0.20f);
            if (r.revealed == null) r.kind = Kind.NONE;
            return r;
        }

        Matcher m = Q.matcher(all);
        if (!m.find()) return r;
        r.statWord = m.group(1);
        r.slot = Card.slotOf(r.statWord);
        if (r.slot < 0) return r;
        r.current = readCard(words, w, h, 0.27f, 0.75f, 0.24f, 0.46f, 0.28f, 0.43f);
        if (r.current == null) return r;

        for (int i = 0; i < HINT_Y.length; i++) {
            int cx = Math.round(HINT_X * w), cy = Math.round(HINT_Y[i] * h);
            if (!hasRing(px, w, h, cx, cy, Math.round(RING_R * w))) continue;
            Hint hint = new Hint();
            hint.index = i;
            int ir = Math.round(ICON_R * w);
            for (OcrEl e : words) {
                float dx = e.cx() - cx, dy = e.cy() - cy;
                if (dx * dx + dy * dy < ir * ir && POSITIONS.contains(e.letters())) {
                    hint.pos = e.letters();
                }
            }
            if (hint.pos == null) {
                hint.fp = Fingerprint.fromCircle(px, w, h, cx, cy, ir);
                if (hint.fp == null) continue;
            }
            r.hints.add(hint);
        }
        if (r.hints.isEmpty()) return r;
        r.kind = Kind.QUESTION;
        return r;
    }

    private static String joinLetters(List<OcrEl> lines) {
        StringBuilder b = new StringBuilder();
        for (OcrEl l : lines) {
            b.append(' ').append(l.text.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9 ]", " "));
        }
        return b.toString().replaceAll("\\s+", " ");
    }

    /** Purple ring of a hint circle: look on its left half (the right half touches the NEXT CARD panel). */
    static boolean hasRing(int[] px, int w, int h, int cx, int cy, int r) {
        double[] angles = {Math.PI, Math.PI * 0.75, Math.PI * 1.25, Math.PI * 1.5};
        int hits = 0;
        for (double a : angles) {
            boolean found = false;
            for (int rr = r - 8; rr <= r + 8 && !found; rr++) {
                int x = cx + (int) Math.round(Math.cos(a) * rr);
                int y = cy - (int) Math.round(Math.sin(a) * rr);
                if (x < 0 || y < 0 || x >= w || y >= h) continue;
                int c = px[y * w + x];
                int R = (c >> 16) & 0xff, G = (c >> 8) & 0xff, B = c & 0xff;
                if (B >= 140 && B > R + 30 && B > G + 70) found = true;
            }
            if (found) hits++;
        }
        return hits >= 3;
    }

    /**
     * Reads rating, position and the six stats of a card whose stats lie between x0 and x1.
     * Rating is searched in x [rx0, rx1], position in x [px0, px1].
     */
    static Card readCard(List<OcrEl> words, int w, int h, float x0, float x1,
                         float rx0, float rx1, float px0, float px1) {
        List<OcrEl> labels = new ArrayList<>();
        List<OcrEl> values = new ArrayList<>();
        for (OcrEl e : words) {
            float fx = e.cx() / w, fy = e.cy() / h;
            if (fx < x0 || fx > x1) continue;
            if (fy >= 0.515f && fy <= 0.548f && STAT_LABELS.contains(e.letters())) labels.add(e);
            int n = e.number();
            if (fy >= 0.535f && fy <= 0.575f && n >= 1 && n <= 99 && e.letters().isEmpty()) values.add(e);
        }
        if (labels.size() < 3) return null;
        values.sort((a, b) -> Float.compare(a.cx(), b.cx()));
        Card c = new Card();
        if (values.size() == 6) {
            for (int i = 0; i < 6; i++) c.s[i + 1] = values.get(i).number();
        } else {
            // match each value to the label above it
            labels.sort((a, b) -> Float.compare(a.cx(), b.cx()));
            if (labels.size() != 6) return null;
            for (int i = 0; i < 6; i++) {
                OcrEl lab = labels.get(i), best = null;
                float bd = 0.05f * w;
                for (OcrEl v : values) {
                    float d = Math.abs(v.cx() - lab.cx());
                    if (d < bd) { bd = d; best = v; }
                }
                if (best == null) return null;
                c.s[i + 1] = best.number();
            }
        }
        for (OcrEl e : words) {
            float fx = e.cx() / w, fy = e.cy() / h;
            if (fx >= rx0 && fx <= rx1 && fy >= 0.355f && fy <= 0.405f) {
                int n = e.number();
                if (n >= 40 && n <= 99) c.s[0] = n;
            }
            if (fx >= px0 && fx <= px1 && fy >= 0.395f && fy <= 0.43f && POSITIONS.contains(e.letters())) {
                c.pos = e.letters();
            }
        }
        if (c.s[0] == 0 || c.pos == null) return null;
        return c;
    }
}
