package com.mahdi.hlhelper.core;

/** A piece of text found on screen by OCR, with its box in pixels. */
public final class OcrEl {
    public final String text;
    public final int l, t, r, b;

    public OcrEl(String text, int l, int t, int r, int b) {
        this.text = text == null ? "" : text.trim();
        this.l = l;
        this.t = t;
        this.r = r;
        this.b = b;
    }

    public float cx() { return (l + r) / 2f; }

    public float cy() { return (t + b) / 2f; }

    /** Upper-case letters only. */
    public String letters() {
        return text.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z]", "");
    }

    /** The number in the text (non-digits removed), or -1. */
    public int number() {
        String d = text.replaceAll("[^0-9]", "");
        if (d.isEmpty() || d.length() > 3) return -1;
        return Integer.parseInt(d);
    }
}
