package com.mahdi.hlhelper;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.MediaStore;

import com.mahdi.hlhelper.core.Engine;
import com.mahdi.hlhelper.core.OcrEl;
import com.mahdi.hlhelper.core.ScreenParser;

import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Long-press on the overlay: saves the screen plus what the helper read, as one picture to send back. */
final class Debug {

    static String describe(Engine engine, ScreenParser.Read r, Engine.Odds o, List<OcrEl> words) {
        StringBuilder b = new StringBuilder();
        b.append("HL Helper ").append(BuildConfigInfo.VERSION).append('\n');
        b.append("cards=").append(engine.baseCount()).append(" specials=").append(engine.customCount())
                .append(" types=").append(engine.typeCount()).append(" minOvr=").append(engine.minBaseOvr).append('\n');
        b.append("screen: ").append(r.kind).append("  stat=").append(r.statWord).append(" slot=").append(r.slot).append('\n');
        if (r.current != null) b.append("current: ").append(r.current.pos).append(' ').append(Arrays.toString(r.current.s)).append('\n');
        if (r.revealed != null) b.append("revealed: ").append(r.revealed.pos).append(' ').append(Arrays.toString(r.revealed.s)).append('\n');
        if (r.revealedPrev != null) b.append("prev: ").append(r.revealedPrev.pos).append(' ').append(Arrays.toString(r.revealedPrev.s)).append('\n');
        for (ScreenParser.Hint h : r.hints) {
            b.append("hint ").append(h.index).append(": ")
                    .append(h.pos != null ? h.pos : String.format(Locale.ROOT, "icon aspect %.2f", h.fp.aspect)).append('\n');
        }
        if (o != null) {
            for (Engine.Clue c : o.clues) {
                b.append("clue ").append(c.kind).append(" id=").append(c.id).append(" type=").append(c.typeKey)
                        .append(String.format(Locale.ROOT, " d=%.1f ", c.dist)).append(engine.describe(c)).append('\n');
            }
            b.append(String.format(Locale.ROOT, "odds: value=%d hi=%d lo=%d n=%d %s%n", o.value, o.hi, o.lo, o.n, o.poolNote));
        }
        b.append("OCR:\n");
        int n = 0;
        for (OcrEl e : words) {
            b.append(e.text).append('@').append((int) e.cx()).append(',').append((int) e.cy()).append("  ");
            if (++n % 6 == 0) b.append('\n');
        }
        return b.toString();
    }

    /** Draws the text in a panel on the right of the screenshot and saves it to Pictures/HLHelper. */
    static String save(Context ctx, Bitmap screen, String text) {
        int panel = 1000;
        Bitmap out = Bitmap.createBitmap(screen.getWidth() + panel, screen.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(Color.BLACK);
        c.drawBitmap(screen, 0, 0, null);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(24);
        p.setTypeface(Typeface.MONOSPACE);
        float y = 40;
        for (String line : text.split("\n")) {
            // wrap long lines
            while (line.length() > 70) {
                c.drawText(line.substring(0, 70), screen.getWidth() + 16, y, p);
                line = line.substring(70);
                y += 30;
            }
            c.drawText(line, screen.getWidth() + 16, y, p);
            y += 30;
            if (y > out.getHeight() - 10) break;
        }
        String name = "hl_" + System.currentTimeMillis() + ".png";
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/HLHelper");
        ContentResolver cr = ctx.getContentResolver();
        Uri uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        if (uri == null) return null;
        try (OutputStream os = cr.openOutputStream(uri)) {
            if (os == null) return null;
            out.compress(Bitmap.CompressFormat.PNG, 100, os);
        } catch (Exception e) {
            return null;
        } finally {
            out.recycle();
        }
        return name;
    }

    /** Version text without needing the BuildConfig feature. */
    static final class BuildConfigInfo {
        static String VERSION = "?";
    }
}
