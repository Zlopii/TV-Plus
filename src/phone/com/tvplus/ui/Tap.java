// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Every button of the phone version: an icon, a text or both, at least 48 dp for the finger, giving way a little when touched. */
final class Tap extends View {
    static final int BARE = 0, SOFT = 1, FULL = 2, GLASS = 3;
    private String icon, text;
    private final int look;
    private final float size;
    private final TextPaint p;
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float f;
    private ValueAnimator an;
    /** Small number inside the turning arrows. */
    String mark;
    boolean on, mirror;
    private static TextPaint tiny;

    Tap(Context c, String icon, String text, int look, float iconSize, Runnable act) {
        super(c);
        this.icon = icon; this.text = text; this.look = look; size = iconSize;
        p = U.paint(look == FULL ? 16 : 14, 2, U.INK);
        setContentDescription(text);
        setClickable(true);
        setOnClickListener(v -> act.run());
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
    }
    Tap say(String s) { setContentDescription(s); return this; }
    void set(String i, String t) { if (i != null && i.equals(icon) && (t == null ? text == null : t.equals(text))) return; icon = i; text = t; if (t != null) setContentDescription(t); requestLayout(); invalidate(); }

    /** Width it wants with a height of h. */
    int wants(int h) { return text == null ? h : Math.round(p.measureText(text)) + U.px(icon == null ? 32 : size + 40); }

    @Override protected void onMeasure(int a, int b) {
        int h = MeasureSpec.getMode(b) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(b) : U.px(48);
        setMeasuredDimension(MeasureSpec.getMode(a) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(a) : wants(h), h);
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        float to = isPressed() ? 1 : 0;
        if (an != null) an.cancel();
        if (to == f) return;
        an = ValueAnimator.ofFloat(f, to);
        an.setDuration(to > 0 ? 80 : 220);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
        an.start();
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        int ink = look == FULL ? U.DARK : on ? U.ACC : U.INK;
        c.save();
        float k = 1 - .06f * f;
        c.scale(k, k, w / 2, h / 2);
        if (look != BARE) {
            float in = look == GLASS ? 0 : U.px(3);
            q.setColor(look == FULL ? U.mix(U.INK, U.SOFT, f) : look == SOFT ? U.mix(U.HI, 0xff3b4043, f) : U.mix(0x66000000, 0x8c3b4043, f));
            r.set(0, in, w, h - in);
            float R = text == null ? h / 2 : Math.min(h / 2, U.px(U.RB));
            c.drawRoundRect(r, R, R, q);
        } else if (f > 0) { q.setColor(U.mix(0x00ffffff, 0x26ffffff, f)); c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, q); }
        float z = U.px(size), x = text == null ? (w - z) / 2 : 0, all = text == null ? 0 : p.measureText(text) + (icon == null ? 0 : z + U.px(8));
        if (text != null) x = U.rtl ? (w + all) / 2 - z : (w - all) / 2;
        if (icon != null) {
            c.save();
            if (mirror && U.rtl) c.scale(-1, 1, x + z / 2, 0);
            U.icon(c, icon, x, (h - z) / 2, z, ink);
            c.restore();
            if (mark != null) { if (tiny == null) tiny = U.paint(11, 3, U.INK); U.center(c, mark, tiny, x, x + z, h / 2 + U.px(4.5f)); }
        }
        if (text != null) {
            p.setColor(ink);
            c.drawText(text, U.rtl ? (w - all) / 2 : (w + all) / 2 - p.measureText(text), h / 2 - (p.ascent() + p.descent()) / 2, p);
        }
        c.restore();
    }
}
