// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.recyclerview.widget.*;
import java.util.*;

/** A list of choices: from below on an upright phone, from the side when it lies. */
final class Sheet extends FrameLayout {
    static final class Item {
        final String text, sub; final boolean on; final Runnable act;
        boolean can, gone;
        /** Leads somewhere else: what is on now keeps its tick, and the list stays. */
        boolean stay;
        Item(String t, String s, boolean o, Runnable a) { text = t; sub = s; on = o; act = a; }
        Item(String t, String s, boolean o, Runnable a, boolean c, boolean g) { this(t, s, o, a); can = c; gone = g; }
    }

    /** The lines themselves; also used on their own for the guide under a channel. */
    static final class Lines extends RecyclerView {
        private List<Item> l = new ArrayList<>();
        Runnable after;
        Lines(Context c) {
            super(c);
            setLayoutManager(new LinearLayoutManager(c));
            setItemAnimator(null);
            setClipToPadding(false);
            setOverScrollMode(OVER_SCROLL_NEVER);
            setAdapter(new Adapter<ViewHolder>() {
                @Override public int getItemCount() { return l.size(); }
                @Override public ViewHolder onCreateViewHolder(ViewGroup p, int t) {
                    One v = new One(p.getContext());
                    ViewHolder h = new ViewHolder(v) { };
                    v.setOnClickListener(x -> { int i = h.getAdapterPosition(); if (i < 0 || l.get(i).act == null) return; l.get(i).act.run(); if (l.get(i).stay) return; pick(i); if (after != null) after.run(); });
                    return h;
                }
                @Override public void onBindViewHolder(ViewHolder h, int i) { ((One) h.itemView).set(l.get(i)); }
            });
        }
        void set(List<Item> x, boolean jump) {
            l = x;
            getAdapter().notifyDataSetChanged();
            if (jump) for (int i = 0; i < x.size(); i++) if (x.get(i).on) ((LinearLayoutManager) getLayoutManager()).scrollToPositionWithOffset(i, U.px(70));
        }
        /** More has arrived, above or below: what is in sight stays where it is. */
        void swap(List<Item> x) {
            if (getScrollState() != 0) { postDelayed(() -> swap(x), 400); return; }
            LinearLayoutManager m = (LinearLayoutManager) getLayoutManager();
            int p = m.findFirstVisibleItemPosition(), to = -1;
            if (p < 0 || p >= l.size()) { set(x, true); return; }
            Item was = l.get(p);
            int y = m.findViewByPosition(p) == null ? 0 : m.findViewByPosition(p).getTop() - getPaddingTop();
            for (int i = 0; i < x.size() && to < 0; i++) if (x.get(i).text.equals(was.text) && x.get(i).sub.replace("  ·  VOD", "").equals(was.sub.replace("  ·  VOD", ""))) to = i;
            set(x, false);
            if (to >= 0 && to != p) m.scrollToPositionWithOffset(to, y);
        }
        private void pick(int s) {
            List<Item> x = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) { Item y = new Item(l.get(i).text, l.get(i).sub, i == s, l.get(i).act, l.get(i).can, l.get(i).gone); y.stay = l.get(i).stay; x.add(y); }
            set(x, false);
        }
    }

    private static final class One extends View {
        private Item x;
        private final TextPaint p = U.paint(15.5f, 2, U.INK), s = U.paint(12.5f, 1, U.DIM);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        One(Context c) { super(c); setClickable(true); setLayoutParams(new RecyclerView.LayoutParams(-1, U.px(60))); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); }
        void set(Item i) { x = i; setClickable(i.act != null); setContentDescription(i.text + " " + i.sub); setSelected(i.on); invalidate(); }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (x == null) return;
            float w = getWidth(), h = getHeight(), a = U.px(20), z = U.px(20), in = x.on || x.can ? z + U.px(14) : 0;
            if (isPressed()) { q.setColor(U.HI); c.drawRect(0, 0, w, h, q); }
            if (in > 0) U.icon(c, x.on ? "check" : "play", U.rtl ? a : w - a - z, (h - z) / 2, z, U.ACC);
            p.setColor(x.gone ? U.OFF : x.on ? U.ACC : U.INK);
            float l = U.rtl ? a + in : a, r = U.rtl ? w - a : w - a - in;
            U.line(c, x.text, p, l, r, h / 2 + (x.sub.isEmpty() ? U.px(5.5f) : -U.px(3)));
            if (!x.sub.isEmpty()) U.line(c, x.sub, s, l, r, h / 2 + U.px(17));
        }
    }

    private final FrameLayout box;
    private final Lines lines;
    private final TextPaint h = U.paint(19, 3, U.INK);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private String title = "";
    private float f;
    boolean open;
    private ValueAnimator an;
    private boolean lying;
    int bottom, edge;

    Sheet(Context c) {
        super(c);
        U.way(this);
        setVisibility(INVISIBLE);
        setWillNotDraw(false);
        box = new FrameLayout(c) {
            private float y0, v;
            @Override protected void onDraw(Canvas k) {
                float w = getWidth(), hh = getHeight(), R = U.px(20);
                q.setColor(U.PANEL);
                r.set(0, 0, w, lying ? hh : hh + R);
                if (lying) k.drawRect(r, q); else k.drawRoundRect(r, R, R, q);
                if (!lying) { q.setColor(0x40ffffff); r.set(w / 2 - U.px(18), U.px(8), w / 2 + U.px(18), U.px(12)); k.drawRoundRect(r, U.px(2), U.px(2), q); }
                U.line(k, title, h, U.px(20), w - U.px(20), U.px(44));
            }
            /** The head can be pulled down to close. */
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (lying) return true;
                if (e.getAction() == MotionEvent.ACTION_DOWN) y0 = e.getRawY();
                else if (e.getAction() == MotionEvent.ACTION_MOVE) setTranslationY(Math.max(0, e.getRawY() - y0));
                else if (getTranslationY() > U.px(70)) close(); else animate().translationY(0).setDuration(160).start();
                return true;
            }
        };
        box.setWillNotDraw(false);
        addView(box);
        lines = new Lines(c);
        lines.after = () -> postDelayed(this::close, 160);
        LayoutParams p = new LayoutParams(-1, -1);
        p.topMargin = U.px(62);
        box.addView(lines, p);
        setOnClickListener(v -> close());
    }

    void open(String t, List<Item> l) {
        title = t;
        lying = getWidth() > getHeight();
        LayoutParams p = lying ? new LayoutParams(Math.min(U.px(360) + edge, getWidth() / 2), -1, U.rtl ? Gravity.RIGHT : Gravity.LEFT)
                : new LayoutParams(Math.min(getWidth(), U.px(560)), Math.min(U.px(62 + 60 * Math.max(1, l.size()) + 12) + bottom, (int) (getHeight() * .72f)), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        box.setLayoutParams(p);
        box.setPadding(lying && !U.rtl ? edge : 0, 0, lying && U.rtl ? edge : 0, 0);
        lines.setPadding(0, 0, 0, bottom + U.px(12));
        lines.set(l, true);
        setVisibility(VISIBLE);
        box.invalidate();
        open = true;
        run(1, 260);
        post(() -> run(1, 260));
    }
    void swap(List<Item> l) { if (open) lines.swap(l); }
    void close() { if (!open) return; open = false; run(0, 200); }

    private void run(float to, int ms) {
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(f, to);
        an.setDuration(ms);
        an.setInterpolator(U.EASE);
        final float y0 = box.getTranslationY(), f0 = f;
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); place(); });
        an.start();
    }
    private void place() {
        if (lying) { box.setTranslationY(0); box.setTranslationX((U.rtl ? 1 : -1) * (1 - f) * Math.max(1, box.getLayoutParams().width)); }
        else { box.setTranslationX(0); box.setTranslationY((1 - f) * Math.max(1, box.getLayoutParams().height)); }
        if (f <= 0 && !open) setVisibility(INVISIBLE);
        invalidate();
    }
    @Override protected void onDraw(Canvas c) { c.drawColor(Color.argb((int) (0x99 * f), 0, 0, 0)); }
    /** Turning the phone changes where it belongs. */
    @Override protected void onSizeChanged(int w, int hh, int x, int y) { if (open && (w > hh) != lying) { open = false; f = 0; setVisibility(INVISIBLE); } }
}
