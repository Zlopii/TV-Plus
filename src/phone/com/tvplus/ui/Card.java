// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

/** A card drawn in one view: inside a row that slides, in a grid, or as a full-width line of a list. */
final class Card extends View implements Target {
    interface OnAspect { void aspect(boolean tall); }
    static final int ROW = 0, GRID = 1, LIST = 2;

    M m;
    private Bitmap pic;
    private Drawable app;
    private String loaded;
    private float f;
    private ValueAnimator an, shown;
    /** How far the picture has come up; 1 when it was there at once. */
    private float there = 1;
    private int kind = -1, w, h;
    private final int form;
    boolean chosen, first;
    OnAspect onAspect;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
            tint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint t = U.paint(14, 2, U.INK), s = U.paint(12, 1, U.DIM), big = U.paint(17, 3, U.INK), b16 = U.paint(16, 2, U.INK);
    private final RectF r = new RectF();
    private final Matrix mx = new Matrix();

    Card(Context c, int form) {
        super(c);
        this.form = form;
        setClickable(true);
        setLongClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
    }

    /** Width and height in a sliding row. */
    static float[] size(int k) {
        switch (k) {
            case M.POSTER: case M.ALL: return new float[]{116, 174};
            case M.LIVE: case M.WIDE: return new float[]{212, 119 + 46};
            case M.LOGO: return new float[]{128, 78 + 28};
            default: return new float[]{100, 100 + 28};
        }
    }
    /** Columns of a grid that is w dp wide; 1 means lines of a list. */
    static int columns(int k, float w) {
        switch (k) {
            case M.POSTER: case M.ALL: return w < 500 ? 3 : w < 760 ? 5 : 6;
            case M.LIVE: case M.WIDE: case M.LOGO: return w < 560 ? 1 : w < 900 ? 2 : 3;
            case M.BTN: return w < 560 ? 2 : 4;
            default: return w < 500 ? 3 : w < 760 ? 5 : 6;
        }
    }

    @Override protected void onMeasure(int a, int b) {
        if (form == ROW || kind < 0) { float[] z = size(Math.max(0, kind)); w = U.px(z[0]); h = U.px(z[1]); }
        else {
            w = MeasureSpec.getSize(a);
            if (kind == M.BTN) h = U.px(52);
            else if (form == LIST) h = U.px(kind == M.LOGO ? 76 : 96);
            else if (kind == M.POSTER || kind == M.ALL) h = Math.round(w * 1.5f);
            else h = w + U.px(28);
        }
        setMeasuredDimension(w, h);
    }

    /** The picture on a card for this item, and how large it is asked for. */
    static String url(M m) {
        if (m.live || m.image == null || m.kind == M.ALL || m.kind == M.BTN || m.logo != null || m.icon != null) return null;
        return m.kind == M.POSTER ? m.image.replace("/w185/", "/w342/") : m.kind == M.WIDE ? m.image.replace("/w185/", "/w500/") : m.image;
    }
    static int box(int kind) { return U.px(kind == M.POSTER ? 130 : 220); }

    private void come() {
        shown = ValueAnimator.ofFloat(0, 1);
        shown.setDuration(240);
        there = 0;
        shown.addUpdateListener(v -> { there = (float) v.getAnimatedValue(); invalidate(); });
        shown.start();
    }
    private void still() { if (shown != null) { shown.cancel(); shown = null; } there = 1; }

    void bind(M n) {
        if (n == null) return;
        boolean same = m != null && m.key.equals(n.key) && kind == n.kind;
        m = n;
        Logos.soon(n.logo);
        if (kind != n.kind) { kind = n.kind; requestLayout(); }
        setContentDescription(m.live ? m.name + ", " + m.title : m.title);
        String url = url(m);
        if (m.live) {
            pic = Preview.frame(m.channel);
            loaded = null;
        } else if (!same || (url != null && !url.equals(loaded))) {
            Picasso.get().cancelRequest(this);
            still();
            pic = null;
            app = null;
            loaded = url;
            if (kind == M.APP) try { app = getContext().getPackageManager().getApplicationIcon(m.key.substring(1)); } catch (Throwable ignored) { }
            else Img.into(getContext(), url, box(kind), this);
        }
        invalidate();
    }

    void frame() { if (m != null && m.live) { pic = Preview.frame(m.channel); invalidate(); } }
    void recycle() { Picasso.get().cancelRequest(this); still(); if (m == null || !m.live) loaded = null; pic = null; app = null; m = null; }

    @Override public void onBitmapLoaded(Bitmap b, Picasso.LoadedFrom x) {
        // what imgur sends instead of a deleted picture
        if (b.getWidth() == 161 && b.getHeight() == 81) { pic = null; invalidate(); return; }
        if (pic == null && x != Picasso.LoadedFrom.MEMORY && Flow.on()) come();
        pic = b;
        if (onAspect != null && (kind == M.WIDE || kind == M.POSTER)) onAspect.aspect(b.getHeight() > b.getWidth() * 1.15f);
        invalidate();
    }
    @Override public void onBitmapFailed(Exception e, Drawable d) { pic = null; invalidate(); }
    @Override public void onPrepareLoad(Drawable d) { }
    @Override public boolean hasOverlappingRendering() { return false; }

    /** The finger is down: the large picture of the page that opens in a moment starts now. */
    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (e.getAction() == android.view.MotionEvent.ACTION_DOWN && m != null && m.kind == M.POSTER && m.backdrop != null) Art.want(Stage.art(getContext(), m), x -> { });
        return super.onTouchEvent(e);
    }
    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        float to = isPressed() ? 1 : 0;
        if (an != null) an.cancel();
        if (to == f) return;
        an = ValueAnimator.ofFloat(f, to);
        an.setDuration(to > 0 ? 90 : 240);
        an.setInterpolator(U.EASE);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
        an.start();
    }

    private void flat(int color) { fill.setShader(null); fill.setColor(color); }

    private void cover(Bitmap b, float l, float tt, float rr, float bb) {
        float k = Math.max((rr - l) / b.getWidth(), (bb - tt) / b.getHeight());
        mx.setScale(k, k);
        mx.postTranslate(l + (rr - l - b.getWidth() * k) / 2, tt + (bb - tt - b.getHeight() * k) * (kind == M.POSTER ? .3f : .5f));
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        sh.setLocalMatrix(mx);
        img.setShader(sh);
    }
    private void logo(Canvas c, Bitmap b, float l, float tt, float rr, float bb, boolean mid) {
        float k = Math.min((rr - l) / b.getWidth(), (bb - tt) / b.getHeight()), bw = b.getWidth() * k, bh = b.getHeight() * k;
        float x = mid ? (l + rr - bw) / 2 : U.rtl ? rr - bw : l;
        r.set(x, tt + (bb - tt - bh) / 2, x + bw, tt + (bb - tt + bh) / 2);
        c.drawBitmap(b, null, r, tint);
    }
    private void picture(Canvas c, float l, float tt, float rr, float bb) {
        float R = U.px(U.RC);
        if (pic != null && !pic.isRecycled() && kind != M.LOGO) {
            r.set(l, tt, rr, bb);
            if (there < 1) { flat(U.LO); c.drawRoundRect(r, R, R, fill); }
            cover(pic, l, tt, rr, bb);
            img.setAlpha((int) (255 * there));
            c.drawRoundRect(r, R, R, img);
        } else {
            flat(U.LO);
            r.set(l, tt, rr, bb);
            c.drawRoundRect(r, R, R, fill);
            if (kind == M.LOGO && pic != null) logo(c, pic, l + U.px(14), tt + U.px(10), rr - U.px(14), bb - U.px(10), true);
        }
    }
    private void middle(Canvas c, String x, TextPaint p, float l, float tt, float rr, float bb, int lines) {
        StaticLayout y = Txt.layout(x, p, (int) (rr - l) - U.px(16), lines, true);
        c.save();
        c.translate(l + U.px(8), (tt + bb - y.getHeight()) / 2f);
        y.draw(c);
        c.restore();
    }

    private void marks(Canvas c, float l, float tt, float rr, float bb) {
        if (m.watched) {
            float z = U.px(22), x = U.rtl ? l + U.px(6) : rr - z - U.px(6);
            flat(0xd90e1011);
            c.drawCircle(x + z / 2, tt + U.px(6) + z / 2, z / 2, fill);
            U.icon(c, "check", x + U.px(4), tt + U.px(10), U.px(14), U.ACC);
        }
        if (m.fav) U.icon(c, "heart", U.rtl ? l + U.px(7) : rr - U.px(25), tt + U.px(7), U.px(18), U.ACC);
        if (m.progress > 0) {
            float z = (rr - l) * Math.min(1, m.progress), R = U.px(U.RC), y = bb - U.px(4);
            r.set(l, tt, rr, bb);
            c.save();
            c.clipRect(l, y, rr, bb);
            flat(pic == null ? 0x40ffffff : 0x8c000000);
            c.drawRoundRect(r, R, R, fill);
            c.clipRect(U.rtl ? rr - z : l, y, U.rtl ? rr : l + z, bb);
            flat(U.ACC);
            c.drawRoundRect(r, R, R, fill);
            c.restore();
        }
    }

    /** What is on the picture of a channel or an episode. */
    private void face(Canvas c, float l, float tt, float rr, float bb) {
        picture(c, l, tt, rr, bb);
        float hh = bb - tt;
        Bitmap lg = U.logo(m.logo);
        if (m.live) {
            fill.setColor(0xff000000);
            fill.setShader(new LinearGradient(0, tt + hh * .4f, 0, bb, 0, 0xd9000000, Shader.TileMode.CLAMP));
            r.set(l, tt, rr, bb);
            c.save();
            c.clipRect(l, tt + hh * .4f, rr, bb);
            c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
            c.restore();
            fill.setShader(null);
            float in = U.px(10), top = bb - Math.min(U.px(38), hh * .42f), low = bb - U.px(10);
            if (lg != null) logo(c, lg, U.rtl ? rr - in - U.px(84) : l + in, top, U.rtl ? rr - in : l + in + U.px(84), low, false);
            else { TextPaint p = form == LIST ? t : big; p.setColor(U.INK); U.line(c, m.name, p, l + in, rr - in, bb - U.px(13)); }
        } else if (lg != null) logo(c, lg, l + U.px(30), tt + hh * .25f, rr - U.px(30), bb - hh * .25f, true);
        else if (pic == null) {
            String i = "radio".equals(m.icon) || "plus".equals(m.icon) ? m.icon : null;
            if (i != null) U.icon(c, i, (l + rr - U.px(36)) / 2, (tt + bb - U.px(36)) / 2, U.px(36), U.SOFT);
            else if (form != LIST) { t.setColor(U.SOFT); middle(c, m.title, t, l, tt, rr, bb, 3); }
            else U.icon(c, "play", (l + rr - U.px(28)) / 2, (tt + bb - U.px(28)) / 2, U.px(28), U.OFF);
        }
        marks(c, l, tt, rr, bb);
    }

    @Override protected void onDraw(Canvas c) {
        if (m == null) return;
        c.save();
        float k = 1 - (form == LIST ? .015f : .04f) * f;
        c.scale(k, k, w / 2f, h / 2f);
        t.setColor(U.INK);
        s.setColor(U.DIM);
        if (kind == M.BTN) button(c);
        else if (form == LIST) line(c);
        else switch (kind) {
            case M.POSTER:
                picture(c, 0, 0, w, h);
                if (pic == null) { t.setColor(U.SOFT); middle(c, m.title, t, 0, 0, w, h, 5); }
                marks(c, 0, 0, w, h);
                break;
            case M.ALL: all(c); break;
            case M.LIVE: case M.WIDE: {
                float hh = h - U.px(46);
                face(c, 0, 0, w, hh);
                U.line(c, m.title, t, U.px(1), w - U.px(1), hh + U.px(21));
                U.line(c, m.live || m.sub.length() > 0 ? m.sub : m.desc.replace('\n', ' '), s, U.px(1), w - U.px(1), hh + U.px(39));
                break;
            }
            case M.LOGO: {
                float hh = h - U.px(28);
                face(c, 0, 0, w, hh);
                U.line(c, m.title, t, U.px(1), w - U.px(1), hh + U.px(21));
                break;
            }
            default: tile(c);
        }
        c.restore();
    }

    private void line(Canvas c) {
        float ph = h - U.px(14), pw = kind == M.LOGO ? U.px(96) : ph * 16 / 9, top = U.px(7), l = U.rtl ? w - pw : 0;
        if (chosen || f > 0) {
            flat(U.mix(chosen ? U.PANEL : 0x001a1d1f, U.HI, f));
            r.set(-U.px(8), 0, w + U.px(8), h);
            c.drawRoundRect(r, U.px(14), U.px(14), fill);
        }
        face(c, l, top, l + pw, top + ph);
        float a = U.rtl ? 0 : pw + U.px(14), b = U.rtl ? w - pw - U.px(14) : w;
        String sub = m.live ? (m.title.equals(m.name) ? m.sub : m.name + "  ·  " + m.sub) : m.sub, more = m.live ? (m.meta.length > 1 ? m.meta[1] : "") : m.desc.replace('\n', ' ').trim();
        if (sub.isEmpty()) { sub = more; more = ""; }
        t.setColor(chosen ? U.ACC : U.INK);
        StaticLayout y = Txt.layout(m.title.replace('\n', ' '), t, (int) (b - a), sub.isEmpty() ? 3 : 2, false);
        float g = U.px(18), all = y.getHeight() + (sub.isEmpty() ? 0 : g) + (more.isEmpty() || y.getLineCount() > 1 ? 0 : g), at = (h - all) / 2;
        c.save();
        c.translate(a, at);
        y.draw(c);
        c.restore();
        at += y.getHeight();
        if (!sub.isEmpty()) U.line(c, sub, s, a, b, at + U.px(14));
        if (!more.isEmpty() && y.getLineCount() == 1) { s.setColor(U.OFF); U.line(c, more, s, a, b, at + g + U.px(14)); }
    }

    private void all(Canvas c) {
        flat(U.mix(U.LO, U.HI, f));
        r.set(0, 0, w, h);
        c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
        c.save();
        if (U.rtl) c.scale(-1, 1, w / 2f, 0);
        U.icon(c, "go", (w - U.px(26)) / 2f, h * .32f, U.px(26), U.ACC);
        c.restore();
        t.setColor(U.INK);
        StaticLayout l = Txt.layout(m.title, t, w - U.px(20), 3, true);
        c.save();
        c.translate(U.px(10), h * .54f);
        l.draw(c);
        c.restore();
    }

    private void button(Canvas c) {
        flat(first ? U.mix(U.INK, U.SOFT, f) : U.mix(U.HI, 0xff3b4043, f));
        r.set(0, 0, w, h);
        c.drawRoundRect(r, U.px(U.RB), U.px(U.RB), fill);
        int ink = first ? U.DARK : U.INK;
        b16.setColor(ink);
        float z = U.px(20), tw = Math.min(w - U.px(56), b16.measureText(m.title)), a = (w - tw - z - U.px(8)) / 2;
        U.icon(c, m.icon, U.rtl ? w - a - z : a, (h - z) / 2, z, ink);
        U.line(c, m.title, b16, U.rtl ? a : a + z + U.px(8), U.rtl ? w - a - z - U.px(8) : a + z + U.px(9) + tw, h / 2f - (b16.ascent() + b16.descent()) / 2);
    }

    private void tile(Canvas c) {
        float hh = h - U.px(28), z = U.px(34);
        Bitmap lg = U.logo(m.logo);
        picture(c, 0, 0, w, hh);
        if (lg != null) logo(c, lg, w * .16f, hh * .24f, w * .84f, hh * .76f, true);
        else if (app != null) { int a = (int) (w * .23f); app.setBounds(a, a, w - a, (int) hh - a); app.draw(c); }
        else if (m.icon != null && kind != M.RADIO) U.icon(c, m.icon, (w - z) / 2, (hh - z) / 2, z, U.INK);
        else if (pic == null) { t.setColor(U.INK); middle(c, m.name, t, 0, 0, w, hh, 3); }
        marks(c, 0, 0, w, hh);
        t.setColor(U.INK);
        // a slightly smaller name rather than one that is cut off
        float full = t.getTextSize(), z2 = t.measureText(m.name);
        if (z2 > w) t.setTextSize(full * Math.max(.8f, w / z2));
        U.center(c, m.name, t, 0, w, hh + U.px(20));
        t.setTextSize(full);
    }
}
