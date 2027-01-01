// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.text.StaticLayout;
import android.view.View;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

/** A card drawn in one view, so long rows stay cheap on slow boxes. */
final class Card extends View implements Target {
    interface OnAspect { void aspect(boolean tall); }

    M m;
    private Bitmap pic;
    private Drawable app;
    private String loaded;
    private float f;
    private ValueAnimator an;
    private int kind = -1, w, h;
    OnAspect onAspect;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), img = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG),
            tint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint t24 = U.paint(24, 2, U.INK), t19 = U.paint(19, 0, U.DIM), t22 = U.paint(22, 2, U.INK), t30 = U.paint(31, 3, U.INK);
    private final RectF r = new RectF();
    private static Shader low;
    private final Matrix mx = new Matrix();

    Card(Context c) {
        super(c);
        setFocusable(true);
        setFocusableInTouchMode(true);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(U.px(4));
        ring.setColor(U.INK);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
    }

    static int[] size(int k) {
        switch (k) {
                        case M.POSTER: case M.ALL: return new int[]{264, 392};
            case M.LIVE: case M.WIDE: return new int[]{400, 312};
            case M.LOGO: return new int[]{300, 254};
            case M.BTN: return new int[]{340, 84};
            default: return new int[]{250, 306};
        }
    }

    /** The picture on a card for this item, and how large it is asked for. */
    static String url(M m) {
        if (m.live || m.image == null || m.kind == M.ALL || m.logo != null || m.icon != null) return null;
        return m.kind == M.POSTER ? m.image.replace("/w185/", "/w342/") : m.kind == M.WIDE ? m.image.replace("/w185/", "/w500/") : m.image;
    }
    static int box(int kind) { return U.px(kind == M.POSTER ? 400 : 440); }

    void bind(M n) {
        boolean same = m != null && m.key.equals(n.key) && kind == n.kind;
        m = n;
        Logos.soon(n.logo);
        if (kind != n.kind) {
            kind = n.kind;
            int[] s = size(kind);
            w = U.px(s[0]); h = U.px(s[1]);
            requestLayout();
        }
        setContentDescription(m.live ? m.name + ", " + m.title : m.title);
        String url = url(m);
        if (m.live) {
            pic = Preview.frame(m.channel);
            loaded = null;
        } else if (!same || (url != null && !url.equals(loaded))) {
            Picasso.get().cancelRequest(this);
            pic = null;
            app = null;
            loaded = url;
            if (kind == M.APP) try { app = getContext().getPackageManager().getApplicationIcon(m.key.substring(1)); } catch (Throwable ignored) { }
            else Img.into(getContext(), url, box(kind), this);
        }
        invalidate();
    }

    void frame() { if (m != null && m.live) { pic = Preview.frame(m.channel); invalidate(); } }

    void recycle() { Picasso.get().cancelRequest(this); if (m == null || !m.live) loaded = null; pic = null; app = null; m = null; }

    @Override public void onBitmapLoaded(Bitmap b, Picasso.LoadedFrom x) {
        // what imgur sends instead of a deleted picture
        if (b.getWidth() == 161 && b.getHeight() == 81) { pic = null; invalidate(); return; }
        pic = b;
        if (onAspect != null && (kind == M.WIDE || kind == M.POSTER)) onAspect.aspect(b.getHeight() > b.getWidth() * 1.15f);
        invalidate();
    }
    @Override public void onBitmapFailed(Exception e, Drawable d) { pic = null; invalidate(); }
    @Override public void onPrepareLoad(Drawable d) { }

    @Override public boolean hasOverlappingRendering() { return false; }
    @Override protected void onMeasure(int a, int b) { setMeasuredDimension(w, h); }

    @Override protected void onFocusChanged(boolean on, int d, Rect p) {
        super.onFocusChanged(on, d, p);
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(on ? 0 : f, on ? 1 : 0);
        an.setDuration(on ? 180 : 120);
        an.setInterpolator(U.EASE);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
        an.start();
    }

    private void cover(Canvas c, Bitmap b, float l, float t, float rr, float bb) {
        float s = Math.max((rr - l) / b.getWidth(), (bb - t) / b.getHeight());
        mx.setScale(s, s);
        mx.postTranslate(l + (rr - l - b.getWidth() * s) / 2, t + (bb - t - b.getHeight() * s) * (kind == M.POSTER ? .3f : .5f));
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        sh.setLocalMatrix(mx);
        img.setShader(sh);
    }

    private void logo(Canvas c, Bitmap b, float l, float t, float rr, float bb, int align, int color) {
        float s = Math.min((rr - l) / b.getWidth(), (bb - t) / b.getHeight()), bw = b.getWidth() * s, bh = b.getHeight() * s;
        float x = align == 0 ? (l + rr - bw) / 2 : U.rtl ? rr - bw : l;
        r.set(x, t + (bb - t - bh) / 2, x + bw, t + (bb - t + bh) / 2);
        tint.setColorFilter(color == 0 ? null : new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(b, null, r, tint);
    }

    private void flat(int color) { fill.setShader(null); fill.setColor(color); }

    @Override protected void onDraw(Canvas c) {
        if (m == null) return;
        switch (kind) {
            case M.POSTER: poster(c); break;
            case M.ALL: all(c); break;
            case M.LIVE: case M.WIDE: wide(c); break;
            case M.LOGO: channel(c); break;
            case M.BTN: button(c); break;
            default: tile(c);
        }
    }

    private void frame(Canvas c, float hh) {
        if (f <= 0) return;
        float o = U.px(2 + 5 * f);
        ring.setAlpha((int) (255 * f));
        r.set(-o, -o, w + o, hh + o);
        c.drawRoundRect(r, U.px(U.RC) + o, U.px(U.RC) + o, ring);
    }

    private void picture(Canvas c, float hh) {
        float R = U.px(U.RC);
        r.set(0, 0, w, hh);
        if (pic != null) {
            cover(c, pic, 0, 0, w, hh);
            r.set(0, 0, w, hh);
            c.drawRoundRect(r, R, R, img);
        } else {
            flat(U.LO);
            c.drawRoundRect(r, R, R, fill);
        }
    }

    private void marks(Canvas c, float hh) {
        if (m.watched) {
            float s = U.px(38), x = U.rtl ? U.px(12) : w - s - U.px(12);
            fill.setShader(null);
            fill.setColor(0xd90e1011);
            c.drawCircle(x + s / 2, U.px(12) + s / 2, s / 2, fill);
            U.icon(c, "check", x + U.px(8), U.px(20), U.px(22), U.ACC);
        }
        if (m.fav) U.icon(c, "heart", U.rtl ? U.px(14) : w - U.px(42), U.px(14), U.px(28), U.ACC);
        if (m.progress > 0) {
            // flush with the lower edge, cut by the corners of the card
            float z = w * Math.min(1, m.progress);
            r.set(0, 0, w, hh);
            c.save();
            c.clipRect(0, hh - U.px(8), w, hh);
            flat(0x8c000000);
            c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
            c.clipRect(U.rtl ? w - z : 0, hh - U.px(8), U.rtl ? w : z, hh);
            fill.setColor(U.ACC);
            c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
            c.restore();
        }
    }

    private void text(Canvas c, String x, TextPaint p, float hh, int lines) {
        StaticLayout l = Txt.layout(x, p, w - U.px(36), lines, true);
        c.save();
        c.translate(U.px(18), (hh - l.getHeight()) / 2f);
        l.draw(c);
        c.restore();
    }

    private void poster(Canvas c) {
        picture(c, h);
        if (pic == null) { t24.setColor(U.SOFT); text(c, m.title, t24, h, 5); }
        marks(c, h);
        frame(c, h);
    }

    private void all(Canvas c) {
        float R = U.px(U.RC);
        r.set(0, 0, w, h);
        flat(U.mix(U.LO, U.HI, f));
        c.drawRoundRect(r, R, R, fill);
        c.save();
        if (U.rtl) c.scale(-1, 1, w / 2f, 0);
        U.icon(c, "go", (w - U.px(44)) / 2f, U.px(124), U.px(44), U.ACC);
        c.restore();
        t24.setColor(U.INK);
        StaticLayout l = Txt.layout(m.title, t24, w - U.px(60), 3, true);
        c.save();
        c.translate(U.px(30), U.px(196));
        l.draw(c);
        c.restore();
        frame(c, h);
    }

    private void wide(Canvas c) {
        float hh = U.px(225);
        if (m.live) {
            picture(c, hh);
            Bitmap lg = U.logo(m.logo);
            float y = U.px(150);
            if (low == null) low = new LinearGradient(0, U.px(90), 0, hh, 0, 0xd9000000, Shader.TileMode.CLAMP);
            fill.setShader(low);
            r.set(0, 0, w, hh);
            c.save();
            c.clipRect(0, U.px(90), w, hh);
            c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
            c.restore();
            if (lg != null) { if (U.rtl) logo(c, lg, w - U.px(180), y, w - U.px(20), U.px(203), 1, 0); else logo(c, lg, U.px(20), y, U.px(180), U.px(203), 1, 0); }
            else { t30.setColor(U.INK); U.line(c, m.name, t30, U.px(20), w - U.px(20), U.px(198)); }
        } else if (m.logo != null || (m.icon != null && m.kind != M.WIDE)) {
            picture(c, hh);
            Bitmap lg = U.logo(m.logo);
            if (lg != null) logo(c, lg, U.px(100), U.px(60), w - U.px(100), U.px(165), 0, 0);
        } else {
            picture(c, hh);
            if (pic == null) {
                if ("radio".equals(m.icon)) U.icon(c, "radio", (w - U.px(72)) / 2f, U.px(76), U.px(72), 0x66ffffff);
                else if ("plus".equals(m.icon)) U.icon(c, "plus", (w - U.px(84)) / 2f, U.px(70), U.px(84), U.INK);
                else { t24.setColor(U.SOFT); text(c, m.title, t24, hh, 3); }
            }
        }
        marks(c, hh);
        frame(c, hh);
        t24.setColor(U.INK);
        t19.setColor(U.DIM);
        U.line(c, m.title, t24, U.px(4), w - U.px(4), hh + U.px(43));
        U.line(c, m.live || m.sub.length() > 0 ? m.sub : m.desc.replace('\n', ' '), t19, U.px(4), w - U.px(4), hh + U.px(71));
    }

    /** A channel from a playlist: its logo whole, or its name when the picture is gone. */
    private void channel(Canvas c) {
        float hh = U.px(169);
        flat(U.LO);
        r.set(0, 0, w, hh);
        c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), fill);
        if (pic != null) logo(c, pic, U.px(44), U.px(28), w - U.px(44), hh - U.px(28), 0, 0);
        else { t24.setColor(U.SOFT); text(c, m.title, t24, hh, 3); }
        frame(c, hh);
        t24.setColor(U.INK);
        U.line(c, m.title, t24, U.px(4), w - U.px(4), hh + U.px(43));
    }

    private void button(Canvas c) {
        r.set(0, 0, w, h);
        fill.setShader(null);
        fill.setColor(U.mix(U.HI, U.INK, f));
        c.drawRoundRect(r, U.px(U.RB), U.px(U.RB), fill);
        int ink = U.mix(U.INK, U.DARK, f);
        U.icon(c, m.icon, U.rtl ? w - U.px(60) : U.px(28), (h - U.px(32)) / 2f, U.px(32), ink);
        t24.setColor(ink);
        U.line(c, m.title, t24, U.px(U.rtl ? 20 : 78), w - U.px(U.rtl ? 78 : 20), U.px(51));
    }

    private void tile(Canvas c) {
        float hh = w;
        Bitmap lg = U.logo(m.logo);
        picture(c, hh);
        if (lg != null) logo(c, lg, U.px(42), U.px(55), w - U.px(42), hh - U.px(55), 0, 0);
        else if (app != null) { int a = U.px(56); app.setBounds(a, a, w - a, (int) hh - a); app.draw(c); }
        else if (m.icon != null && kind != M.RADIO) U.icon(c, m.icon, (w - U.px(84)) / 2f, (hh - U.px(84)) / 2, U.px(84), U.INK);
        else if (pic == null) { t30.setColor(U.INK); text(c, m.name, t30, hh, 3); }
        frame(c, hh);
        t24.setColor(U.INK);
        U.center(c, m.name, t24, 0, w, hh + U.px(46));
    }
}
