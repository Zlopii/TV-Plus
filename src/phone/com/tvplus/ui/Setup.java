// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.preference.PreferenceFragment;
import androidx.recyclerview.widget.*;
import java.util.*;

/** The settings on a phone: a page like the others, with the options in groups. Personalization and choices open on a page of their own. */
final class Setup extends FrameLayout {
    /** One line of the page: the name of a group, an option or a choice. first/last round the corners of its group. */
    private static final class L { String head, about; Prefs.I i; Prefs.C c; boolean first, last; }

    private final Activity a;
    private PreferenceFragment page;
    private List<L> lines = new ArrayList<>();
    private Prefs.I pick;
    /** The page of personalization is open. */
    private boolean mine;
    private String title = "";
    private int place, main;
    private final RecyclerView list;
    private final LinearLayoutManager lm;
    private final Tap back;
    private final TextPaint name = U.paint(19, 3, U.INK);
    private int top, low;

    /** Called when the original's page is being opened: it stays unseen, and this lies over it. */
    static void open(Activity a) {
        U.init(a);
        ViewGroup root = a.findViewById(android.R.id.content);
        if (root.findViewWithTag("tvplus-set") != null) return;
        Hooks.bars(a, true);
        Setup x = new Setup(a);
        x.setTag("tvplus-set");
        for (int i = 0; i < root.getChildCount(); i++) root.getChildAt(i).setAlpha(0);
        root.addView(x, new ViewGroup.LayoutParams(-1, -1));
        x.requestApplyInsets();
        x.find(0);
    }
    static boolean back(Activity a) { Setup x = a.findViewById(android.R.id.content).findViewWithTag("tvplus-set"); return x != null && x.back(); }

    private Setup(Activity a) {
        super(a);
        this.a = a;
        U.way(this);
        setBackgroundColor(U.BG);
        setClickable(true);
        setWillNotDraw(false);
        list = new RecyclerView(a);
        list.setLayoutManager(lm = new LinearLayoutManager(a));
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return lines.size(); }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup p, int t) {
                One v = new One(p.getContext());
                RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(v) { };
                v.setOnClickListener(x -> press(v));
                return h;
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int i) { ((One) h.itemView).set(lines.get(i)); }
        });
        addView(list, new LayoutParams(-1, -1));
        addView(back = new Tap(a, "chev", null, Tap.BARE, 24, a::onBackPressed).say(U.t("Back", "חזרה")), new LayoutParams(U.px(48), U.px(48)));
        back.setRotation(U.rtl ? 0 : 180);
        setOnApplyWindowInsetsListener((v, i) -> { insets(i); return i; });
        build(Prefs.read(a, null));
        insets(null);
        setAlpha(0);
        animate().alpha(1).setDuration(160).start();
    }

    @SuppressWarnings("deprecation")
    private void insets(WindowInsets i) {
        top = i == null ? 0 : i.getSystemWindowInsetTop();
        low = i == null ? 0 : i.getSystemWindowInsetBottom();
        int l = i == null ? 0 : i.getSystemWindowInsetLeft(), r = i == null ? 0 : i.getSystemWindowInsetRight();
        // on a wide screen the lines stay short enough to read
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels, side = Math.max(U.px(16), (w - l - r - U.px(640)) / 2);
        list.setPadding(l + side, U.px(4), r + side, low + U.px(24));
        ((LayoutParams) list.getLayoutParams()).topMargin = top + U.px(56);
        LayoutParams p = (LayoutParams) back.getLayoutParams();
        p.topMargin = top + U.px(4);
        p.gravity = Gravity.TOP | (U.rtl ? Gravity.RIGHT : Gravity.LEFT);
        p.leftMargin = l + U.px(4);
        p.rightMargin = r + U.px(4);
        requestLayout();
        invalidate();
    }
    @Override protected void onSizeChanged(int w, int h, int x, int y) { super.onSizeChanged(w, h, x, y); post(() -> { insets(getRootWindowInsets()); list.getAdapter().notifyDataSetChanged(); }); }

    @Override protected void onDraw(Canvas c) { U.line(c, pick != null ? pick.title : mine ? title : U.t("Settings", "הגדרות"), name, U.px(56), getWidth() - U.px(56), top + U.px(35)); }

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
        if (pick != null) choices(); else build(Prefs.read(a, page));
    }
    /** Some answers of the original take a moment, or wait for a window to be closed. */
    private void soon() { for (int d : new int[]{60, 400, 1500}) postDelayed(read, d); }
    @Override public void onWindowFocusChanged(boolean on) { super.onWindowFocusChanged(on); if (on && page != null) soon(); }

    private void build(List<Prefs.S> all) {
        List<L> l = new ArrayList<>();
        for (Prefs.S s : all) {
            boolean own = s.key.equals("mine");
            if (own && mine) {
                title = s.title;
                l.clear();
                group(l, "", s.items, false);
                group(l, U.t("On Home and in the tabs", "במסך הבית ובלשוניות"), s.items, true);
                break;
            }
            if (own) {
                // one line that leads to its page
                L x = new L();
                x.i = new Prefs.I();
                x.i.title = s.title;
                x.i.sub = s.about;
                x.i.icon = s.icon;
                x.i.act = () -> { main = Math.max(0, lm.findFirstCompletelyVisibleItemPosition()); mine = true; read(); lm.scrollToPosition(0); Flow.turn(list, true); };
                x.first = x.last = true;
                l.add(0, x);
                continue;
            }
            L h = new L();
            h.head = s.title;
            h.about = s.about;
            l.add(h);
            for (int i = 0; i < s.items.size(); i++) { L x = new L(); x.i = s.items.get(i); x.first = i == 0; x.last = i == s.items.size() - 1; l.add(x); }
        }
        show(l);
    }
    private static void group(List<L> l, String head, List<Prefs.I> items, boolean home) {
        int n = l.size();
        for (Prefs.I i : items) if (i.home == home) { L x = new L(); x.i = i; l.add(x); }
        if (l.size() == n) return;
        l.get(n).first = l.get(l.size() - 1).last = true;
        if (!head.isEmpty()) { L h = new L(); h.head = head; h.about = ""; l.add(n, h); }
    }
    private void choices() {
        List<L> l = new ArrayList<>();
        List<Prefs.C> c = Prefs.choices(pick);
        for (int i = 0; i < c.size(); i++) { L x = new L(); x.c = c.get(i); x.first = i == 0; x.last = i == c.size() - 1; l.add(x); }
        show(l);
    }
    private void show(List<L> l) {
        lines = l;
        list.getAdapter().notifyDataSetChanged();
        invalidate();
    }

    boolean back() {
        if (pick == null && !mine) return false;
        boolean all = pick == null;
        if (all) mine = false; else pick = null;
        read();
        lm.scrollToPositionWithOffset(all ? main : place, 0);
        Flow.turn(list, false);
        return true;
    }

    private void press(One v) {
        L x = v.x;
        try {
            if (x.c != null) {
                Prefs.choose(page, pick, x.c);
                if (pick.kind == Prefs.PICK) postDelayed(this::back, 120); else soon();
                return;
            }
            Prefs.I i = x.i;
            if (i == null || i.off) return;
            if (i.kind == Prefs.PICK || i.kind == Prefs.MANY) { place = Math.max(0, lm.findFirstCompletelyVisibleItemPosition()); pick = i; choices(); lm.scrollToPosition(0); Flow.turn(list, true); return; }
            Prefs.press(i);
            if (i.kind == Prefs.SWITCH) { boolean now = i.p == null ? !i.on : ((androidx.preference.TwoStatePreference) i.p).isChecked(); if (now != i.on) { i.on = now; v.flip(); } for (int d : new int[]{400, 1500}) postDelayed(read, d); }
            else soon();
        } catch (Throwable e) { Hooks.log(e); }
    }

    private final class One extends View {
        private L x;
        private float g;
        private StaticLayout note;
        private ValueAnimator an;
        private final TextPaint h = U.paint(17, 2, U.INK), t = U.paint(15.5f, 1, U.INK), s = U.paint(12.5f, 0, U.DIM), v = U.paint(13.5f, 1, U.SOFT);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path p = new Path();
        One(Context c) { super(c); setLayoutParams(new RecyclerView.LayoutParams(-1, -2)); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); }

        void set(L n) {
            if (an != null) an.cancel();
            x = n;
            note = null;
            g = n.i != null && n.i.on ? 1 : 0;
            setClickable(n.c != null || n.i != null && n.i.kind != Prefs.TEXT && !n.i.off);
            setContentDescription(n.head != null ? n.head : n.c != null ? n.c.text : n.i.title);
            setSelected(n.c != null ? n.c.on : n.i != null && n.i.on);
            requestLayout();
            invalidate();
        }
        void flip() {
            an = ValueAnimator.ofFloat(g, x.i.on ? 1 : 0);
            an.setDuration(160);
            an.addUpdateListener(z -> { g = (float) z.getAnimatedValue(); invalidate(); });
            an.start();
            setSelected(x.i.on);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
        @Override protected void onMeasure(int a, int b) {
            int w = MeasureSpec.getSize(a), hh;
            if (x == null) hh = 0;
            else if (x.head != null) hh = U.px(x.about.isEmpty() ? 54 : 72);
            else if (x.i != null && x.i.kind == Prefs.TEXT) { note = Txt.layout(x.i.sub, s, w - U.px(32), 8, false); hh = note.getHeight() + U.px(28); }
            else hh = U.px(x.i != null && !x.i.sub.isEmpty() ? 68 : 58);
            setMeasuredDimension(w, hh);
        }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }

        @Override protected void onDraw(Canvas c) {
            if (x == null) return;
            float w = getWidth(), hh = getHeight(), mid = hh / 2, pad = U.px(16);
            if (x.head != null) {
                float y = x.about.isEmpty() ? hh - U.px(14) : hh - U.px(32);
                U.line(c, x.head, h, 0, w, y);
                if (!x.about.isEmpty()) U.line(c, x.about, s, 0, w, hh - U.px(13));
                return;
            }
            float R = U.px(14), a = x.first ? R : 0, b = x.last ? R : 0;
            p.rewind();
            r.set(0, 0, w, hh);
            p.addRoundRect(r, new float[]{a, a, a, a, b, b, b, b}, Path.Direction.CW);
            q.setColor(isPressed() ? U.HI : U.PANEL);
            c.drawPath(p, q);
            if (!x.last) { q.setColor(0x12ffffff); c.drawRect(pad, hh - Math.max(1, U.px(.7f)), w - pad, hh, q); }
            if (note != null) { c.save(); c.translate(U.rtl ? w - pad - note.getWidth() : pad, U.px(14)); note.draw(c); c.restore(); return; }
            if (x.c != null) {
                float z = U.px(20);
                t.setColor(x.c.on ? U.ACC : U.INK);
                U.line(c, x.c.text, t, U.rtl ? pad + z + U.px(12) : pad, U.rtl ? w - pad : w - pad - z - U.px(12), mid + U.px(5.5f));
                t.setColor(U.INK);
                if (x.c.on) U.icon(c, "check", U.rtl ? pad : w - pad - z, mid - z / 2, z, U.ACC);
                return;
            }
            Prefs.I i = x.i;
            float dim = i.off ? .45f : 1, from = pad, till = w - pad, end;
            if (i.icon != null) {
                float z = U.px(22);
                U.icon(c, i.icon, U.rtl ? till - z : from, mid - z / 2, z, U.mix(U.PANEL, U.SOFT, dim));
                if (U.rtl) till -= z + U.px(14); else from += z + U.px(14);
            }
            if (i.kind == Prefs.SWITCH) {
                end = U.px(46);
                float l = U.rtl ? from : till - end, k = U.px(26);
                q.setColor(U.mix(U.PANEL, U.mix(0xff3a3f43, U.ACC, g), dim));
                r.set(l, mid - k / 2, l + end, mid + k / 2);
                c.drawRoundRect(r, k / 2, k / 2, q);
                q.setColor(U.mix(U.PANEL, U.mix(U.SOFT, U.DARK, g), dim));
                float z = U.rtl ? 1 - g : g;
                c.drawCircle(l + k / 2 + (end - k) * z, mid, U.px(9.5f), q);
            } else {
                float z = U.px(18), l = U.rtl ? from : till - z;
                c.save();
                if (U.rtl) c.scale(-1, 1, l + z / 2, mid);
                U.icon(c, "chev", l, mid - z / 2, z, U.mix(U.PANEL, U.DIM, dim));
                c.restore();
                end = z;
                if (!i.value.isEmpty()) {
                    CharSequence n = android.text.TextUtils.ellipsize(i.value, v, (till - from) * .45f, android.text.TextUtils.TruncateAt.END);
                    float vw = v.measureText(n, 0, n.length());
                    c.drawText(n, 0, n.length(), U.rtl ? from + end + U.px(8) : till - end - U.px(8) - vw, mid + U.px(5), v);
                    end += U.px(8) + vw;
                }
            }
            end += U.px(12);
            t.setAlpha((int) (255 * dim));
            s.setAlpha((int) (255 * dim));
            float tl = U.rtl ? from + end : from, tr = U.rtl ? till : till - end;
            U.line(c, i.title, t, tl, tr, i.sub.isEmpty() ? mid + U.px(5.5f) : mid - U.px(4));
            if (!i.sub.isEmpty()) U.line(c, i.sub, s, tl, tr, mid + U.px(16));
        }
    }
}
