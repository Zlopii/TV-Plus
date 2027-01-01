// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import androidx.preference.PreferenceFragment;
import java.util.*;

/** The settings on a television: sections at the side like the list of Home, their options beside it. One view, drawn by itself. */
final class Setup extends View {
    private final Activity a;
    private PreferenceFragment page;
    private List<Prefs.S> all = new ArrayList<>();
    private int sec, item;
    /** The remote is at the options, not at the sections. */
    private boolean in;
    /** An option whose choices are shown instead of the section. */
    private Prefs.I pick;
    private List<Prefs.C> choices = new ArrayList<>();
    private int back;
    private float at, scroll, to, f = 1;
    private ValueAnimator mv, an;
    private final Map<Prefs.I, Float> turn = new IdentityHashMap<>();
    private final TextPaint h1 = U.paint(58, 3, U.INK), h2 = U.paint(38, 2, U.INK), t = U.paint(28, 2, U.INK), s = U.paint(22, 0, U.DIM), v = U.paint(24, 1, U.SOFT), side = U.paint(27, 1, U.SOFT);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();

    /** Called when the original's page is being opened: it stays unseen, and this lies over it. */
    static void open(Activity a) {
        U.init(a);
        ViewGroup root = a.findViewById(android.R.id.content);
        if (root.findViewWithTag("tvplus-set") != null) return;
        Setup x = new Setup(a);
        x.setTag("tvplus-set");
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setAlpha(0);
        root.addView(x, new ViewGroup.LayoutParams(-1, -1));
        x.requestFocus();
        x.find(0);
    }
    static boolean back(Activity a) { Setup x = a.findViewById(android.R.id.content).findViewWithTag("tvplus-set"); return x != null && x.back(); }

    private Setup(Activity a) {
        super(a);
        this.a = a;
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(U.px(4));
        ring.setColor(U.INK);
        all = Prefs.read(a, null);
        setAlpha(0);
        animate().alpha(1).setDuration(180).start();
    }

    /** The original builds its list a moment later. Without one the original page is shown as it is. */
    private void find(int n) {
        if (a.isFinishing() || a.isDestroyed()) return;
        page = Prefs.page(a);
        if (page != null) { read(); return; }
        if (n < 60) { postDelayed(() -> find(n + 1), 40); return; }
        Hooks.log("settings: the original's list was not found");
        ViewGroup root = (ViewGroup) getParent();
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setAlpha(1);
        root.removeView(this);
    }

    private final Runnable read = this::read;
    private void read() {
        if (a.isFinishing() || a.isDestroyed()) return;
        String k = sec < all.size() ? all.get(sec).key : "";
        all = Prefs.read(a, page);
        for (int i = 0; i < all.size(); i++) if (all.get(i).key.equals(k)) sec = i;
        sec = Math.max(0, Math.min(sec, all.size() - 1));
        if (pick != null) choices = Prefs.choices(pick);
        item = Math.max(0, Math.min(item, count() - 1));
        turn.clear();
        invalidate();
        say();
    }
    /** Some answers of the original take a moment, or wait for a window to be closed. */
    private void soon() { for (int d : new int[]{60, 400, 1500}) postDelayed(read, d); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on) { requestFocus(); if (page != null) soon(); } }

    private List<Prefs.I> items() { return all.isEmpty() ? Collections.emptyList() : all.get(sec).items; }
    private int count() { return pick != null ? choices.size() : items().size(); }
    private boolean still(int i) { return pick == null && items().get(i).kind == Prefs.TEXT; }

    private void say() {
        setContentDescription(pick != null && item < choices.size() ? choices.get(item).text : in && item < count() ? items().get(item).title : all.isEmpty() ? "" : all.get(sec).title);
    }

    // ---- keys -------------------------------------------------------------

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        int deeper = U.rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT, out = U.rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN) {
            int d = k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
            if (in) { int n = item + d; while (n >= 0 && n < count() && still(n)) n += d; if (n >= 0 && n < count()) { item = n; move(); } else if (n >= count() && count() > 0) { to = most(); glide(at); } }
            else if (sec + d >= 0 && sec + d < all.size()) { sec += d; item = 0; to = scroll = 0; fresh(); glide(sec); }
            return true;
        }
        if (k == out) { if (in) { if (pick != null) back(); else leave(); } return true; }
        if (k == deeper || ok && !in) { if (!in && count() > 0) { in = true; item = 0; while (item < count() - 1 && still(item)) item++; move(); } return true; }
        if (ok) { if (e.getRepeatCount() == 0) press(); return true; }
        return super.onKeyDown(k, e);
    }
    private void leave() { in = false; item = 0; to = 0; glide(sec); }

    boolean back() {
        if (pick != null) { Prefs.I p = pick; pick = null; item = back; fresh(); move(); return true; }
        if (in) { leave(); return true; }
        return false;
    }

    private void press() {
        if (item >= count()) return;
        try {
            if (pick != null) {
                Prefs.choose(page, pick, choices.get(item));
                if (pick.kind == Prefs.PICK) back();
                soon();
                return;
            }
            Prefs.I i = items().get(item);
            if (i.off) return;
            if (i.kind == Prefs.PICK || i.kind == Prefs.MANY) {
                choices = Prefs.choices(i);
                if (choices.isEmpty()) return;
                back = item;
                pick = i;
                item = 0;
                for (int n = choices.size() - 1; n >= 0; n--) if (choices.get(n).on) item = n;
                fresh();
                move();
                return;
            }
            Prefs.press(i);
            if (i.kind == Prefs.SWITCH) { boolean now = i.p == null ? !i.on : ((androidx.preference.TwoStatePreference) i.p).isChecked(); if (now != i.on) { i.on = now; flip(i); } for (int d : new int[]{400, 1500}) postDelayed(read, d); }
            else soon();
        } catch (Throwable x) { Hooks.log(x); }
    }

    // ---- movement ---------------------------------------------------------

    private void flip(Prefs.I i) {
        ValueAnimator x = ValueAnimator.ofFloat(i.on ? 0 : 1, i.on ? 1 : 0);
        x.setDuration(160);
        x.addUpdateListener(z -> { turn.put(i, (float) z.getAnimatedValue()); invalidate(); });
        turn.put(i, i.on ? 0f : 1f);
        x.start();
    }
    /** The options of another section fade in. */
    private void fresh() {
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(0, 1);
        an.setDuration(180);
        an.addUpdateListener(x -> { f = (float) x.getAnimatedValue(); invalidate(); });
        f = 0;
        an.start();
    }
    private float most() { float y = 0; for (int i = 0; i < count(); i++) y += tall(i) + GAP(); return Math.max(0, y - GAP() - room()); }
    private static float GAP() { return U.px(12); }
    private float room() { return getHeight() - listTop() - U.px(60); }
    private void move() {
        float y = 0;
        for (int i = 0; i < item; i++) y += tall(i) + GAP();
        float hh = item < count() ? tall(item) : 0, room = room();
        // one more above and below stays in sight
        float more = U.px(110);
        if (y - more < to) to = Math.max(0, y - more);
        if (y + hh + more > to + room) to = Math.max(0, Math.min(most(), y + hh + more - room));
        glide(sec);
    }
    private void glide(float s) {
        say();
        if (mv != null) mv.cancel();
        float a0 = at, c0 = scroll;
        mv = ValueAnimator.ofFloat(0, 1);
        mv.setDuration(200);
        mv.setInterpolator(U.EASE);
        mv.addUpdateListener(x -> { float z = (float) x.getAnimatedValue(); at = a0 + (s - a0) * z; scroll = c0 + (to - c0) * z; invalidate(); });
        mv.start();
    }

    // ---- a mouse or a finger ----------------------------------------------

    private float y0, s0;
    private boolean drag;
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_DOWN) { y0 = e.getY(); s0 = scroll; drag = false; return true; }
        if (e.getAction() == MotionEvent.ACTION_MOVE) { if (Math.abs(e.getY() - y0) > U.px(20)) drag = true; if (drag) { scroll = to = Math.max(0, Math.min(most(), s0 + y0 - e.getY())); invalidate(); } return true; }
        if (e.getAction() != MotionEvent.ACTION_UP || drag) return true;
        float x = U.rtl ? getWidth() - e.getX() : e.getX();
        if (x < U.px(540)) {
            int i = (int) ((e.getY() - U.px(212)) / U.px(72));
            if (i >= 0 && i < all.size() && e.getY() > U.px(212)) { pick = null; sec = i; item = 0; in = false; to = scroll = 0; fresh(); glide(sec); }
            return true;
        }
        float y = listTop() - scroll;
        for (int i = 0; i < count(); i++) { if (e.getY() >= y && e.getY() < y + tall(i) && !still(i)) { in = true; item = i; move(); press(); return true; } y += tall(i) + GAP(); }
        return true;
    }

    // ---- drawing ----------------------------------------------------------

    private float listTop() { return U.px(212); }
    private float tall(int i) {
        if (pick != null) return U.px(80);
        Prefs.I x = items().get(i);
        if (x.kind == Prefs.TEXT) return note(x).getHeight() + U.px(30);
        return U.px(x.sub.isEmpty() ? 84 : 108);
    }
    private final Map<Prefs.I, StaticLayout> notes = new IdentityHashMap<>();
    private StaticLayout note(Prefs.I x) { StaticLayout l = notes.get(x); if (l == null) notes.put(x, l = Txt.layout(x.sub, s, Math.max(U.px(400), getWidth() - U.px(560 + 96 + 60)), 6, false)); return l; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        r.set(0, 0, w, h);
        c.drawBitmap(Art.plain(), null, r, bg);
        U.line(c, U.t("Settings", "הגדרות"), h1, U.px(96), w - U.px(96), U.px(132));
        sections(c, w);
        if (all.isEmpty()) return;
        // the options
        float l = U.rtl ? U.px(96) : U.px(560), e = U.rtl ? w - U.px(560) : w - U.px(96), y = listTop() - scroll + (1 - f) * U.px(18);
        Prefs.S s1 = all.get(sec);
        h2.setAlpha((int) (255 * f));
        U.line(c, pick != null ? pick.title : s1.title, h2, l, e, U.px(s1.about.isEmpty() || pick != null ? 150 : 126));
        if (pick == null && !s1.about.isEmpty()) { s.setAlpha((int) (255 * f)); U.line(c, s1.about, s, l, e, U.px(166)); }
        c.save();
        c.clipRect(0, listTop() - U.px(12), w, h);
        for (int i = 0; i < count(); i++) {
            float hh = tall(i);
            if (y + hh > listTop() - U.px(12) && y < h) { if (pick != null) choice(c, i, l, y, e, y + hh); else row(c, items().get(i), in && i == item, l, y, e, y + hh); }
            y += hh + GAP();
        }
        c.restore();
    }

    private void sections(Canvas c, float w) {
        float y0 = U.px(212), st = U.px(72), a = U.px(72), b = U.px(486);
        q.setColor(in ? U.HI : U.INK);
        r.set(U.rtl ? w - b : a, y0 + at * st + U.px(4), U.rtl ? w - a : b, y0 + (at + 1) * st - U.px(4));
        c.drawRoundRect(r, r.height() / 2, r.height() / 2, q);
        for (int i = 0; i < all.size(); i++) {
            float near = Math.max(0, 1 - Math.abs(at - i)), y = y0 + i * st, z = U.px(32), x = U.px(96);
            int col = U.mix(U.SOFT, in ? U.INK : U.DARK, near);
            U.icon(c, all.get(i).icon, U.rtl ? w - x - z : x, y + (st - z) / 2, z, col);
            side.setColor(col);
            U.line(c, all.get(i).title, side, U.rtl ? w - b + U.px(24) : U.px(150), U.rtl ? w - U.px(150) : b - U.px(24), y + st / 2 + U.px(9));
        }
    }

    private void box(Canvas c, boolean on, float l, float y, float e, float b) {
        r.set(l, y, e, b);
        q.setColor(on ? U.HI : U.PANEL);
        q.setAlpha((int) (255 * f));
        c.drawRoundRect(r, U.px(16), U.px(16), q);
        if (!on) return;
        float o = U.px(3);
        r.inset(-o, -o);
        ring.setAlpha((int) (255 * f));
        c.drawRoundRect(r, U.px(16) + o, U.px(16) + o, ring);
    }

    private void row(Canvas c, Prefs.I x, boolean on, float l, float y, float e, float b) {
        float pad = U.px(28), mid = (y + b) / 2, dim = (x.off ? .45f : 1) * f;
        int al = (int) (255 * dim);
        if (x.kind == Prefs.TEXT) {
            StaticLayout n = note(x);
            s.setAlpha(al);
            c.save();
            c.translate(U.rtl ? e - pad - n.getWidth() : l + pad, y + U.px(15));
            n.draw(c);
            c.restore();
            return;
        }
        box(c, on, l, y, e, b);
        float from = l + pad, till = e - pad;
        if (x.icon != null) {
            float z = U.px(32);
            U.icon(c, x.icon, U.rtl ? till - z : from, mid - z / 2, z, U.mix(U.PANEL, U.SOFT, dim));
            if (U.rtl) till -= z + U.px(22); else from += z + U.px(22);
        }
        // at the far end: a switch, what is chosen, or an arrow
        float end;
        if (x.kind == Prefs.SWITCH) {
            Float g = turn.get(x);
            end = U.px(72);
            toggle(c, U.rtl ? from : till - end, mid, g == null ? x.on ? 1 : 0 : g, dim);
        } else {
            float z = U.px(24);
            arrow(c, U.rtl ? from : till - z, mid - z / 2, z, U.mix(U.PANEL, U.DIM, dim));
            end = z;
            if (!x.value.isEmpty()) {
                CharSequence k = android.text.TextUtils.ellipsize(x.value, v, (till - from) * .5f, android.text.TextUtils.TruncateAt.END);
                float vw = v.measureText(k, 0, k.length());
                v.setAlpha(al);
                c.drawText(k, 0, k.length(), U.rtl ? from + end + U.px(16) : till - end - U.px(16) - vw, mid + U.px(8), v);
                end += U.px(16) + vw;
            }
        }
        end += U.px(24);
        t.setAlpha(al);
        float tl = U.rtl ? from + end : from, tr = U.rtl ? till : till - end;
        U.line(c, x.title, t, tl, tr, x.sub.isEmpty() ? mid + U.px(10) : mid - U.px(6));
        if (!x.sub.isEmpty()) { s.setAlpha(al); U.line(c, x.sub, s, tl, tr, mid + U.px(28)); }
    }

    private void toggle(Canvas c, float x, float mid, float g, float dim) {
        float w = U.px(72), h = U.px(40), k = U.px(15);
        q.setColor(U.mix(0xff3a3f43, U.ACC, g));
        q.setAlpha((int) (255 * dim));
        r.set(x, mid - h / 2, x + w, mid + h / 2);
        c.drawRoundRect(r, h / 2, h / 2, q);
        q.setColor(U.mix(U.SOFT, U.DARK, g));
        q.setAlpha((int) (255 * dim));
        float a = x + h / 2, b = x + w - h / 2, z = U.rtl ? 1 - g : g;
        c.drawCircle(a + (b - a) * z, mid, k, q);
    }

    private void choice(Canvas c, int i, float l, float y, float e, float b) {
        Prefs.C x = choices.get(i);
        box(c, i == item, l, y, e, b);
        float pad = U.px(28), z = U.px(30), mid = (y + b) / 2;
        t.setColor(x.on ? U.ACC : U.INK);
        t.setAlpha((int) (255 * f));
        U.line(c, x.text, t, U.rtl ? l + pad + z + U.px(20) : l + pad, U.rtl ? e - pad : e - pad - z - U.px(20), mid + U.px(10));
        t.setColor(U.INK);
        if (x.on) U.icon(c, "check", U.rtl ? l + pad : e - pad - z, mid - z / 2, z, U.ACC);
    }

    private final Path chev = new Path();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private void arrow(Canvas c, float x, float y, float z, int col) {
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(U.px(3));
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(col);
        line.setAlpha((int) (Color.alpha(col) * f));
        float a = U.rtl ? x + z * .64f : x + z * .36f, b = U.rtl ? x + z * .36f : x + z * .64f;
        chev.rewind();
        chev.moveTo(a, y + z * .2f);
        chev.lineTo(b, y + z * .5f);
        chev.lineTo(a, y + z * .8f);
        c.drawPath(chev, line);
    }
}
