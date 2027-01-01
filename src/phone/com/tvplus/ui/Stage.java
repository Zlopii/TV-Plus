// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.os.SystemClock;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.tv.widget.ObjectAdapter;
import androidx.recyclerview.widget.*;
import com.example.idan.box.model.Video;
import java.util.*;

/** One page of the phone version: picture, rows, sections, and on Home the player that opens out of the picture. */
final class Stage extends FrameLayout implements Rows.Owner, Rail.Owner, Preview.Out, Live.Owner, Hero.Owner {
    Host host;
    final FragmentActivity a;
    private final TextureView shots;
    private final SurfaceView video;
    private final androidx.media3.ui.SubtitleView subs;
    private final Still still;
    /** Lies between the taker of the card pictures and the film, black while a channel fills the screen. */
    private final View dark;
    private final Hero hero;
    final RecyclerView grid;
    private final GridLayoutManager lm;
    private final Rows rows;
    private final Rail rail;
    private final Head head;
    private final Msg msg;
    private Live live;
    private final Preview preview;
    private Keys keys;
    private float ratio = 16 / 9f;
    private boolean fill, ended, first = true, busy;
    private String revealed;
    private M now;
    final Rect safe = new Rect();
    private final RectF box = new RectF();
    private final List<Video> channels = new ArrayList<>();
    private int page = -1;
    private String heroKey = "";
    private int keyboard;
    private final Set<ObjectAdapter> watched = Collections.newSetFromMap(new IdentityHashMap<>());

    Stage(FragmentActivity a, Host h) {
        super(a);
        U.way(this);
        this.a = a;
        host = h;
        boolean home = h.type == Host.HOME, pic = home || h.type == Host.DETAILS;
        setClipChildren(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        setBackgroundColor(U.BG);
        shots = new TextureView(a);
        shots.setOpaque(true);
        video = new SurfaceView(a);
        video.setVisibility(INVISIBLE);
        still = new Still(a);
        dark = new View(a);
        dark.setBackgroundColor(Color.BLACK);
        dark.setVisibility(INVISIBLE);
        if (home) {
            // taker of the card pictures; always lies under the picture on top
            addView(shots, new LayoutParams(480, 270, android.view.Gravity.LEFT | android.view.Gravity.TOP));
            addView(dark, new LayoutParams(-1, -1));
            addView(video, new LayoutParams(1, 1));
        }
        if (pic) addView(still, new LayoutParams(-1, -1));
        hero = pic ? new Hero(a, this, home) : null;
        rows = new Rows(this, hero);
        rows.flat = h.type == Host.SEARCH || a instanceof com.example.idan.box.ui.VodEpisodesBrowserActivity;
        grid = new RecyclerView(a);
        grid.setLayoutManager(lm = new GridLayoutManager(a, Rows.SPANS));
        lm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() { @Override public int getSpanSize(int i) { return rows.span(i); } });
        grid.addItemDecoration(new Rows.Gaps(rows));
        if (home) grid.addItemDecoration(new Version());
        grid.setItemAnimator(null);
        grid.setClipToPadding(false);
        grid.setOverScrollMode(OVER_SCROLL_NEVER);
        grid.setAdapter(rows);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView v, int x, int y) { place(); if (y != 0) preview.touched(); }
            @Override public void onScrollStateChanged(RecyclerView v, int s) { if (s == RecyclerView.SCROLL_STATE_DRAGGING) { picked = -1; if (keys != null) keys.fold(); } if (s == RecyclerView.SCROLL_STATE_IDLE) { jumping = false; place(); calm(); } }
        });
        grid.addOnLayoutChangeListener((v, a1, b1, c1, d1, a2, b2, c2, d2) -> post(this::place));
        addView(grid, new LayoutParams(-1, -1));
        msg = new Msg();
        addView(msg, new LayoutParams(-1, -1));
        rail = new Rail(a, this, home);
        addView(rail, new LayoutParams(-1, U.px(home ? 60 : 52), home ? Gravity.BOTTOM : Gravity.TOP));
        rail.setVisibility(GONE);
        head = new Head();
        addView(head, new LayoutParams(-1, U.px(56)));
        if (h.type == Host.SEARCH) addView(keys = new Keys(a, h, this), new LayoutParams(-1, -2));
        preview = new Preview(a, video, shots, this);
        subs = new androidx.media3.ui.SubtitleView(a, null);
        if (home) {
            subs.setVisibility(GONE);
            addView(subs, new LayoutParams(1, 1));
            preview.cues = subs::setCues;
            live = new Live(a, this, preview);
            addView(live, new LayoutParams(-1, -1));
        }
        setOnApplyWindowInsetsListener((v, i) -> { insets(i); return i; });
    }

    @SuppressWarnings("deprecation")
    private void insets(WindowInsets i) {
        Rect r = new Rect(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
        if (android.os.Build.VERSION.SDK_INT >= 28 && i.getDisplayCutout() != null) {
            DisplayCutout c = i.getDisplayCutout();
            r.set(Math.max(r.left, c.getSafeInsetLeft()), Math.max(r.top, c.getSafeInsetTop()), Math.max(r.right, c.getSafeInsetRight()), Math.max(r.bottom, c.getSafeInsetBottom()));
        }
        // the keyboard is no edge of the screen
        int kb = r.bottom > U.px(140) ? r.bottom : 0;
        if (kb > 0) r.bottom = safe.bottom;
        if (kb == keyboard && r.equals(safe)) return;
        keyboard = kb;
        safe.set(r);
        edges();
    }

    void begin() {
        host.refresh = this::later;
        busy = host.type != Host.SEARCH;
        rebuild();
        host.open();
        if (host.type == Host.DETAILS && host.source() != null) show(M.of(host.source(), M.POSTER));
        postDelayed(slow, 30000);
        off = host.type == Host.HOME && !Fix.online();
        postDelayed(net, 1200);
        if (host.type == Host.HOME) postDelayed(minute, 3000);
        post(() -> a.getWindow().getDecorView().setBackgroundColor(U.BG));
        requestApplyInsets();
        if (keys == null) requestFocus();
        if (host.type == Host.HOME) veil();
    }

    /** The opening picture fades away once the page under it is there. */
    private View veil;
    private void veil() {
        int id = Hooks.opened ? 0 : getResources().getIdentifier("tvp_open", "drawable", a.getPackageName());
        if (id == 0) return;
        veil = new View(a);
        veil.setBackgroundResource(id);
        addView(veil, new LayoutParams(-1, -1));
        postDelayed(this::enter, 3500);
    }
    private void enter() {
        if (veil == null) return;
        View v = veil;
        veil = null;
        Hooks.opened = true;
        Flow.rise(grid, hero);
        v.animate().alpha(0).setDuration(300).withLayer().withEndAction(() -> removeView(v)).start();
    }

    // ---- without a connection ---------------------------------------------

    /** Says so at once, and opens the page again as soon as the connection is back. */
    private boolean cut;
    private boolean lost;
    /** Home was opened without a connection: the original then shows its built-in list, with channels that are long gone. */
    private boolean off;
    private final Runnable net = new Runnable() {
        @Override public void run() {
            if (ended) return;
            boolean empty = rows.list.isEmpty() || host.type == Host.HOME && channels.isEmpty();
            if (Fix.online()) {
                if ((cut || off) && a.hasWindowFocus()) { cut = off = false; if (host.type == Host.HOME) a.recreate(); else again(); return; }
                if (lost) { lost = false; preview.back(); later(); }
                if (!empty && host.type != Host.HOME) return;
            } else if (!empty) lost = true;
            else if (host.type != Host.SEARCH) {
                cut = true;
                enter();
                if (rows.list.isEmpty()) { busy = false; msg.say(host.silent()); }
            }
            postDelayed(this, cut ? 2000 : 3000);
        }
    };
    /** The same page once more. */
    private void again() { a.startActivity(a.getIntent().addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)); a.finish(); a.overridePendingTransition(0, 0); }

    /** Search: results of a text that is gone go too. */
    void wipe(boolean on) { if (blank == on) return; blank = on; if (on) later(); }
    private boolean blank;
    /** The search field has changed its height. */
    void room() { edges(); }

    private final Runnable slow = this::quiet;
    private void quiet() { if (rows.list.isEmpty() && host.type == Host.LIST) { busy = false; msg.say(host.silent()); } }

    void end() { ended = true; preview.end(); removeCallbacks(rebuild); removeCallbacks(net); removeCallbacks(minute); removeCallbacks(slow); if (live != null) live.end(); }

    // ---- places -----------------------------------------------------------

    private boolean wide() { return getWidth() >= U.px(600); }
    boolean lying() { return getWidth() > getHeight(); }
    private boolean small() { return android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode(); }
    @Override public float base() { return box.bottom; }

    private void edges() {
        int w = getWidth(), h = getHeight();
        if (w == 0) return;
        rows.wide = w / U.s;
        boolean home = host.type == Host.HOME;
        RectF old = new RectF(box);
        if (!wide()) box.set(0, safe.top, w, safe.top + w * 9 / 16f);
        else { float hh = Math.min(w * 9 / 16f, h * .5f), ww = hh * 16 / 9; box.set(U.rtl ? 0 : w - ww, safe.top, U.rtl ? ww : w, safe.top + hh); }
        still.place(box);
        if (home) { LayoutParams q = (LayoutParams) shots.getLayoutParams(); q.topMargin = safe.top; q.leftMargin = (int) box.left; }
        LayoutParams p = (LayoutParams) head.getLayoutParams();
        p.height = U.px(56) + safe.top;
        p = (LayoutParams) rail.getLayoutParams();
        if (home) { p.height = U.px(60) + safe.bottom; rail.setPadding(rail.getPaddingLeft(), 0, rail.getPaddingRight(), safe.bottom); } else p.topMargin = headLow();
        boolean chips = !home && rail.getVisibility() == VISIBLE;
        int top = keys != null ? keys.tall() : hero != null && rows.only == null ? 0 : headLow() + (chips ? U.px(52) : U.px(4));
        int low = Math.max(keyboard, safe.bottom) + (home ? U.px(68) : U.px(16));
        if (grid.getPaddingTop() != top || grid.getPaddingBottom() != low) grid.setPadding(0, top, 0, low);
        if (keys != null) keys.setPadding(0, safe.top, 0, 0);
        if (live != null) live.place(safe, box);
        if (hero != null && !old.equals(box)) hero.requestLayout();
        head.requestLayout();
        fit();
        post(() -> { requestLayout(); place(); });
    }
    private int headLow() { return safe.top + U.px(56); }

    @Override protected void onSizeChanged(int w, int h, int x, int y) {
        super.onSizeChanged(w, h, x, y);
        post(() -> { edges(); rows.notifyDataSetChanged(); requestApplyInsets(); });
    }

    /** Which version this is: in the corner at the very bottom, below the settings. */
    private final class Version extends RecyclerView.ItemDecoration {
        private final TextPaint p = U.paint(13, 1, U.DIM);
        private final String s = Update.label(a);
        private boolean last(View v) {
            int i = grid.getChildAdapterPosition(v);
            return rows.only == null && i >= 0 && i == rows.cells.size() - 1 && rows.cells.get(i).r != null && rows.cells.get(i).r.kind == M.SET;
        }
        @Override public void getItemOffsets(Rect o, View v, RecyclerView g, RecyclerView.State t) { o.set(0, 0, 0, last(v) ? U.px(22) : 0); }
        @Override public void onDraw(Canvas c, RecyclerView g, RecyclerView.State t) {
            for (int i = 0; i < g.getChildCount(); i++) {
                View v = g.getChildAt(i);
                if (last(v)) c.drawText(s, U.rtl ? U.px(16) : g.getWidth() - U.px(16) - p.measureText(s), v.getBottom() + U.px(10), p);
            }
        }
    }

    /** How far the picture on top has been pushed up. */
    private float up() {
        if (hero == null || rows.only != null) return -getHeight();
        View v = lm.findViewByPosition(0);
        return v == hero ? hero.getTop() : -getHeight();
    }

    private boolean jumping, awake = true;
    private int picked = -1;
    /** Everything that follows the finger. */
    private void place() {
        if (ended) return;
        float up = up();
        if (hero != null) { still.setTranslationY(up); shots.setTranslationY(up); if (!watching() && !leaving) { video.setTranslationY(up); subs.setTranslationY(up); } }
        head.on(hero == null || rows.only != null ? 1 : Math.max(0, Math.min(1, -up / Math.max(1, box.height() * .6f))));
        // out of sight nothing needs to run
        boolean see = hero == null || -up < box.height() * .6f;
        if (host.type == Host.HOME && see != awake && !watching()) { awake = see; preview.focus(see && now != null && now.live ? (Video) now.item : null); }
        if (jumping || rail.getVisibility() != VISIBLE || rows.only != null) return;
        float line = host.type == Host.HOME ? headLow() + U.px(120) : headLow() + U.px(120);
        int at = -1;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            int n = grid.getChildAdapterPosition(v);
            if (n < 0 || n >= rows.cells.size() || rows.cells.get(n).r == null || v.getTop() > line && at >= 0) continue;
            int k = rows.list.indexOf(rows.cells.get(n).r);
            if (v.getTop() <= line || at < 0) at = k;
        }
        // the last sections cannot come up to the line: there the one that was asked for counts
        if (!grid.canScrollVertically(1) && grid.canScrollVertically(-1)) at = picked >= 0 ? picked : rows.list.size() - 1;
        rail.follow(at);
    }

    /** The whole picture, or the whole screen. */
    private void fit() {
        float w = getWidth(), h = getHeight();
        if (h == 0 || live == null) return;
        boolean whole = small() || watching() && lying();
        dark.setVisibility(whole ? VISIBLE : INVISIBLE);
        if (!whole) { w = box.width(); h = box.height(); }
        float s = w / h, bw = w, bh = h;
        boolean wider = ratio > s;
        if (Math.abs(ratio - s) >= .03f) { if (wider != (fill && whole)) h = w / ratio; else w = h * ratio; }
        LayoutParams p = (LayoutParams) video.getLayoutParams();
        int l = Math.round((whole ? 0 : box.left) + (bw - w) / 2), t = Math.round((whole ? 0 : box.top) + (bh - h) / 2);
        if (p.width != Math.round(w) || p.height != Math.round(h) || p.leftMargin != l || p.topMargin != t) {
            p.width = Math.round(w); p.height = Math.round(h); p.leftMargin = l; p.topMargin = t; p.gravity = Gravity.LEFT | Gravity.TOP;
            video.setLayoutParams(p);
        }
        LayoutParams q = (LayoutParams) subs.getLayoutParams();
        q.width = Math.round(bw); q.height = Math.round(bh); q.leftMargin = Math.round(whole ? 0 : box.left); q.topMargin = Math.round(whole ? 0 : box.top); q.gravity = Gravity.LEFT | Gravity.TOP;
        subs.setLayoutParams(q);
    }

    // ---- data -------------------------------------------------------------

    private final ObjectAdapter.DataObserver watch = new ObjectAdapter.DataObserver() {
        @Override public void onChanged() { later(); }
        @Override public void onItemRangeChanged(int p, int n) { later(); }
        @Override public void onItemRangeInserted(int p, int n) { later(); }
        @Override public void onItemRangeRemoved(int p, int n) { later(); }
    };
    private final Runnable rebuild = this::rebuild;
    void later() { removeCallbacks(rebuild); postDelayed(rebuild, 80); }
    private void observe(ObjectAdapter x) { if (x != null && watched.add(x)) x.registerObserver(watch); }

    /** Several rows change at once: one round for all of them. */
    private final Runnable redo = new Runnable() { @Override public void run() { if (ended) return; rows.cells(); rows.notifyDataSetChanged(); } };
    private void rebuild() {
        if (ended) return;
        try {
            observe(host.rows());
            if (first) host.next();   // what is on now, if the guide is already here
            List<Rows.R> l = blank ? new ArrayList<>() : host.build();
            for (Rows.R r : l) observe(r.src);
            // a page with a single list needs no sliding
            if (host.type == Host.LIST && !(a instanceof com.example.idan.box.ui.VodEpisodesBrowserActivity)) rows.flat = l.size() == 1;
            boolean top = !grid.canScrollVertically(-1);
            rows.update(l);
            for (Rows.R r : rows.list) r.cards.changed = () -> { removeCallbacks(redo); post(redo); };
            if (first && host.type != Host.HOME && !l.isEmpty()) Hooks.log("page after " + Host.tapped() + " ms");
            List<Rail.E> e = new ArrayList<>();
            for (Rows.R r : rows.list) e.add(new Rail.E(r.title.isEmpty() ? "·" : r.title, r.icon));
            rail.set(e);
            boolean chips = host.type == Host.HOME ? !e.isEmpty() && rows.only == null : host.type == Host.LIST && e.size() > 1 && rows.only == null;
            if (chips != (rail.getVisibility() == VISIBLE)) { rail.setVisibility(chips ? VISIBLE : GONE); edges(); }
            if (host.type == Host.HOME) pages();
            if (!rows.list.isEmpty()) {
                if (busy) busy = false;
                msg.say(null);
                if (first) { first = false; shape(); if (host.type != Host.HOME || veil == null) Flow.rise(grid, hero); if (host.type == Host.HOME) { Hooks.log("home after " + Hooks.age() + " ms"); post(this::enter); postDelayed(() -> { if (!ended) Pages.ahead(); }, 2500); if (keep > 0) postDelayed(() -> { if (keep < rows.cells.size()) lm.scrollToPositionWithOffset(keep, headLow()); keep = 0; }, 250); } }
                if (top) grid.scrollToPosition(0);
            } else if (busy) msg.wait(true);
            if (watching()) live.refresh();
            if (keys != null) keys.results(rows.list);
            post(this::place);
            calm();
        } catch (Throwable x) { Hooks.log(x); postDelayed(rebuild, 400); }
    }

    /** What kinds of pages looked like when they were last open: the next one of a kind starts with that shape. */
    private static final Map<String, int[]> SHAPES = new HashMap<>();
    private String sort() { return a.getClass().getSimpleName() + host.type; }
    private void shape() {
        Rows.R r = rows.list.get(0);
        for (Rows.R x : rows.list) if (r.kind == M.BTN) r = x;
        if (r.kind == M.BTN) return;
        SHAPES.put(sort(), new int[]{rows.flat ? Card.columns(r.kind, rows.wide) == 1 ? Flow.Ghost.LIST : Flow.Ghost.GRID : Flow.Ghost.ROWS, r.kind});
    }

    // ---- the channels on top ----------------------------------------------

    private void pages() {
        String was = page >= 0 && page < channels.size() ? M.key(channels.get(page)) : a.getSharedPreferences("tvplus_ui", 0).getString("last", null);
        channels.clear();
        for (Rows.R r : rows.list) for (Object o : r.cards.items) if (o instanceof Video && M.isLive((Video) o)) channels.add((Video) o);
        preview.channels(channels);
        if (channels.isEmpty()) return;
        page = 0;
        for (int i = 0; i < channels.size(); i++) if (M.key(channels.get(i)).equals(was)) page = i;
        turnTo(page, false);
    }
    @Override public void turn(int d) { if (!channels.isEmpty()) turnTo((page + d + channels.size()) % channels.size(), true); }
    private void turnTo(int i, boolean hand) {
        page = i;
        M m = M.of(channels.get(i), M.LIVE);
        hero.pages(channels.size(), i);
        String id = m.key + m.title + m.sub + (int) (m.progress * 200);
        if (id.equals(heroKey)) return;
        boolean other = now == null || !m.key.equals(now.key);
        heroKey = id;
        now = m;
        hero.set(m);
        if (watching() || !other && !hand) return;
        revealed = null;
        still.reveal(false);
        still.show(Art.frame(m.channel));
        // the channels to both sides are one swipe away
        List<String> l = new ArrayList<>();
        int n = channels.size();
        for (int d : new int[]{1, -1, 2, -2, 3}) l.add(Art.frame(M.key(channels.get(((i + d) % n + n) % n))));
        Art.ahead(l);
        if (awake) preview.focus((Video) m.item);
    }
    @Override public void tap() { if (now != null && now.live) watch((Video) now.item); }

    private void show(M m) {
        now = m;
        if (hero != null) hero.set(m);
        head.invalidate();
        if (host.type != Host.DETAILS) return;
        String k = art(a, m);
        if (k != null) still.show(k);
    }
    /** The picture on top of the page of a film or a series. */
    static String art(android.content.Context c, M m) { return m.live ? null : Art.url(c, m.backdrop != null ? m.backdrop : m.image0().contains("image.tmdb.org") ? m.image.replace("/w185/", "/w780/") : m.image); }

    /** The films in sight have their large picture ready before one of them is opened. */
    private final Runnable ready = this::ready;
    private void ready() {
        if (ended || watching() || !Art.free()) return;
        List<String> l = new ArrayList<>();
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            if (v instanceof Card) big((Card) v, l);
            else if (v instanceof Rows.Line && ((Rows.Line) v).grid != null) { RecyclerView g = ((Rows.Line) v).grid; for (int j = 0; j < g.getChildCount(); j++) big((Card) g.getChildAt(j), l); }
        }
        if (!l.isEmpty()) Art.ahead(l);
    }
    private static void big(Card c, List<String> l) { if (c.m != null && c.m.backdrop != null && l.size() < 14) l.add(art(c.getContext(), c.m)); }
    void calm() { removeCallbacks(ready); postDelayed(ready, 500); }

    @Override public void frame(String key) {
        Art.changed(Art.frame(key));
        for (int i = 0; i < grid.getChildCount(); i++) {
            View l = grid.getChildAt(i);
            if (l instanceof Card) frame((Card) l, key);
            else if (l instanceof Rows.Line && ((Rows.Line) l).grid != null) { RecyclerView g = ((Rows.Line) l).grid; for (int j = 0; j < g.getChildCount(); j++) frame((Card) g.getChildAt(j), key); }
        }
        if (now != null && key.equals(now.channel) && revealed == null) still.renew(Art.frame(key));
        if (live != null) live.frame(key);
    }
    private static void frame(Card c, String key) { if (c.m != null && key.equals(c.m.channel)) c.frame(); }

    @Override public void live(String key, boolean on) {
        if (on && (watching() ? key.equals(M.key(live.current())) : now != null && key.equals(now.channel))) { revealed = key; still.reveal(true); if (watching()) live.waiting(false); }
        else if (!on) { revealed = null; still.reveal(false); }
    }
    @Override public void waiting(boolean on) { if (watching()) live.waiting(on); }
    @Override public void failed(String key) { if (watching()) live.failed(); }
    @Override public void ratio(float x) { ratio = x; fit(); if (watching()) live.shape(x); }
    @Override public void fill(boolean on) { fill = on; fit(); }

    // ---- watching a channel -----------------------------------------------

    private boolean leaving;
    boolean watching() { return live != null && live.on; }

    /** The picture on top becomes the player; the page makes room for the channels and the guide. */
    boolean watch(Video v) {
        if (live == null || watching()) return false;
        List<Video> l = new ArrayList<>();
        Rows.R r = null;
        for (Rows.R x : rows.list) for (Object o : x.cards.items) if (o instanceof Video && M.key((Video) o).equals(M.key(v)) && r == null) r = x;
        if (r != null) for (Object o : r.cards.items) if (o instanceof Video && M.isLive((Video) o)) l.add((Video) o);
        if (l.isEmpty()) l.add(v);
        boolean same = now != null && M.key(v).equals(now.channel) && -up() < box.height();
        live.open(l, v);
        menus(false);
        video.animate().translationY(0).setDuration(280).setInterpolator(U.EASE).start();
        still.animate().translationY(0).setDuration(280).setInterpolator(U.EASE).start();
        subs.setTranslationY(0);
        subs.setVisibility(VISIBLE);
        if (!same) { revealed = null; still.reveal(false); still.show(Art.frame(M.key(v))); }
        preview.play(v);
        remember(v);
        Hooks.bars(a, !lying());
        fit();
        Hooks.auto(a, true, ratio);
        return true;
    }
    private void remember(Video v) { a.getSharedPreferences("tvplus_ui", 0).edit().putString("last", M.key(v)).apply(); }

    private void menus(boolean on) {
        for (View v : new View[]{grid, rail, head}) {
            v.animate().cancel();
            if (on) v.setVisibility(v == rail && (rows.list.isEmpty() || rows.only != null) ? GONE : VISIBLE);
            v.animate().alpha(on ? 1 : 0).translationY(on ? 0 : v == grid ? U.px(60) : v == rail ? U.px(60) : 0).setDuration(on ? 260 : 200).setInterpolator(U.EASE)
                    .withEndAction(() -> { if (!on && watching()) v.setVisibility(INVISIBLE); }).start();
        }
        still.clear(!on);
    }

    @Override public void zap(Video v) {
        zap(v, null);
    }
    private void zap(Video v, Preview.Place p) {
        revealed = null;
        still.reveal(false);
        // the picture of the card is upright; lying it would sit small in the corner
        still.show(lying() ? null : Art.frame(M.key(v)));
        preview.play(v, p);
        remember(v);
    }

    @Override public void back() {
        Video v = live.current();
        live.close();
        Hooks.auto(a, false, ratio);
        subs.setVisibility(GONE);
        Hooks.bars(a, true);
        Hooks.turn(a);
        for (int i = 0; i < channels.size(); i++) if (M.key(channels.get(i)).equals(M.key(v))) { heroKey = ""; page = i; now = M.of(v, M.LIVE); hero.set(now); hero.pages(channels.size(), i); }
        preview.unplay();
        menus(true);
        leaving = true;
        float up = up();
        awake = -up < box.height() * .6f;
        still.animate().cancel();
        still.setTranslationY(up);
        video.animate().translationY(up).setDuration(260).setInterpolator(U.EASE).withEndAction(() -> { leaving = false; place(); }).start();
        if (!awake) preview.focus(null);
        fit();
        requestFocus();
    }
    @Override public void turned() { fit(); Hooks.bars(a, !(watching() && lying())); }

    // ---- life of the page -------------------------------------------------

    private final Runnable minute = new Runnable() { @Override public void run() { if (ended) return; if (getWindowVisibility() == VISIBLE && host.next()) { heroKey = ""; later(); } postDelayed(this, Fix.day == null ? 3000 : 30000); } };
    private boolean asleep;
    /** Place on Home while it is made anew. */
    private static int keep;
    private Preview.Place left;
    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (live == null) return;
        if (v != VISIBLE) { if (!asleep) { asleep = watching(); left = asleep ? preview.place() : null; } preview.halt(); revealed = null; still.reveal(false); }
        else if (asleep) { asleep = false; if (watching()) zap(live.current(), left); left = null; }
    }
    @Override public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        if (on && !hasFocus() && keys == null) requestFocus();
        if (on) requestApplyInsets();
        if (on && Hooks.fresh && host.type == Host.LIST) { Hooks.fresh = false; again(); return; }
        // favourites, watched marks and the settings may have changed on another page
        if (on && !watching()) { if (host.type == Host.HOME && host.changed()) { keep = lm.findFirstVisibleItemPosition(); a.recreate(); return; } if (rows.list.size() > 0) later(); }
        if (watching()) { if (on) Hooks.bars(a, !lying()); return; }
        if (host.type != Host.HOME) return;
        if (on) { preview.start(); if (now != null && now.live && awake) preview.focus((Video) now.item); } else preview.pause();
    }
    @Override protected void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); if (live != null) live.small(small()); }
    /** A Home that was built anew can come into a window that already has the focus; then nobody tells it to start the pictures. */
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(() -> { if (!ended && hasWindowFocus() && host.type == Host.HOME && !watching() && getWindowVisibility() == VISIBLE) { preview.start(); if (now != null && now.live && awake) preview.focus((Video) now.item); } }, 700);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        end();
        for (ObjectAdapter x : watched) try { x.unregisterObserver(watch); } catch (Throwable ignored) { }
    }

    /** A quick swipe on a busy phone can arrive as "down here, up there" with nothing in between, and Android takes that for a tap. */
    private float downX, downY;
    private boolean moved;
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int w = e.getActionMasked();
        if (w == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); moved = false; }
        else if (w == MotionEvent.ACTION_MOVE) moved = true;
        else if (w == MotionEvent.ACTION_UP && !moved && Math.hypot(e.getX() - downX, e.getY() - downY) > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            for (int i = 1; i <= 4; i++) {
                float k = i / 4f;
                MotionEvent m = MotionEvent.obtain(e.getDownTime(), e.getDownTime() + (long) ((e.getEventTime() - e.getDownTime()) * k), MotionEvent.ACTION_MOVE, downX + (e.getX() - downX) * k, downY + (e.getY() - downY) * k, 0);
                super.dispatchTouchEvent(m);
                m.recycle();
            }
        }
        return super.dispatchTouchEvent(e);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) { if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) goBack(); return true; }
        if (watching() && live.key(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    void goBack() {
        if (watching()) { if (!live.back()) back(); return; }
        if (rows.only != null) { all(null); return; }
        if (host.type != Host.HOME) { a.finish(); return; }
        if (grid.canScrollVertically(-1)) { if (lm.findFirstVisibleItemPosition() > 4) grid.scrollToPosition(4); grid.smoothScrollToPosition(0); return; }
        a.moveTaskToBack(true);
    }

    // ---- what the rows report ---------------------------------------------

    private android.os.Parcelable place;
    /** A row opened up as a page of its own; null goes back to the rows. */
    @Override public void all(Rows.R r) {
        if (r != null) place = lm.onSaveInstanceState();
        rows.only = r == null ? null : r.key;
        rail.setVisibility(r != null || host.type != Host.HOME && rows.list.size() < 2 ? GONE : VISIBLE);
        grid.setAlpha(0);
        grid.setTranslationY(U.px(r != null ? 26 : 0));
        rows.cells();
        grid.scrollToPosition(0);
        edges();
        if (r == null && place != null) { lm.onRestoreInstanceState(place); place = null; }
        grid.animate().alpha(1).translationY(0).setDuration(220).setInterpolator(U.EASE).start();
        still.animate().alpha(r == null ? 1 : 0).setDuration(160).start();
        head.title(r == null ? null : r.title);
        post(this::place);
    }

    @Override public void railPick(int i) {
        if (i < 0 || i >= rows.list.size()) return;
        if (rows.only != null) { place = null; all(null); }
        picked = i;
        int to = rows.find(rows.list.get(i)), at = lm.findFirstVisibleItemPosition();
        if (to < 0) return;
        final int off = headLow() + (host.type == Host.HOME ? 0 : U.px(52));
        // a short way before the goal, then the rest in sight
        if (Math.abs(to - at) > 7) lm.scrollToPositionWithOffset(to > at ? Math.max(0, to - 4) : Math.min(rows.cells.size() - 1, to + 4), off);
        if (host.type == Host.HOME && i == 0) { jumping = true; grid.post(() -> grid.smoothScrollToPosition(0)); return; }
        jumping = true;
        LinearSmoothScroller s = new LinearSmoothScroller(a) {
            @Override public int calculateDtToFit(int vs, int ve, int bs, int be, int p) { return (host.type == Host.HOME ? off : bs) - vs; }
            @Override protected float calculateSpeedPerPixel(android.util.DisplayMetrics m) { return 28f / m.densityDpi; }
        };
        s.setTargetPosition(to);
        grid.post(() -> lm.startSmoothScroll(s));
    }

    @Override public void click(Card c, Rows.R r) {
        if (c.m == null || r == null) return;
        // a station has no picture; the one of a channel that happens to be on top says nothing
        Bitmap b = c.m.kind == M.RADIO ? null : c.m.live ? Preview.frame(c.m.channel) : still.now();
        if (host.type == Host.LIST && c.m.kind == M.WIDE) c.m.show = host.title();
        if (keys != null) keys.fold();
        Cover.remember(b, c.m.kind == M.BTN && host.source() != null ? M.of(host.source(), M.POSTER) : c.m);
        host.click(this, c, r);
        if (!watching()) preview.resumeSoon(this);
    }
    @Override public void longClick(Card c, Rows.R r) { if (c.m != null) Cover.remember(c.m.live ? Preview.frame(c.m.channel) : still.now(), c.m); if (r != null && c.m != null) host.longClick(this, c, r); }
    @Override public void seen(Rows.R r, int pos) { grid.post(() -> { if (pos < r.cards.items.size()) host.near(r, pos); }); }

    void busy(boolean on) {
        busy = on;
        if (on) msg.wait(!rows.list.isEmpty() || host.type != Host.SEARCH); else msg.wait(false);
        if (!on && host.type == Host.LIST) { removeCallbacks(slow); postDelayed(slow, 2500); }
    }

    // ---- small parts ------------------------------------------------------

    /** Name of the page, the way back and the search. */
    private final class Head extends FrameLayout {
        private final Tap back, find;
        private final TextPaint p = U.paint(19, 3, U.INK), brand = U.paint(20, 3, U.INK);
        private final Bitmap mark;
        private float f = -1;
        private String title;
        Head() {
            super(a);
            setWillNotDraw(false);
            Bitmap b = null;
            if (host.type == Host.HOME) { int id = getResources().getIdentifier("tvp_mark", "drawable", a.getPackageName()); BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 4; if (id != 0) b = BitmapFactory.decodeResource(getResources(), id, o); }
            mark = b;
            addView(back = new Tap(a, "chev", null, Tap.BARE, 24, Stage.this::goBack).say(U.t("Back", "חזרה")), new LayoutParams(U.px(48), U.px(48)));
            back.setRotation(U.rtl ? 0 : 180);
            addView(find = new Tap(a, "search", null, Tap.BARE, 24, host::search).say(U.t("Search", "חיפוש")), new LayoutParams(U.px(48), U.px(48)));
            find.setVisibility(host.canSearch() ? VISIBLE : GONE);
            if (host.type == Host.SEARCH) setVisibility(GONE);
        }
        void title(String t) { title = t; f = -1; place(); requestLayout(); invalidate(); }
        private final Paint dim = new Paint();
        void on(float x) { if (x == f) return; f = x; int al = (int) (255 * x); setBackgroundColor(Color.argb(al, 0x0e, 0x10, 0x11)); invalidate(); }
        @Override protected void onSizeChanged(int w, int h, int x, int y) { dim.setShader(new LinearGradient(0, 0, 0, h, 0x99000000, 0, Shader.TileMode.CLAMP)); }
        private boolean arrow() { return host.type != Host.HOME || rows.only != null; }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int z = U.px(48), y = safe.top + U.px(4), w = getWidth(), in = U.px(4);
            back.setVisibility(arrow() ? VISIBLE : GONE);
            back.layout(U.rtl ? w - in - z : in, y, U.rtl ? w - in : in + z, y + z);
            find.layout(U.rtl ? in : w - in - z, y, U.rtl ? in + z : w - in, y + z);
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), y = safe.top + U.px(28);
            // readable over a bright picture too
            if (f < 1 && hero != null) c.drawRect(0, 0, w, getHeight(), dim);
            if (!arrow()) {
                float z = U.px(26), x = U.rtl ? w - U.px(16) - z : U.px(16);
                if (mark != null) { RectF r = new RectF(x, y - z / 2, x + z, y + z / 2); c.drawBitmap(mark, null, r, new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG)); }
                U.line(c, "TV-Plus", brand, U.px(52), w - U.px(52), y + U.px(7));
                return;
            }
            String s = title != null ? title : host.title();
            if (s.isEmpty() && now != null) s = now.title;
            // on a page with a picture the name moves up here when it leaves the page
            p.setAlpha(title == null && hero != null ? (int) (255 * Math.max(0, f * 2 - 1)) : 255);
            U.line(c, s.replace('\n', ' '), p, U.px(56), w - U.px(56), y + U.px(7));
        }
        @Override public boolean onTouchEvent(MotionEvent e) { return f > .5f; }
    }

    /** Waiting sign, or why there is nothing. */
    private final class Msg extends View {
        private String text;
        private boolean wait;
        private long since;
        private final TextPaint p = U.paint(15.5f, 1, U.SOFT);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        Msg() { super(a); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(U.px(3.5f)); q.setStrokeCap(Paint.Cap.ROUND); q.setColor(U.ACC); }
        void wait(boolean on) { if (on && !wait) since = SystemClock.uptimeMillis(); wait = on; if (on) text = null; invalidate(); }
        void say(String s) { text = s; wait = false; invalidate(); }

        private Flow.Ghost ghost;
        private float seen;
        private long last;
        /** Instead of a turning circle the page shows its own shape, and that melts into what arrives. */
        private boolean ghost(Canvas c) {
            long now = SystemClock.uptimeMillis();
            boolean want = wait && rows.list.isEmpty() && (host.type == Host.LIST || host.type == Host.SEARCH || host.type == Host.DETAILS && hero.getBottom() > 0);
            if (want && ghost == null) {
                if (!Flow.on()) return false;
                ghost = new Flow.Ghost();
                int[] x = SHAPES.get(sort());
                if (x != null) { ghost.form = x[0]; ghost.kind = x[1]; }
                else if (rows.flat && host.type == Host.LIST) { ghost.form = Flow.Ghost.LIST; ghost.kind = M.WIDE; }
                else if (host.type == Host.DETAILS) { ghost.form = Flow.Ghost.ROWS; ghost.kind = M.WIDE; }
            }
            if (ghost == null) return false;
            // a page that is there at once needs nothing in between
            float step = Math.min(50, now - last) / (want ? 160f : 200f);
            last = now;
            if (!want || now - since > 90) seen = Math.max(0, Math.min(1, seen + (want ? step : -step)));
            if (seen > 0) ghost.draw(c, getWidth(), hero != null ? hero.getBottom() : grid.getPaddingTop(), getHeight(), rows.wide, now, seen);
            if (seen > 0) postInvalidateOnAnimation();
            return want;
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), y = getHeight() * .46f;
            if (!ghost(c) && wait && a.hasWindowFocus() && SystemClock.uptimeMillis() - since > 250) {
                float o = U.px(20);
                if (!rows.list.isEmpty()) { q.setStyle(Paint.Style.FILL); q.setColor(0xf01a1d1f); c.drawCircle(w / 2, y, o * 1.9f, q); q.setStyle(Paint.Style.STROKE); q.setColor(U.ACC); }
                c.drawArc(w / 2 - o, y - o, w / 2 + o, y + o, SystemClock.uptimeMillis() / 3 % 360, 250, false, q);
            }
            if (wait) postInvalidateOnAnimation();
            if (text != null && rows.list.isEmpty()) {
                StaticLayout l = Txt.layout(text, p, (int) Math.min(w - U.px(56), U.px(420)), 6, true);
                c.save();
                c.translate((w - l.getWidth()) / 2, y - l.getHeight() / 2f);
                l.draw(c);
                c.restore();
            }
        }
    }
}
