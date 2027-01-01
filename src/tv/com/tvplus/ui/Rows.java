// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.HorizontalGridView;
import com.example.idan.box.tv.widget.ListRow;
import com.example.idan.box.tv.widget.ObjectAdapter;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;
import com.example.idan.box.model.Video;
import com.example.idan.box.model.VodGridItem;
import java.util.*;

/** The rows of cards. Existing rows and cards are updated in place, so focus never jumps. */
final class Rows extends RecyclerView.Adapter<Rows.VH> {
    /** One row as the screen wants it shown. */
    static final class R {
        final String key, title;
        final ListRow row;
        final ObjectAdapter src;
        int kind;
        String icon;
        final Cards cards;
        int pos;
        List<Object> next;

        R(String key, String title, int kind, String icon, ListRow row, ObjectAdapter src, List<Object> items) {
            this.key = key; this.title = title; this.kind = kind; this.icon = icon; this.row = row; this.src = src; this.next = items;
            cards = new Cards(this);
        }
    }

    interface Owner {
        void click(Card c, R r);
        void longClick(Card c, R r);
        void picked(R r, int pos);
    }

    /** A line of text shown where a row has nothing to offer. */
    static final class Note { final String text; Note(String t) { text = t; } }

    final List<R> list = new ArrayList<>();
    private final Owner owner;
    private final RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();
    Rows(Owner o) { owner = o; for (int i = 0; i < 10; i++) pool.setMaxRecycledViews(i, 12); }

    static int height(int kind) { return 76 + (kind == M.BTN ? 84 : Card.size(kind)[1]) + 40; }

    /** Brings the shown rows in line with a new list. */
    void update(List<R> fresh) {
        final List<R> old = new ArrayList<>(list), out = new ArrayList<>();
        for (R f : fresh) {
            R keep = null;
            for (R o : old) if (o.key.equals(f.key) && o.title.equals(f.title)) { keep = o; break; }
            // the click code of the app needs the current row object, so a replaced row takes over the old place
            if (keep != null && keep.row != f.row) { f.pos = keep.pos; f.cards.take(keep.cards.items); if (f.kind != M.LIVE) f.kind = f.kind == M.WIDE && keep.kind == M.POSTER ? M.POSTER : f.kind; out.add(f); }
            else if (keep != null) { keep.next = f.next; out.add(keep); }
            else { f.cards.take(f.next); f.next = null; out.add(f); }
        }
        list.clear();
        list.addAll(out);
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return old.size(); }
            @Override public int getNewListSize() { return out.size(); }
            @Override public boolean areItemsTheSame(int a, int b) { return old.get(a).key.equals(out.get(b).key) && old.get(a).title.equals(out.get(b).title); }
            @Override public boolean areContentsTheSame(int a, int b) { return old.get(a) == out.get(b); }
            @Override public Object getChangePayload(int a, int b) { return this; }
        }, false).dispatchUpdatesTo(this);
        for (R r : out) if (r.next != null) { r.cards.set(r.next); r.next = null; }
    }

    @Override public int getItemCount() { return list.size(); }

    static final class Line extends FrameLayout {
        final HorizontalGridView grid;
        final TextPaint p = U.paint(38, 2, U.INK);
        R r;
        float on = 1;
        Line(Context c) {
            super(c);
            setWillNotDraw(false);
            setClipChildren(false);
            grid = new HorizontalGridView(c) {
                @Override public void onScrolled(int x, int y) { super.onScrolled(x, y); edge(); }
                @Override protected void onLayout(boolean ch, int l, int t, int r, int b) { super.onLayout(ch, l, t, r, b); edge(); }
                /** Cards that have passed make room for the side list. */
                private void edge() {
                    for (int i = 0; i < getChildCount(); i++) {
                        View v = getChildAt(i);
                        float gone = U.px(262) - (U.rtl ? getWidth() - v.getRight() : v.getLeft());
                        v.setAlpha(gone <= 0 ? 1 : Math.max(0, 1 - gone / U.px(110)));
                    }
                }
            };
            grid.setClipChildren(false);
            grid.setClipToPadding(false);
            grid.setItemAnimator(null);
            grid.setHasFixedSize(true);
            grid.setHorizontalSpacing(U.px(22));
            // the end of a row fills the screen instead of leaving one card alone
            grid.setWindowAlignment(BaseGridView.WINDOW_ALIGN_HIGH_EDGE);
            grid.setWindowAlignmentPreferKeyLineOverHighEdge(true);
            grid.setPaddingRelative(0, 0, U.px(96), 0);
            grid.setWindowAlignmentOffset(U.px(262));
            grid.setWindowAlignmentOffsetPercent(BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED);
            grid.setItemAlignmentOffset(0);
            grid.setItemAlignmentOffsetPercent(0);
            LayoutParams lp = new LayoutParams(-1, U.px(450));
            lp.topMargin = U.px(76);
            addView(grid, lp);
        }
        /** Fading a row must not cost an extra copy of the whole row. */
        @Override public boolean hasOverlappingRendering() { return false; }
        @Override protected void onDraw(Canvas c) {
            if (r == null) return;
            p.setColor(U.mix(U.OFF, U.INK, on));
            U.line(c, r.title, p, U.px(262), getWidth() - U.px(262), U.px(42));
        }
        @Override protected boolean onRequestFocusInDescendants(int d, Rect x) { return grid.requestFocus(d, x); }
    }

    static final class VH extends RecyclerView.ViewHolder { VH(Line l) { super(l); } }

    @Override public VH onCreateViewHolder(ViewGroup p, int t) {
        Line l = new Line(p.getContext());
        l.grid.setRecycledViewPool(pool);
        l.grid.setOnChildSelectedListener((parent, v, pos, id) -> {
            if (l.r == null || pos < 0) return;
            l.r.pos = pos;
            owner.picked(l.r, pos);
        });
        return new VH(l);
    }

    @Override public void onBindViewHolder(VH h, int i) {
        Line l = (Line) h.itemView;
        R r = list.get(i);
        r.cards.owner = owner;
        boolean focus = l.hasFocus();
        l.r = null;
        int hh = U.px(height(r.kind));
        if (l.getLayoutParams() == null) l.setLayoutParams(new ViewGroup.LayoutParams(-1, hh)); else l.getLayoutParams().height = hh;
        l.grid.getLayoutParams().height = U.px(height(r.kind) - 76);
        if (l.grid.getAdapter() != r.cards) l.grid.swapAdapter(r.cards, false);
        l.r = r;
        l.grid.setSelectedPosition(Math.min(r.pos, Math.max(0, r.cards.getItemCount() - 1)));
        l.setContentDescription(null);
        if (focus) l.grid.requestFocus();
        l.invalidate();
    }

    @Override public void onViewRecycled(VH h) {
        Line l = (Line) h.itemView;
        l.r = null;
        l.grid.setAdapter(null);
    }

    static boolean same(Object a, Object b) {
        if (a == b) return true;
        if (a instanceof Video && b instanceof Video) return M.key((Video) a).equals(M.key((Video) b));
        if (a instanceof VodGridItem && b instanceof VodGridItem) {
            VodGridItem x = (VodGridItem) a, y = (VodGridItem) b;
            return x.id == y.id && Objects.equals(x.title, y.title) && Objects.equals(x.videoUrl, y.videoUrl);
        }
        if (a instanceof Note && b instanceof Note) return ((Note) a).text.equals(((Note) b).text);
        return false;
    }

    static final class Cards extends RecyclerView.Adapter<CH> {
        List<Object> items = new ArrayList<>();
        final R r;
        Owner owner;
        private boolean judged;
        Cards(R r) { this.r = r; }
        void take(List<Object> l) { items = new ArrayList<>(l); }

        void set(List<Object> n) {
            final List<Object> o = items;
            items = new ArrayList<>(n);
            final List<Object> now = items;
            int k = Math.min(o.size(), n.size()), i = 0;
            while (i < k && same(o.get(i), n.get(i))) i++;
            if (i == k) {
                if (n.size() > k) notifyItemRangeInserted(k, n.size() - k);
                else if (o.size() > k) notifyItemRangeRemoved(k, o.size() - k);
                if (k > 0) notifyItemRangeChanged(0, k, this);
            } else if (o.size() + n.size() < 900) {
                DiffUtil.calculateDiff(new DiffUtil.Callback() {
                    @Override public int getOldListSize() { return o.size(); }
                    @Override public int getNewListSize() { return now.size(); }
                    @Override public boolean areItemsTheSame(int a, int b) { return same(o.get(a), now.get(b)); }
                    @Override public boolean areContentsTheSame(int a, int b) { return false; }
                    @Override public Object getChangePayload(int a, int b) { return Cards.this; }
                }, false).dispatchUpdatesTo(this);
            } else notifyDataSetChanged();
        }

        int kind(Object o) {
            if (r.kind == M.POSTER && r.icon != null && o instanceof VodGridItem && ((VodGridItem) o).level <= 0 && !(((VodGridItem) o).videoUrl + "").startsWith("{")) return M.ALL;
            return o instanceof Note ? M.WIDE : r.kind;
        }
        M model(int i) { return i < 0 || i >= items.size() ? null : M.of(items.get(i), kind(items.get(i))); }

        @Override public int getItemCount() { return items.size(); }
        @Override public int getItemViewType(int i) { return kind(items.get(i)); }
        @Override public CH onCreateViewHolder(ViewGroup p, int t) {
            Card c = new Card(p.getContext());
            CH h = new CH(c);
            c.setOnClickListener(v -> { Cards a = (Cards) h.getBindingAdapterCompat(); if (a != null) a.owner.click(c, a.r); });
            return h;
        }
        @Override public void onBindViewHolder(CH h, int i) {
            h.from = this;
            Card c = (Card) h.itemView;
            // pictures decide once per row whether it is a poster row
            c.onAspect = judged || c.getContext() instanceof com.example.idan.box.ui.VodEpisodesBrowserActivity || r.kind != M.WIDE || r.icon != null && !r.icon.equals("fav") ? null : tall -> {
                if (judged) return;
                judged = true;
                if (tall) c.post(() -> { r.kind = M.POSTER; notifyDataSetChanged(); if (r.cards.changed != null) r.cards.changed.run(); });
            };
            c.bind(model(i));
        }
        Runnable changed;
        @Override public void onViewRecycled(CH h) { ((Card) h.itemView).recycle(); h.from = null; }
    }

    static final class CH extends RecyclerView.ViewHolder {
        Cards from;
        CH(Card c) { super(c); }
        Cards getBindingAdapterCompat() { return from; }
    }
}
