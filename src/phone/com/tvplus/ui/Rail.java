// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import androidx.recyclerview.widget.*;
import java.util.*;

/** The list of sections: on Home a bar with icons under the thumb, on other pages a line of names under the title. */
final class Rail extends RecyclerView {
    interface Owner { void railPick(int row); }
    static final class E { final String text, icon; E(String t, String i) { text = t; icon = i; } }

    private final Owner owner;
    private final boolean icons;
    private List<E> list = new ArrayList<>();
    private int sel;
    private final Paint line = new Paint();

    Rail(Context c, Owner o, boolean icons) {
        super(c);
        owner = o;
        this.icons = icons;
        setLayoutManager(new LinearLayoutManager(c, 0, false));
        setItemAnimator(null);
        setClipToPadding(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setPadding(U.px(icons ? 6 : 12), 0, U.px(icons ? 6 : 12), 0);
        setBackgroundColor(icons ? 0xfa141718 : U.BG);
        line.setColor(0x14ffffff);
        setAdapter(new A());
    }

    @Override public void onDraw(Canvas c) { super.onDraw(c); if (icons) c.drawRect(0, 0, getWidth(), Math.max(1, U.px(.7f)), line); }

    void set(List<E> l) {
        boolean same = l.size() == list.size();
        for (int i = 0; same && i < l.size(); i++) same = l.get(i).text.equals(list.get(i).text);
        if (same) return;
        list = l;
        sel = Math.min(sel, Math.max(0, l.size() - 1));
        getAdapter().notifyDataSetChanged();
    }

    /** Marks the section in sight and keeps it in the middle. */
    void follow(int i) {
        if (i < 0 || i >= list.size() || i == sel) return;
        int old = sel;
        tries = 0;
        sel = i;
        for (int n : new int[]{old, i}) { ViewHolder h = findViewHolderForAdapterPosition(n); if (h != null) ((Item) h.itemView).mark(n == sel); else getAdapter().notifyItemChanged(n); }
        if (getLayoutManager().findViewByPosition(i) == null) scrollToPosition(i);
        removeCallbacks(middle);
        post(middle);
    }
    private int tries;
    private final Runnable middle = this::middle;
    private void middle() {
        View v = getLayoutManager().findViewByPosition(sel);
        // two changes in a row can leave it out of sight
        if (v == null) { if (sel < list.size() && tries++ < 3) { scrollToPosition(sel); post(middle); } return; }
        tries = 0;
        smoothScrollBy((v.getLeft() + v.getRight() - getWidth()) / 2, 0, U.EASE);
    }

    private final class A extends Adapter<ViewHolder> {
        @Override public int getItemCount() { return list.size(); }
        @Override public ViewHolder onCreateViewHolder(ViewGroup p, int t) {
            Item v = new Item(p.getContext());
            ViewHolder h = new ViewHolder(v) { };
            v.setOnClickListener(x -> { int i = h.getAdapterPosition(); if (i >= 0) { follow(i); owner.railPick(i); } });
            return h;
        }
        @Override public void onBindViewHolder(ViewHolder h, int i) { ((Item) h.itemView).set(list.get(i), i == sel); }
    }

    private final class Item extends View {
        private E e;
        private float f;
        private ValueAnimator an;
        private final TextPaint p = U.paint(icons ? 11.5f : 14, icons ? 1 : 2, U.INK);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        Item(Context c) { super(c); setClickable(true); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); setLayoutParams(new RecyclerView.LayoutParams(-2, -1)); }
        void set(E x, boolean on) { if (an != null) an.cancel(); e = x; f = on ? 1 : 0; setContentDescription(x.text); setSelected(on); requestLayout(); invalidate(); }
        void mark(boolean on) {
            setSelected(on);
            if (an != null) an.cancel();
            an = ValueAnimator.ofFloat(f, on ? 1 : 0);
            an.setDuration(200);
            an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
            an.start();
        }
        @Override protected void onMeasure(int a, int b) { setMeasuredDimension(e == null ? 0 : Math.round(icons ? Math.max(U.px(72), p.measureText(e.text) + U.px(20)) : p.measureText(e.text) + U.px(36)), MeasureSpec.getSize(b)); }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (e == null) return;
            float w = getWidth(), h = getHeight();
            if (icons) {
                int col = U.mix(isPressed() ? U.INK : U.DIM, U.ACC, f);
                U.icon(c, e.icon == null ? "list" : e.icon, (w - U.px(24)) / 2, U.px(9), U.px(24), col);
                p.setColor(U.mix(isPressed() ? U.INK : U.DIM, U.INK, f));
                U.center(c, e.text, p, U.px(4), w - U.px(4), U.px(49));
            } else {
                r.set(U.px(4), h / 2 - U.px(17), w - U.px(4), h / 2 + U.px(17));
                q.setColor(U.mix(isPressed() ? U.HI : U.PANEL, U.INK, f));
                c.drawRoundRect(r, r.height() / 2, r.height() / 2, q);
                p.setColor(U.mix(U.SOFT, U.DARK, f));
                U.center(c, e.text, p, U.px(14), w - U.px(14), h / 2 - (p.ascent() + p.descent()) / 2);
            }
        }
    }
}
