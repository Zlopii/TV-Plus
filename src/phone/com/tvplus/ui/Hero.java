// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;

/** Text over and under the picture on top. On Home it turns through the live channels like pages. */
final class Hero extends View {
    interface Owner { void turn(int d); void tap(); float base(); }
    private final Owner o;
    private final boolean pager;
    private final TextPaint t, m = U.paint(13, 1, U.SOFT), d = U.paint(14.5f, 0, U.SOFT), b = U.paint(14, 2, U.DARK);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF(), pill = new RectF();
    private M x;
    private StaticLayout title, desc;
    private boolean all, cut, down;
    private int n, at;
    private float dx, x0, y0;
    private int move;
    private final int slop;

    Hero(Context c, Owner o, boolean pager) {
        super(c);
        this.o = o;
        this.pager = pager;
        t = U.paint(pager ? 22 : 26, 3, U.INK);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClickable(true);
        setLayoutParams(new androidx.recyclerview.widget.GridLayoutManager.LayoutParams(-1, -2));
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
    }

    void set(M m) { x = m; setContentDescription(m.live ? m.name + ", " + m.title : m.title); build(getWidth()); if (!pager) requestLayout(); invalidate(); }
    void pages(int count, int now) { n = count; at = now; invalidate(); }

    private float room(int w) { return Math.min(w, U.px(620)) - U.px(32); }
    private void build(int w) {
        if (x == null || w == 0) return;
        float ww = room(w);
        if (pager) return;
        title = Txt.layout(x.title.replace('\n', ' '), t, (int) ww, 3, false);
        String s = x.desc.replaceAll("\\s*\\n\\s*", "\n").trim();
        desc = null;
        cut = false;
        if (!s.isEmpty()) {
            StaticLayout full = Txt.layout(s, d, (int) ww, 60, false);
            cut = full.getLineCount() > 4;
            desc = all || !cut ? full : Txt.layout(s, d, (int) ww, 4, false);
        }
    }
    private float textTop() { return o.base() - U.px(pager ? 8 : 40); }

    @Override protected void onMeasure(int a, int bb) {
        int w = MeasureSpec.getSize(a);
        build(w);
        float h;
        if (pager) h = o.base() + U.px(94);
        else { h = textTop(); if (title != null) h += title.getHeight() + U.px(30) + (desc == null ? 0 : desc.getHeight() + U.px(8)); h += U.px(12); }
        setMeasuredDimension(w, Math.round(h));
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: if (an != null) { an.cancel(); an = null; dx = 0; } x0 = e.getX(); y0 = e.getY(); move = 0; down = true; invalidate(); return true;
            case MotionEvent.ACTION_MOVE:
                float mx = e.getX() - x0, my = e.getY() - y0;
                if (move == 0 && Math.hypot(mx, my) > slop) { move = pager && n > 1 && Math.abs(mx) > Math.abs(my) ? 1 : 2; down = false; if (move == 1) getParent().requestDisallowInterceptTouchEvent(true); invalidate(); }
                if (move == 1) { dx = mx; invalidate(); }
                return true;
            case MotionEvent.ACTION_UP:
                down = false;
                if (move == 1 && Math.abs(dx) > U.px(40)) { int s = dx > 0 == U.rtl ? 1 : -1; float from = dx; o.turn(s); glide(-from * .5f); }
                else if (move == 1) glide(dx);
                else if (move == 0) { performClick(); if (pager) o.tap(); else if (cut) { all = !all; build(getWidth()); requestLayout(); } }
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL: down = false; glide(dx); return true;
        }
        return true;
    }
    private android.animation.ValueAnimator an;
    private void glide(float from) {
        android.animation.ValueAnimator v = an = android.animation.ValueAnimator.ofFloat(from, 0);
        v.setDuration(300);
        v.setInterpolator(U.EASE);
        v.addUpdateListener(z -> { dx = (float) z.getAnimatedValue(); invalidate(); });
        v.start();
    }

    @Override protected void onDraw(Canvas c) {
        if (x == null) return;
        if (pager) home(c); else page(c);
    }

    private void home(Canvas c) {
        float w = getWidth(), in = U.px(16), y = textTop(), al = 1 - Math.min(.9f, Math.abs(dx) / (w * .5f));
        String go = U.t("Watch", "צפייה");
        float pz = b.measureText(go) + U.px(48), ph = U.px(38);
        c.save();
        c.translate(dx, 0);
        int ia = (int) (255 * al);
        t.setAlpha(ia); m.setAlpha(ia); q.setAlpha(ia);
        Bitmap lg = U.logo(x.logo);
        float top = y - U.px(24);
        if (x.live) {
            if (lg != null) {
                float hh = U.px(24), ww = Math.min(U.px(90), lg.getWidth() * hh / lg.getHeight());
                hh = ww * lg.getHeight() / lg.getWidth();
                r.set(U.rtl ? w - in - ww : in, top + (U.px(24) - hh) / 2, U.rtl ? w - in : in + ww, top + (U.px(24) + hh) / 2);
                c.drawBitmap(lg, null, r, q);
            } else if (!x.name.equals(x.title)) { b.setColor(U.INK); b.setAlpha(ia); U.line(c, x.name, b, in, w - in, top + U.px(18)); }
        }
        pill.set(U.rtl ? in : w - in - pz, y + U.px(10), U.rtl ? in + pz : w - in, y + U.px(10) + ph);
        float a = U.rtl ? pill.right + U.px(12) : in, e = U.rtl ? w - in : pill.left - U.px(12);
        U.line(c, x.title.replace('\n', ' '), t, a, e, y + U.px(26));
        StringBuilder s = new StringBuilder();
        for (String i : x.meta) if (i.length() > 0) s.append(s.length() > 0 ? "   " : "").append(i);
        U.line(c, s, m, a, e, y + U.px(48));
        if (x.live) {
            q.setColor(down ? U.SOFT : U.INK); q.setAlpha(ia);
            c.drawRoundRect(pill, ph / 2, ph / 2, q);
            b.setColor(U.DARK); b.setAlpha(ia);
            float z = U.px(16);
            U.icon(c, "play", U.rtl ? pill.right - U.px(14) - z : pill.left + U.px(14), pill.centerY() - z / 2, z, U.DARK);
            c.drawText(go, U.rtl ? pill.left + U.px(16) : pill.right - U.px(16) - b.measureText(go), pill.centerY() - (b.ascent() + b.descent()) / 2, b);
            if (x.progress >= 0) {
                float yy = y + U.px(66), p = (w - 2 * in) * Math.min(1, x.progress), h = U.px(1.5f);
                q.setColor(0xffffff); q.setAlpha((int) (51 * al));
                r.set(in, yy - h, w - in, yy + h); c.drawRoundRect(r, h, h, q);
                q.setColor(U.ACC); q.setAlpha(ia);
                r.set(U.rtl ? w - in - p : in, yy - h, U.rtl ? w - in : in + p, yy + h); c.drawRoundRect(r, h, h, q);
            }
        }
        c.restore();
        if (n > 1 && n <= 24) {
            float g = Math.min(U.px(12), (w - 2 * in) / n), l = (w - g * (n - 1)) / 2, yy = y + U.px(84);
            for (int i = 0; i < n; i++) { q.setColor(i == at ? U.INK : 0x40ffffff); float cx = l + (U.rtl ? n - 1 - i : i) * g; c.drawCircle(cx, yy, U.px(i == at ? 3 : 2.5f), q); }
        }
        q.setAlpha(255);
    }

    private void put(Canvas c, StaticLayout l, float y) { float in = U.px(16); c.save(); c.translate(U.rtl ? getWidth() - in - l.getWidth() : in, y); l.draw(c); c.restore(); }
    private void page(Canvas c) {
        if (title == null) return;
        float y = textTop(), w = getWidth(), in = U.px(16);
        put(c, title, y);
        y += title.getHeight() + U.px(20);
        StringBuilder s = new StringBuilder();
        for (String i : x.meta) if (i.length() > 0) s.append(s.length() > 0 ? "   " : "").append(i);
        U.line(c, s, m, in, w - in, y);
        y += U.px(18);
        if (desc != null) put(c, desc, y);
    }
}
