package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

/** The picture on top of a page, running out into the background; opens up for the live picture behind it. */
final class Still extends View implements Target {
    private Bitmap a, b;
    private float f = 1, see, open;
    private ValueAnimator an, sv, cv;
    private String url;
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG), q = new Paint();
    private Shader down, up, side;
    /** Where the picture is, inside this view. */
    final RectF box = new RectF();
    Still(Context c) { super(c); }
    @Override public boolean hasOverlappingRendering() { return false; }

    void url(String u) {
        if (u != null && u.equals(url)) return;
        url = u;
        Picasso.get().cancelRequest(this);
        if (Img.req(getContext(), u) == null) show(null); else Img.backdrop(getContext(), u, this);
    }
    void bitmap(Bitmap x) { url = null; Picasso.get().cancelRequest(this); show(x); }
    Bitmap now() { return b; }

    private void show(Bitmap x) {
        if (x == b) return;
        a = b; b = x;
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(0, 1);
        an.setDuration(320);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); if (f >= 1) a = null; invalidate(); });
        an.start();
    }
    void reveal(boolean on) {
        if (sv != null) sv.cancel();
        sv = ValueAnimator.ofFloat(see, on ? 1 : 0);
        sv.setDuration(on ? 450 : 160);
        sv.addUpdateListener(v -> { see = (float) v.getAnimatedValue(); invalidate(); });
        sv.start();
    }
    void clear(boolean on) {
        if (cv != null) cv.cancel();
        cv = ValueAnimator.ofFloat(open, on ? 1 : 0);
        cv.setDuration(280);
        cv.addUpdateListener(v -> { open = (float) v.getAnimatedValue(); invalidate(); });
        cv.start();
    }

    @Override public void onBitmapLoaded(Bitmap x, Picasso.LoadedFrom l) { show(x); }
    @Override public void onBitmapFailed(Exception e, Drawable d) { show(null); }
    @Override public void onPrepareLoad(Drawable d) { }

    void place(RectF r) {
        if (box.equals(r)) return;
        box.set(r);
        float h = r.height();
        down = new LinearGradient(0, r.top + h * .42f, 0, r.bottom, new int[]{0x000e1011, 0x990e1011, U.BG}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        up = new LinearGradient(0, r.top, 0, r.top + U.px(72), 0x8c0e1011, 0x000e1011, Shader.TileMode.CLAMP);
        side = r.width() >= getWidth() - 2 ? null : new LinearGradient(U.rtl ? r.right : r.left, 0, U.rtl ? r.right - r.width() * .45f : r.left + r.width() * .45f, 0, U.BG, 0x000e1011, Shader.TileMode.CLAMP);
        invalidate();
    }

    private void pic(Canvas c, Bitmap x, float al) {
        if (al <= 0) return;
        if (x == null || x.isRecycled()) { q.setShader(null); q.setColor(U.PANEL); q.setAlpha((int) (255 * al)); c.drawRect(box, q); return; }
        float s = Math.max(box.width() / x.getWidth(), box.height() / x.getHeight());
        Matrix m = new Matrix();
        m.setScale(s, s);
        m.postTranslate(box.left + (box.width() - x.getWidth() * s) / 2, box.top + (box.height() - x.getHeight() * s) * .25f);
        p.setAlpha((int) (255 * al));
        c.save();
        c.clipRect(box);
        c.drawBitmap(x, m, p);
        c.restore();
    }
    @Override protected void onDraw(Canvas c) {
        if (box.isEmpty()) return;
        if (see < 1) { if (f < 1) pic(c, a, 1 - see); pic(c, b, f * (1 - see)); }
        if (open >= 1) return;
        q.setColor(0xff000000);
        int al = (int) (255 * (1 - open));
        q.setShader(down); q.setAlpha(al); c.drawRect(box.left, box.top + box.height() * .4f, box.right, box.bottom + 1, q);
        q.setShader(up); q.setAlpha(al); c.drawRect(box.left, box.top, box.right, box.top + U.px(72), q);
        if (side != null) { q.setShader(side); q.setAlpha(al); c.drawRect(box, q); }
        q.setShader(null);
    }
}
