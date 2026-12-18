package com.mahdi.hlhelper.core;

/**
 * Small colour "fingerprint" of an icon (flag, club badge, card-type icon).
 * The icon is cut to the bounding box of its non-dark pixels, then averaged
 * into a GRID x GRID colour grid. Two fingerprints are compared with
 * {@link #distance(Fingerprint)} (0 = identical, larger = more different).
 *
 * Pure Java on ARGB int arrays, so the same code runs on the phone (Bitmap.getPixels)
 * and on the build server (ImageIO) when the reference flags/badges are prepared.
 */
public final class Fingerprint {
    public static final int GRID = 12;
    /** A pixel is "background" when all its channels are below this. */
    public static final int DARK = 42;

    public final int[] rgb;      // GRID*GRID*3 values 0..255
    public final float aspect;   // bbox width / height

    public Fingerprint(int[] rgb, float aspect) {
        this.rgb = rgb;
        this.aspect = aspect;
    }

    private static boolean isBg(int argb) {
        int a = (argb >>> 24) & 0xff;
        if (a < 128) return true;
        int r = (argb >> 16) & 0xff, g = (argb >> 8) & 0xff, b = argb & 0xff;
        return r < DARK && g < DARK && b < DARK;
    }

    /** Purple glow of the hint circle's ring (not part of the icon). */
    private static boolean isGlow(int c) {
        int r = (c >> 16) & 0xff, g = (c >> 8) & 0xff, b = c & 0xff;
        return b > r && r > g + 25 && b > g + 60;
    }

    /** Fingerprint of what is drawn inside a circle of radius r centred on (cx, cy). */
    public static Fingerprint fromCircle(int[] px, int w, int h, int cx, int cy, int r) {
        int x0 = Math.max(0, cx - r), x1 = Math.min(w - 1, cx + r);
        int y0 = Math.max(0, cy - r), y1 = Math.min(h - 1, cy + r);
        int[] rows = new int[y1 - y0 + 1], cols = new int[x1 - x0 + 1];
        long r2 = (long) r * r;
        int count = 0;
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                long dx = x - cx, dy = y - cy;
                if (dx * dx + dy * dy > r2) continue;
                int c = px[y * w + x];
                if (isBg(c) || isGlow(c)) continue;
                rows[y - y0]++;
                cols[x - x0]++;
                count++;
            }
        }
        if (count < 40) return null;
        int[] ry = span(rows), rx = span(cols);
        if (ry == null || rx == null) return null;
        return sample(px, w, x0 + rx[0], y0 + ry[0], x0 + rx[1], y0 + ry[1], cx, cy, r2);
    }

    /** First and last index whose count is a real part of the icon (drops thin stray edges). */
    private static int[] span(int[] counts) {
        int max = 0;
        for (int c : counts) max = Math.max(max, c);
        int thr = Math.max(3, max / 6);
        int a = -1, b = -1;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] >= thr) {
                if (a < 0) a = i;
                b = i;
            }
        }
        return a < 0 ? null : new int[]{a, b};
    }

    /** Fingerprint of a whole reference image (transparent background allowed). */
    public static Fingerprint fromImage(int[] px, int w, int h) {
        int bx0 = Integer.MAX_VALUE, by0 = Integer.MAX_VALUE, bx1 = -1, by1 = -1, count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (isBg(px[y * w + x])) continue;
                count++;
                if (x < bx0) bx0 = x;
                if (x > bx1) bx1 = x;
                if (y < by0) by0 = y;
                if (y > by1) by1 = y;
            }
        }
        if (count < 10) return null;
        return sample(px, w, bx0, by0, bx1, by1, 0, 0, -1);
    }

    private static Fingerprint sample(int[] px, int w, int bx0, int by0, int bx1, int by1,
                                      int cx, int cy, long r2) {
        int bw = bx1 - bx0 + 1, bh = by1 - by0 + 1;
        int[] out = new int[GRID * GRID * 3];
        for (int gy = 0; gy < GRID; gy++) {
            int sy0 = by0 + gy * bh / GRID, sy1 = Math.max(sy0 + 1, by0 + (gy + 1) * bh / GRID);
            for (int gx = 0; gx < GRID; gx++) {
                int sx0 = bx0 + gx * bw / GRID, sx1 = Math.max(sx0 + 1, bx0 + (gx + 1) * bw / GRID);
                long sr = 0, sg = 0, sb = 0;
                int n = 0;
                for (int y = sy0; y < sy1; y++) {
                    for (int x = sx0; x < sx1; x++) {
                        int c = px[y * w + x];
                        if (r2 >= 0) {
                            long dx = x - cx, dy = y - cy;
                            if (dx * dx + dy * dy > r2) c = 0xff000000;
                        }
                        int a = (c >>> 24) & 0xff;
                        // composite over black
                        sr += ((c >> 16) & 0xff) * a / 255;
                        sg += ((c >> 8) & 0xff) * a / 255;
                        sb += (c & 0xff) * a / 255;
                        n++;
                    }
                }
                int i = (gy * GRID + gx) * 3;
                if (n > 0) {
                    out[i] = (int) (sr / n);
                    out[i + 1] = (int) (sg / n);
                    out[i + 2] = (int) (sb / n);
                }
            }
        }
        return new Fingerprint(out, bw / (float) bh);
    }

    /** Mean absolute colour difference (0..255) plus a penalty for different shapes. */
    public double distance(Fingerprint o) {
        long sum = 0;
        for (int i = 0; i < rgb.length; i++) sum += Math.abs(rgb[i] - o.rgb[i]);
        double colour = sum / (double) rgb.length;
        double shape = Math.abs(Math.log(aspect / o.aspect));
        return colour + 60.0 * shape;
    }

    public String encode() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(java.util.Locale.ROOT, "%.4f", aspect));
        for (int v : rgb) sb.append(',').append(v);
        return sb.toString();
    }

    public static Fingerprint decode(String s) {
        String[] p = s.split(",");
        int[] rgb = new int[p.length - 1];
        for (int i = 1; i < p.length; i++) rgb[i - 1] = Integer.parseInt(p[i]);
        return new Fingerprint(rgb, Float.parseFloat(p[0]));
    }
}
