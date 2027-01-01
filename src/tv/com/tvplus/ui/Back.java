// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Full screen picture with a crossfade. Turns transparent to reveal live video behind it. The pictures come ready from Art. */
final class Back extends View {
    private Bitmap a, b, ca, cb = Art.plain();
    private float f = 1, see = 0, open;
    private ValueAnimator an, sv, cv;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect all = new Rect();
    private String key;
    private long asked;

    Back(Context c) { super(c); }

    @Override protected void onSizeChanged(int w, int h, int x, int y) { all.set(0, 0, w, h); }
    @Override public boolean hasOverlappingRendering() { return false; }

    /** The picture with this name; null for none. */
    void show(String k) {
        if (k == null ? key == null : k.equals(key)) return;
        key = k;
        if (k == null) { put(null); return; }
        asked = android.os.SystemClock.uptimeMillis();
        Art.want(k, x -> { if (k.equals(key)) { if (Fix.TRACE) Hooks.log("art " + (android.os.SystemClock.uptimeMillis() - asked) + " ms " + k); put(x); } });
    }
    /** The same name stands for a newer picture now. */
    void renew(String k) { if (k != null && k.equals(key)) { key = null; show(k); } }
    Bitmap now() { return b; }

    private void put(Art.Pic x) {
        Bitmap r = x == null ? null : x.raw, m = x == null || x.mix == null ? Art.plain() : x.mix;
        if (m == cb) { b = r; return; }
        // changed again in the middle of a change: on from what is mostly to be seen
        if (f >= .5f) { a = b; ca = cb; }
        b = r; cb = m;
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(0, 1);
        an.setDuration(200);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); if (f >= 1) a = ca = null; invalidate(); });
        f = 0;
        an.start();
    }

    void reveal(boolean on) {
        if (sv != null) sv.cancel();
        if (!on && see == 0) return;
        sv = ValueAnimator.ofFloat(see, on ? 1 : 0);
        sv.setDuration(on ? 400 : 160);
        sv.addUpdateListener(v -> { see = (float) v.getAnimatedValue(); invalidate(); });
        sv.start();
    }

    /** Without menus there is nothing to read, so the shade goes too. */
    void clear(boolean on) {
        if (cv != null) cv.cancel();
        cv = ValueAnimator.ofFloat(open, on ? 1 : 0);
        cv.setDuration(on ? 380 : 320);
        cv.setInterpolator(U.EASE);
        cv.addUpdateListener(v -> { open = (float) v.getAnimatedValue(); invalidate(); });
        cv.start();
    }

    private void full(Canvas c, Bitmap x, float al) {
        if (x == null || al <= 0) return;
        p.setAlpha((int) (255 * al));
        c.drawBitmap(x, null, all, p);
    }
    private void bare(Canvas c, Bitmap x, float al) {
        if (x == null || x.isRecycled() || al <= 0) return;
        p.setAlpha((int) (255 * al));
        c.drawBitmap(x, Art.fit(x, getWidth(), getHeight()), p);
    }

    @Override protected void onDraw(Canvas c) {
        if (open == 0) {
            if (see > 0) full(c, Art.shade(), 1);
            if (ca != null && f < 1) { full(c, ca, 1 - see); full(c, cb, f * (1 - see)); }
            else full(c, cb, 1 - see);
            return;
        }
        if (see < 1) {
            c.drawColor(U.mix(U.BG, U.BG & 0xffffff, see));
            bare(c, a, (1 - f) * (1 - see));
            bare(c, b, f * (1 - see));
        }
        if (open < 1) full(c, Art.shade(), 1 - open);
    }
}
