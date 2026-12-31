package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

/**
 * Full screen picture with a crossfade. Turns transparent to reveal live video behind it.
 * Picture and shades are put together once, in the background, into a single opaque image:
 * a TV box cannot repaint a handful of full screen layers sixty times a second.
 */
final class Back extends View implements Target {
    private static final int W = 960, H = 540;
    private static final java.util.concurrent.ExecutorService WORK = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static Bitmap shade;
    private Bitmap a, b, ca, cb;
    private float f = 1, see = 0, open;
    private ValueAnimator an, sv, cv;
    private int turn;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect all = new Rect();
    private String url;

    Back(Context c) {
        super(c);
        if (shade == null) { shade = Bitmap.createBitmap(W / 4, H / 4, Bitmap.Config.ARGB_8888); shades(new Canvas(shade), W / 4f, H / 4f); }
        cb = mix(null);
    }

    @Override protected void onSizeChanged(int w, int h, int x, int y) { all.set(0, 0, w, h); }
    @Override public boolean hasOverlappingRendering() { return false; }

    private static void shades(Canvas c, float w, float h) {
        Paint q = new Paint(Paint.DITHER_FLAG);
        q.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x4d0e1011, 0x8c0e1011, 0xeb0e1011, 0xf50e1011}, new float[]{0, .36f, .6f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, q);
        q.setShader(new LinearGradient(U.rtl ? w : 0, 0, U.rtl ? 0 : w, 0, new int[]{0xe60e1011, 0x800e1011, 0x000e1011}, new float[]{0, .48f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, q);
    }

    /** Picture (or a soft light where there is none) under its shades. */
    private static Bitmap mix(Bitmap x) {
        Bitmap o = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(o);
        c.drawColor(U.BG);
        Paint q = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (x == null || x.isRecycled()) {
            q.setShader(new RadialGradient(U.rtl ? W * .2f : W * .8f, H * .1f, W * .62f, 0xff1e2224, 0x001e2224, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, H, q);
        } else c.drawBitmap(x, fit(x, W, H), q);
        shades(c, W, H);
        o.setHasAlpha(false);
        return o;
    }

    private static Matrix fit(Bitmap x, float w, float h) {
        Matrix m = new Matrix();
        float s = Math.max(w / x.getWidth(), h / x.getHeight());
        m.setScale(s, s);
        m.postTranslate((w - x.getWidth() * s) / 2, (h - x.getHeight() * s) * .2f);
        return m;
    }

    void url(String u) {
        if (u != null && u.equals(url)) return;
        url = u;
        Picasso.get().cancelRequest(this);
        if (Img.req(getContext(), u) == null) show(null);
        else Img.backdrop(getContext(), u, this);
    }
    Bitmap now() { return b; }
    void bitmap(Bitmap x) { url = null; Picasso.get().cancelRequest(this); show(x); }

    private void show(Bitmap x) {
        if (x == b) return;
        int t = ++turn;
        // without menus the bare picture is shown, at once
        if (open > 0) swap(x, null);
        WORK.execute(() -> {
            final Bitmap m;
            try { m = mix(x); } catch (Throwable e) { Hooks.log(e); return; }
            post(() -> { if (t != turn) return; if (b == x && cb == null) { cb = m; invalidate(); } else swap(x, m); });
        });
    }

    private void swap(Bitmap x, Bitmap m) {
        a = b; ca = cb;
        b = x; cb = m;
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(0, 1);
        an.setDuration(420);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); if (f >= 1) a = ca = null; invalidate(); });
        an.start();
    }

    void reveal(boolean on) {
        if (sv != null) sv.cancel();
        sv = ValueAnimator.ofFloat(see, on ? 1 : 0);
        sv.setDuration(on ? 600 : 250);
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

    // small pictures and logos look broken when stretched over the whole screen
    @Override public void onBitmapLoaded(Bitmap x, Picasso.LoadedFrom l) { show(x.getWidth() < 380 || x.getWidth() == x.getHeight() && x.getWidth() < 900 ? null : x); }
    @Override public void onBitmapFailed(Exception e, Drawable d) { show(null); }
    @Override public void onPrepareLoad(Drawable d) { }

    private void full(Canvas c, Bitmap x, float al) {
        if (x == null || al <= 0) return;
        p.setAlpha((int) (255 * al));
        c.drawBitmap(x, null, all, p);
    }
    private void bare(Canvas c, Bitmap x, float al) {
        if (x == null || x.isRecycled() || al <= 0) return;
        p.setAlpha((int) (255 * al));
        c.drawBitmap(x, fit(x, getWidth(), getHeight()), p);
    }

    @Override protected void onDraw(Canvas c) {
        if (open == 0 && cb != null) {
            if (see > 0) full(c, shade, 1);
            if (ca != null && f < 1) { full(c, ca, 1 - see); full(c, cb, f * (1 - see)); }
            else full(c, cb, 1 - see);
            return;
        }
        if (see < 1) {
            c.drawColor(U.mix(U.BG, U.BG & 0xffffff, see));
            bare(c, a, (1 - f) * (1 - see));
            bare(c, b, f * (1 - see));
        }
        if (open < 1) full(c, shade, 1 - open);
    }
}
