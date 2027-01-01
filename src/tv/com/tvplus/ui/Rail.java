// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.util.*;

/** The side list: icons (or small bars) at rest, names when opened. One view, no child layouts. */
final class Rail extends View {
    interface Owner { void railTo(int row); void railPick(int row); void railBack(); }
    static final class E { final String text, icon; E(String t, String i) { text = t; icon = i; } }

    private final Owner owner;
    private List<E> list = new ArrayList<>();
    int sel;
    boolean open;
    private float f, at, scroll, scrollTo;
    private ValueAnimator an, mv;
    private final TextPaint p = U.paint(27, 1, U.INK);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private Shader shade;

    Rail(Context c, Owner o) { super(c); owner = o; setFocusable(false); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); }

    void set(List<E> l) {
        list = l;
        if (sel >= l.size()) sel = Math.max(0, l.size() - 1);
        invalidate();
    }
    /** Follows the rows while closed. Entry 0 is search. */
    void follow(int row) { if (!open) move(Math.min(row + 1, list.size() - 1)); }

    private void move(int s) {
        if (s < 0 || s == sel) return;
        sel = s;
        float a = at, b = s, c0 = scroll;
        float step = step(), h = getHeight(), all = list.size() * step;
        float want = all <= h - U.px(80) ? 0 : Math.max(0, Math.min(all - h + U.px(80), (s + .5f) * step - h / 2));
        scrollTo = want;
        if (mv != null) mv.cancel();
        mv = ValueAnimator.ofFloat(0, 1);
        mv.setDuration(240);
        mv.setInterpolator(U.EASE);
        mv.addUpdateListener(v -> { float x = (float) v.getAnimatedValue(); at = a + (b - a) * x; scroll = c0 + (scrollTo - c0) * x; invalidate(); });
        mv.start();
        setContentDescription(list.get(s).text);
    }

    void open(boolean o) {
        if (open == o) return;
        open = o;
        setFocusable(o);
        setFocusableInTouchMode(o);
        if (o) requestFocus();
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(f, o ? 1 : 0);
        an.setDuration(o ? 300 : 200);
        an.setInterpolator(U.EASE);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
        an.start();
    }

    private float step() { return U.px(66); }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (!open) return false;
        int out = U.rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            int s = sel + (k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
            if (s >= 0 && s < list.size()) { move(s); if (s > 0) owner.railTo(s - 1); }
            return true;
        }
        if (k == out) { owner.railPick(Math.max(0, sel - 1)); return true; }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { if (e.getRepeatCount() == 0) owner.railPick(sel - 1); return true; }
        return k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float x = U.rtl ? getWidth() - e.getX() : e.getX();
        if (x > U.px(open ? 470 : 180)) return false;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            int i = (int) ((e.getY() - top()) / step());
            if (i >= 0 && i < list.size()) { move(i); owner.railPick(i - 1); }
        }
        return true;
    }

    private float top() {
        float all = list.size() * step(), h = getHeight();
        return all <= h - U.px(80) ? (h - all) / 2 : U.px(40) - scroll;
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), st = step();
        if (f > 0) {
            if (shade == null) shade = new LinearGradient(U.rtl ? w : 0, 0, U.rtl ? w - U.px(760) : U.px(760), 0, new int[]{0xfa0e1011, 0xeb0e1011, 0x000e1011}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
            q.setShader(shade);
            q.setAlpha((int) (255 * f));
            c.drawRect(0, 0, w, h, q);
            q.setShader(null);
            q.setAlpha(255);
        }
        float y0 = top();
        if (f > 0) {
            q.setColor(U.mix(0x00ffffff, U.INK, f));
            float a = U.px(64), b = U.px(430);
            r.set(U.rtl ? w - b : a, y0 + at * st + U.px(3), U.rtl ? w - a : b, y0 + (at + 1) * st - U.px(3));
            c.drawRoundRect(r, st / 2, st / 2, q);
        }
        for (int i = 0; i < list.size(); i++) {
            float y = y0 + i * st;
            if (y < -st || y > h) continue;
            E e = list.get(i);
            float near = Math.max(0, 1 - Math.abs(at - i));
            int col = U.mix(U.mix(U.OFF, U.INK, near), U.mix(U.SOFT, U.DARK, near), f);
            if (e.icon != null) {
                float x = U.px(84), z = U.px(32);
                U.icon(c, e.icon, U.rtl ? w - x - z : x, y + (st - z) / 2, z, col);
            } else if (f < 1) {
                q.setColor(col);
                q.setAlpha((int) (255 * (1 - f)));
                float x = U.px(88), z = U.px(12) + U.px(14) * near;
                r.set(U.rtl ? w - x - z : x, y + st / 2 - U.px(2), U.rtl ? w - x : x + z, y + st / 2 + U.px(2));
                c.drawRoundRect(r, U.px(2), U.px(2), q);
                q.setAlpha(255);
            }
            if (f > .05f) {
                p.setColor(col);
                p.setAlpha((int) (255 * f));
                float a = U.px(e.icon != null ? 136 : 88), b = U.px(412), sl = (1 - f) * U.px(24);
                if (U.rtl) U.line(c, e.text, p, w - b + sl, w - a + sl, y + st / 2 + U.px(9));
                else U.line(c, e.text, p, a - sl, b - sl, y + st / 2 + U.px(9));
            }
        }
    }
}
