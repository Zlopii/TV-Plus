// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import com.example.idan.box.tv.widget.ListRow;
import com.example.idan.box.tv.widget.ObjectAdapter;
import androidx.recyclerview.widget.*;
import com.example.idan.box.model.Video;
import com.example.idan.box.model.VodGridItem;
import java.util.*;

/** The page: a picture area on top, then rows that slide sideways, or everything of one kind as a grid or list. */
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
        android.os.Parcelable place;
        final long born = android.os.SystemClock.uptimeMillis();
        boolean met;

        R(String key, String title, int kind, String icon, ListRow row, ObjectAdapter src, List<Object> items) {
            this.key = key; this.title = title; this.kind = kind; this.icon = icon; this.row = row; this.src = src; this.next = items;
            cards = new Cards(this);
        }
    }

    interface Owner {
        void click(Card c, R r);
        void longClick(Card c, R r);
        /** A row has been moved so far that this item is in sight. */
        void seen(R r, int pos);
        void all(R r);
    }

    /** A line of text shown where a row has nothing to offer. */
    static final class Note { final String text; Note(String t) { text = t; } }

    static final int TOP = 0, LINE = 1, HEAD = 2, CARD = 10, SPANS = 60;
    static final class Cell { final int type; final R r; final Object o; final int at; Cell(int t, R r, Object o, int at) { type = t; this.r = r; this.o = o; this.at = at; } }

    final List<R> list = new ArrayList<>();
    List<Cell> cells = new ArrayList<>();
    private final Owner owner;
    private final View top;
    private final RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();
    /** Everything open at once instead of rows. */
    boolean flat;
    /** Only this row. */
    String only;
    float wide = 400;
    private boolean judgeAll;

    Rows(Owner o, View top) { owner = o; this.top = top; for (int i = 0; i < 10; i++) pool.setMaxRecycledViews(i, 14); }

    /** Brings the shown rows in line with a new list. */
    void update(List<R> fresh) {
        final List<R> old = new ArrayList<>(list), out = new ArrayList<>();
        for (R f : fresh) {
            R keep = null;
            for (R o : old) if (o.key.equals(f.key) && o.title.equals(f.title)) { keep = o; break; }
            f.cards.owner = owner;
            // the click code of the app needs the current row object, so a replaced row takes over the old place
            if (keep != null && keep.row != f.row) { f.met = true; f.pos = keep.pos; f.place = keep.place; f.cards.judged = keep.cards.judged; f.cards.take(keep.cards.items); if (f.kind == M.WIDE && keep.kind == M.POSTER) f.kind = M.POSTER; out.add(f); }
            else if (keep != null) { keep.next = f.next; out.add(keep); }
            else { f.cards.take(f.next); f.next = null; out.add(f); }
        }
        list.clear();
        list.addAll(out);
        for (R r : out) if (r.next != null) { r.cards.set(r.next); r.next = null; }
        cells();
    }

    void cells() {
        final List<Cell> old = cells, now = new ArrayList<>();
        if (top != null && only == null) now.add(new Cell(TOP, null, null, 0));
        for (R r : list) {
            if (only != null && !only.equals(r.key)) continue;
            boolean open = flat || only != null || r.kind == M.BTN;
            if (!open) { now.add(new Cell(LINE, r, null, 0)); continue; }
            if (only == null && !r.title.isEmpty() && list.size() > 1) now.add(new Cell(HEAD, r, null, 0));
            for (int i = 0; i < r.cards.items.size(); i++) now.add(new Cell(CARD + r.cards.kind(r.cards.items.get(i)), r, r.cards.items.get(i), i));
        }
        cells = now;
        if (old.size() + now.size() > 1600) { notifyDataSetChanged(); return; }
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return old.size(); }
            @Override public int getNewListSize() { return now.size(); }
            @Override public boolean areItemsTheSame(int a, int b) { Cell x = old.get(a), y = now.get(b); return x.type == y.type && (x.r == null || y.r == null ? x.r == y.r : x.r.key.equals(y.r.key)) && (x.o == null || same(x.o, y.o)); }
            @Override public boolean areContentsTheSame(int a, int b) { Cell x = old.get(a), y = now.get(b); return x.type < CARD && x.r == y.r; }
            @Override public Object getChangePayload(int a, int b) { return this; }
        }, false).dispatchUpdatesTo(this);
    }

    /** Place of a row in the page. */
    int find(R r) { for (int i = 0; i < cells.size(); i++) if (cells.get(i).r == r) return i; return -1; }

    int span(int i) {
        Cell c = i < cells.size() ? cells.get(i) : null;
        if (c == null || c.type < CARD) return SPANS;
        if (c.type - CARD == M.BTN) { int n = c.r.cards.items.size(), k = Card.columns(M.BTN, wide); return wide < 560 && (c.at == 0 || n % 2 == 0 && c.at == n - 1) ? SPANS : SPANS / k; }
        return SPANS / Card.columns(c.type - CARD, wide);
    }

    /** Equal cards with the same margin at both edges of the screen. */
    static final class Gaps extends RecyclerView.ItemDecoration {
        private final Rows a;
        Gaps(Rows r) { a = r; }
        @Override public void getItemOffsets(Rect o, View v, RecyclerView p, RecyclerView.State s) {
            int i = p.getChildAdapterPosition(v);
            GridLayoutManager.LayoutParams lp = (GridLayoutManager.LayoutParams) v.getLayoutParams();
            if (i < 0 || i >= a.cells.size() || a.cells.get(i).type < CARD) { o.set(0, 0, 0, 0); return; }
            int kind = a.cells.get(i).type - CARD, n = SPANS / Math.max(1, lp.getSpanSize()), col = lp.getSpanIndex() / Math.max(1, lp.getSpanSize());
            float m = U.px(16), g = U.px(10), share = (2 * m + (n - 1) * g) / n, l = m + col * g - col * share, r = share - l;
            boolean list = Card.columns(kind, a.wide) == 1 || kind == M.LIVE || kind == M.WIDE || kind == M.LOGO;
            o.set(Math.round(U.rtl ? r : l), 0, Math.round(U.rtl ? l : r), U.px(list ? 0 : 10));
        }
    }

    @Override public int getItemCount() { return cells.size(); }
    @Override public int getItemViewType(int i) { return cells.get(i).type; }

    static final class VH extends RecyclerView.ViewHolder { Cell c; VH(View l) { super(l); } }

    /** Title of a row, with the way to all of it. */
    static final class Line extends FrameLayout {
        final RecyclerView grid;
        private final TextPaint p = U.paint(18, 3, U.INK), q = U.paint(13, 2, U.DIM);
        R r;
        Owner owner;
        private boolean press;
        Line(Context c, boolean cards) {
            super(c);
            setWillNotDraw(false);
            setClipChildren(false);
            if (!cards) { grid = null; return; }
            grid = new RecyclerView(c);
            grid.setLayoutManager(new LinearLayoutManager(c, 0, false));
            grid.setClipToPadding(false);
            grid.setPadding(U.px(16), 0, U.px(16), 0);
            grid.setItemAnimator(null);
            grid.setHasFixedSize(true);
            grid.setOverScrollMode(OVER_SCROLL_NEVER);
            grid.addItemDecoration(new RecyclerView.ItemDecoration() {
                @Override public void getItemOffsets(Rect o, View v, RecyclerView x, RecyclerView.State s) { int g = x.getChildAdapterPosition(v) == s.getItemCount() - 1 ? 0 : U.px(10); o.set(U.rtl ? g : 0, 0, U.rtl ? 0 : g, 0); }
            });
            grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override public void onScrolled(RecyclerView x, int dx, int dy) {
                    if (r == null || dx == 0) return;
                    int n = ((LinearLayoutManager) x.getLayoutManager()).findLastVisibleItemPosition();
                    if (n >= 0) { r.pos = n; owner.seen(r, n); }
                }
            });
            LayoutParams lp = new LayoutParams(-1, -1);
            lp.topMargin = U.px(44);
            addView(grid, lp);
        }
        private boolean more() {
            if (grid == null || r == null || r.cards.items.size() < 3) return false;
            float all = 0;
            for (Object o : r.cards.items) { all += Card.size(r.cards.kind(o))[0] + 10; if (U.px(all) > getWidth()) return true; }
            return false;
        }
        @Override protected void onDraw(Canvas c) {
            if (r == null) return;
            float w = getWidth(), a = U.px(16), y = U.px(29), z = 0;
            if (more()) {
                String s = U.t("All", "הכול");
                z = q.measureText(s) + U.px(26);
                q.setColor(press ? U.INK : U.DIM);
                float x = U.rtl ? a : w - a;
                c.drawText(s, U.rtl ? x + U.px(18) : x - U.px(18) - q.measureText(s), y - U.px(1), q);
                c.save();
                float i = U.px(15), l = U.rtl ? x : x - i;
                if (U.rtl) c.scale(-1, 1, l + i / 2, 0);
                U.icon(c, "chev", l, y - U.px(13), i, press ? U.INK : U.DIM);
                c.restore();
            }
            U.line(c, r.title, p, U.rtl ? a + z : a, U.rtl ? w - a : w - a - z, y);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getY() > U.px(48) || !more()) { if (press) { press = false; invalidate(); } return false; }
            if (e.getAction() == MotionEvent.ACTION_UP) { performClick(); owner.all(r); }
            press = e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE;
            invalidate();
            return true;
        }
    }

    @Override public VH onCreateViewHolder(ViewGroup p, int t) {
        if (t == TOP) return new VH(top);
        if (t == LINE || t == HEAD) {
            Line l = new Line(p.getContext(), t == LINE);
            l.owner = owner;
            if (l.grid != null) l.grid.setRecycledViewPool(pool);
            l.setLayoutParams(new GridLayoutManager.LayoutParams(-1, U.px(44)));
            return new VH(l);
        }
        int k = t - CARD;
        Card c = new Card(p.getContext(), k != M.BTN && Card.columns(k, 400) == 1 ? Card.LIST : Card.GRID);
        VH h = new VH(c);
        c.setOnClickListener(v -> { if (h.c != null) owner.click(c, h.c.r); });
        c.setOnLongClickListener(v -> { if (h.c == null) return false; v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); owner.longClick(c, h.c.r); return true; });
        c.setLayoutParams(new GridLayoutManager.LayoutParams(-1, -2));
        return h;
    }

    @Override public void onBindViewHolder(VH h, int i) {
        Cell c = cells.get(i);
        h.c = c;
        if (c.type == TOP) return;
        if (c.type >= CARD) {
            Card v = (Card) h.itemView;
            v.first = c.at == 0;
            v.onAspect = c.r.cards.judge(v);
            v.bind(c.r.cards.model(c.at));
            owner.seen(c.r, c.at);
            return;
        }
        Line l = (Line) h.itemView;
        R r = c.r;
        r.cards.owner = owner;
        l.r = null;
        if (c.type == HEAD) { l.r = r; l.getLayoutParams().height = U.px(44); l.invalidate(); return; }
        int hh = U.px(44 + Card.size(r.kind)[1] + 18);
        if (l.getLayoutParams().height != hh) { l.getLayoutParams().height = hh; l.requestLayout(); }
        if (l.grid.getAdapter() != r.cards) {
            l.grid.swapAdapter(r.cards, false);
            if (r.place != null) l.grid.getLayoutManager().onRestoreInstanceState(r.place); else l.grid.scrollToPosition(0);
        }
        l.r = r;
        l.invalidate();
        if (!r.met) { r.met = true; if (android.os.SystemClock.uptimeMillis() - r.born < 500) Flow.join(l); }
    }

    @Override public void onViewRecycled(VH h) {
        h.c = null;
        if (h.itemView instanceof Card) { ((Card) h.itemView).recycle(); return; }
        if (!(h.itemView instanceof Line)) return;
        Line l = (Line) h.itemView;
        if (l.r != null && l.grid != null) l.r.place = l.grid.getLayoutManager().onSaveInstanceState();
        l.r = null;
        if (l.grid != null) l.grid.setAdapter(null);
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
        boolean judged;
        Runnable changed;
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

        /** Pictures decide once per row whether it is a row of posters. */
        Card.OnAspect judge(Card c) {
            return judged || c.getContext() instanceof com.example.idan.box.ui.VodEpisodesBrowserActivity || r.kind != M.WIDE || r.icon != null && !r.icon.equals("fav") ? null : tall -> {
                if (judged) return;
                judged = true;
                if (tall) c.post(() -> { r.kind = M.POSTER; notifyDataSetChanged(); if (changed != null) changed.run(); });
            };
        }

        @Override public int getItemCount() { return items.size(); }
        @Override public int getItemViewType(int i) { return kind(items.get(i)); }
        @Override public CH onCreateViewHolder(ViewGroup p, int t) {
            Card c = new Card(p.getContext(), Card.ROW);
            CH h = new CH(c);
            c.setOnClickListener(v -> { if (h.from != null) h.from.owner.click(c, h.from.r); });
            c.setOnLongClickListener(v -> { if (h.from == null) return false; v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); h.from.owner.longClick(c, h.from.r); return true; });
            return h;
        }
        @Override public void onBindViewHolder(CH h, int i) {
            h.from = this;
            Card c = (Card) h.itemView;
            c.onAspect = judge(c);
            c.bind(model(i));
        }
        @Override public void onViewRecycled(CH h) { ((Card) h.itemView).recycle(); h.from = null; }
    }

    static final class CH extends RecyclerView.ViewHolder {
        Cards from;
        CH(Card c) { super(c); }
    }
}
