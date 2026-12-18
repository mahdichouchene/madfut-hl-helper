package com.mahdi.hlhelper;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;

/** Small draggable box drawn over MADFUT. Tap toggles the card list. */
final class Overlay {

    interface OnTap { void onTap(); }

    interface OnLongPress { void onLongPress(); }

    private final WindowManager wm;
    private final TextView view;
    private final WindowManager.LayoutParams lp;
    private final GradientDrawable bg = new GradientDrawable();
    private boolean shown;
    private int strokePx;

    @SuppressLint("ClickableViewAccessibility")
    Overlay(Context ctx, OnTap onTap, OnLongPress onLong) {
        wm = ctx.getSystemService(WindowManager.class);
        float d = ctx.getResources().getDisplayMetrics().density;
        view = new TextView(ctx);
        view.setTextColor(Color.WHITE);
        view.setTextSize(13);
        view.setPadding((int) (10 * d), (int) (6 * d), (int) (10 * d), (int) (6 * d));
        view.setMaxWidth((int) (300 * d));
        bg.setCornerRadius(12 * d);
        bg.setColor(0xD0101018);
        strokePx = (int) (2 * d);
        bg.setStroke(strokePx, 0xFF9B59FF);
        view.setBackground(bg);
        view.setText("HL Helper: open Higher or Lower");

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = (int) (8 * d);
        lp.y = (int) (40 * d);

        final float slop = 10 * d;
        view.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setTag(new float[]{e.getRawX(), e.getRawY(), lp.x, lp.y, 0, e.getEventTime()});
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float[] s = (float[]) v.getTag();
                    float dx = e.getRawX() - s[0], dy = e.getRawY() - s[1];
                    if (Math.abs(dx) > slop || Math.abs(dy) > slop) s[4] = 1;
                    if (s[4] == 1) {
                        lp.x = (int) (s[2] + dx);
                        lp.y = (int) (s[3] + dy);
                        if (shown) wm.updateViewLayout(view, lp);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    float[] s = (float[]) v.getTag();
                    if (s != null && s[4] == 0) {
                        if (e.getEventTime() - s[5] > 600) onLong.onLongPress();
                        else onTap.onTap();
                    }
                    return true;
                }
                default:
                    return false;
            }
        });
    }

    void show() {
        if (!shown) {
            wm.addView(view, lp);
            shown = true;
        }
    }

    void set(String text, int border) {
        view.setText(text);
        bg.setStroke(strokePx, border);
    }

    void remove() {
        if (shown) {
            try {
                wm.removeView(view);
            } catch (RuntimeException ignored) {
            }
            shown = false;
        }
    }
}
