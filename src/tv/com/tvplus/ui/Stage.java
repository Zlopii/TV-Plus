// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.graphics.*;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.tv.widget.*;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.VerticalGridView;
import androidx.leanback.widget.HorizontalGridView;
import com.example.idan.box.model.Video;
import java.text.SimpleDateFormat;
import java.util.*;

/** The new screen: picture, title area, rows and side list. */
final class Stage extends FrameLayout implements Rows.Owner, Rail.Owner, Preview.Out, Live.Owner {
    Host host;
    private final FragmentActivity a;
    private final TextureView shots;
    private final SurfaceView video;
    private final androidx.media3.ui.SubtitleView subs;
    private Live live;
    private float ratio = 16 / 9f;
    private boolean fill;
    private Back back;
    private final Hero[] hero = new Hero[2];
    private int turn;
    final VerticalGridView grid;
    private Rows rows;
    private final Rail rail;
    private Top top;
    private final Preview preview;
    private Keys keys;
    private String shown = "", revealed;
    private M now;
    private final Set<ObjectAdapter> watched = Collections.newSetFromMap(new IdentityHashMap<>());
    private final long born = SystemClock.elapsedRealtime();
    private boolean longDone, ended, first = true;
    private float shift;

    Stage(FragmentActivity a, Host h) {
        super(a);
        U.way(this);
        this.a = a;
        host = h;
        setClipChildren(false);
        // the picture behind everything is opaque: no colour is needed under it
        setFocusable(false);
        // the picture taker lies under the live picture, which lies under everything else
        shots = new TextureView(a);
        shots.setOpaque(true);
        video = new SurfaceView(a);
        video.setVisibility(INVISIBLE);
        video.setFocusable(false);
        if (h.type == Host.HOME) {
            addView(shots, new LayoutParams(U.px(480), U.px(270)));
            // a picture that is not 16:9 leaves the edges free, and there it could be seen at work
            shots.setTranslationX(1 - U.px(480));
            addView(video, new LayoutParams(-1, -1, Gravity.CENTER));
        }
        back = new Back(a);
        addView(back, new LayoutParams(-1, -1));
        for (int i = 0; i < 2; i++) {
            hero[i] = new Hero(a, h.type == Host.DETAILS ? 4 : 2);
            LayoutParams lp = new LayoutParams(-1, U.px(h.type == Host.SEARCH ? 1 : 390));
            lp.topMargin = U.px(54);
            addView(hero[i], lp);
        }
        hero[1].setAlpha(0);
        grid = new VerticalGridView(a) {
            @Override public void onScrolled(int x, int y) { super.onScrolled(x, y); fade(); }
            @Override public boolean hasOverlappingRendering() { return false; }
        };
        if (android.os.Build.VERSION.SDK_INT >= 26) grid.setDefaultFocusHighlightEnabled(false);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setItemAnimator(null);
        grid.setWindowAlignment(BaseGridView.WINDOW_ALIGN_NO_EDGE);
        grid.setWindowAlignmentOffset(0);
        grid.setWindowAlignmentOffsetPercent(BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED);
        grid.setItemAlignmentOffset(0);
        grid.setItemAlignmentOffsetPercent(0);
        LayoutParams lp = new LayoutParams(-1, -1);
        lp.topMargin = U.px(h.type == Host.SEARCH ? 560 : 480);
        addView(grid, lp);
        rows = new Rows(this);
        grid.setAdapter(rows);
        grid.addOnLayoutChangeListener((v, l, t, r, b, x, y, z, w) -> fade());
        if (h.type == Host.SEARCH) addView(keys = new Keys(a, h), new LayoutParams(-1, U.px(550)));
        rail = new Rail(a, this);
        addView(rail, new LayoutParams(-1, -1));
        if (h.type == Host.DETAILS || h.type == Host.SEARCH) rail.setVisibility(GONE);
        top = new Top();
        addView(top, new LayoutParams(-1, U.px(150)));
        if (h.type == Host.HOME) {
            LayoutParams low = new LayoutParams(-1, U.px(120), Gravity.BOTTOM);
            addView(version = new Version(), low);
            version.setAlpha(0);
        }
        preview = new Preview(a, video, shots, this);
        subs = new androidx.media3.ui.SubtitleView(a, null);
        if (h.type == Host.HOME) {
            subs.setVisibility(GONE);
            addView(subs, new LayoutParams(-1, -1));
            preview.cues = subs::setCues;
            live = new Live(a, this, preview);
            addView(live, new LayoutParams(-1, -1));
        }
    }

    void begin() {
        host.refresh = this::later;
        rebuild();
        host.open();
        if (host.type == Host.DETAILS && host.source() != null) show(M.of(host.source(), M.POSTER), null);
        else if (rows.list.isEmpty()) blank(U.t("Loading…", "טוען…"));
        if (host.type == Host.SEARCH) keys.requestFocus();
        postDelayed(slow, 30000);
        off = host.type == Host.HOME && !Fix.online();
        postDelayed(net, 1200);
        if (host.type == Host.HOME) postDelayed(minute, 3000);
        if (host.type == Host.HOME) veil(); else post(() -> a.getWindow().getDecorView().setBackground(null));
    }

    /** The opening picture lies over the finished home screen and fades away once everything under it is drawn. */
    private View veil;
    private final Runnable enter = this::enter;
    private boolean entered;
    private void veil() {
        int id = Hooks.opened ? 0 : getResources().getIdentifier("tvp_open", "drawable", a.getPackageName());
        if (id == 0) { entered = true; a.getWindow().getDecorView().setBackground(null); return; }
        veil = new View(a);
        veil.setBackgroundResource(id);
        addView(veil, new LayoutParams(-1, -1));
        postDelayed(enter, 5000);
    }
    private void enter() {
        if (entered || ended) return;
        entered = true;
        removeCallbacks(enter);
        // the first pictures of the cards make the box work; a fade during that would stutter
        final long until = SystemClock.uptimeMillis() + 1200;
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            long last; int calm;
            @Override public void doFrame(long t) {
                calm = last != 0 && t - last < 34_000_000L ? calm + 1 : 0;
                last = t;
                if (calm < 4 && SystemClock.uptimeMillis() < until) { veil.invalidate(); Choreographer.getInstance().postFrameCallback(this); return; }
                Hooks.opened = true;
                a.getWindow().getDecorView().setBackground(null);
                veil.animate().alpha(0).setDuration(420).setInterpolator(U.EASE).withLayer().withEndAction(() -> { removeView(veil); veil = null; }).start();
            }
        });
    }

    private final Runnable slow = () -> {
        if (rows.list.isEmpty() && host.type == Host.LIST) { top.busy = false; top.invalidate(); blank(host.silent()); }
    };

    /** Without a connection: says so at once, and opens the page again as soon as it is back. */
    private boolean cut;
    private boolean lost;
    /** Home was opened without a connection: the original then shows its built-in list, with channels that are long gone. */
    private boolean off;
    private final Runnable net = new Runnable() {
        @Override public void run() {
            if (ended) return;
            boolean empty = rows.list.isEmpty();
            if (host.type == Host.HOME && !empty) { empty = true; for (Rows.R r : rows.list) if (r.kind == M.LIVE) empty = false; }
            if (Fix.online()) {
                if ((cut || off) && a.hasWindowFocus()) { cut = off = false; if (host.type == Host.HOME) a.recreate(); else again(); return; }
                if (lost) { lost = false; preview.back(); later(); }
                if (!empty && host.type != Host.HOME) return;
            } else if (!empty) lost = true;
            else if (host.type != Host.SEARCH) {
                if (!cut && rows.list.isEmpty()) { top.busy = false; top.invalidate(); blank(host.silent()); if (host.type == Host.HOME) enter(); }
                cut = true;
            }
            postDelayed(this, cut ? 2000 : 3000);
        }
    };
    private void again() { a.startActivity(a.getIntent().addFlags(android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)); a.finish(); a.overridePendingTransition(0, 0); }
    private final Runnable minute = new Runnable() { @Override public void run() { if (ended) return; if (getWindowVisibility() == VISIBLE && host.next()) later(); postDelayed(this, Fix.day == null ? 3000 : 30000); } };

    private void blank(String s) {
        M m = new M();
        m.key = "blank" + s;
        m.title = host.title().isEmpty() ? s : host.title();
        m.desc = host.title().isEmpty() ? "" : s;
        show(m, null);
        VodPic(m);
    }
    private void VodPic(M m) { if (host.source() != null) m.logo = M.of(host.source(), M.SOURCE).logo; }

    void end() { ended = true; preview.end(); removeCallbacks(rebuild); removeCallbacks(net); removeCallbacks(minute); removeCallbacks(slow); }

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

    /** Rows come in one by one; until a key is pressed the page stands at its top. */
    private boolean pressed;
    private void rebuild() {
        if (ended) return;
        try {
            observe(host.rows());
            if (first) host.next();   // what is on now, if the guide is already here
            List<Rows.R> l = host.build();
            for (Rows.R r : l) observe(r.src);
            boolean in = grid.hasFocus();
            rows.update(l);
            for (int i = 0; i < rows.list.size(); i++) {
                Rows.R r = rows.list.get(i);
                r.cards.changed = () -> { int k = rows.list.indexOf(r); if (k >= 0) rows.notifyItemChanged(k); };
            }
            List<Rail.E> e = new ArrayList<>();
            e.add(new Rail.E(U.t("Search", "חיפוש"), "search"));
            List<Video> ch = new ArrayList<>();
            for (Rows.R r : rows.list) {
                e.add(new Rail.E(r.title, r.icon));
                if (host.type == Host.HOME) for (Object o : r.cards.items) if (o instanceof Video && M.isLive((Video) o)) ch.add((Video) o);
            }
            rail.set(e);
            preview.channels(ch);
            if (!rows.list.isEmpty() && first && host.type != Host.SEARCH) { first = false; Hooks.log(host.type == Host.HOME ? "home after " + Hooks.age() + " ms" : "page after " + Host.tapped() + " ms"); top.busy = false; post(() -> { if (!rail.open) grid.requestFocus(); }); if (host.type == Host.HOME) { post(enter); postDelayed(() -> { if (!ended) Pages.ahead(); }, 6000); } }
            else if (in && !rail.open && !watching()) post(() -> { if (!hasFocus()) grid.requestFocus(); });
            if (host.type == Host.LIST && !pressed) post(() -> { if (!pressed && grid.getSelectedPosition() > 0) grid.setSelectedPosition(0); });
            if (watching()) live.refresh();
            else if (now != null && !rail.open) post(() -> { View v = findFocus(); if (v instanceof Card && ((Card) v).m != null) { show(((Card) v).m, line(v)); rail.follow(rows.list.indexOf(line(v))); } });
            if (keys != null) keys.results(rows.list);
        } catch (Throwable x) { Hooks.log(x); postDelayed(rebuild, 400); }
    }

    // ---- what is in focus -------------------------------------------------

    private static Rows.R line(View v) {
        ViewParent p = v.getParent();
        while (p != null && !(p instanceof Rows.Line)) p = p.getParent();
        return p == null ? null : ((Rows.Line) p).r;
    }

    @Override public void requestChildFocus(View child, View focused) {
        super.requestChildFocus(child, focused);
        if (focused instanceof Card) {
            Card c = (Card) focused;
            Rows.R r = line(c);
            if (c.m != null && r != null) {
                show(c.m, r);
                rail.follow(rows.list.indexOf(r));
                int at = 0;
                while (at < r.cards.items.size() && r.cards.items.get(at) != c.m.item) at++;
                if (at < r.cards.items.size()) host.near(r, at);
            }
        }
    }

    @Override public void picked(Rows.R r, int pos) { }

    private void show(M m, Rows.R r) {
        String kick = host.type == Host.HOME ? (r == null ? "" : m.live && !m.title.equals(m.name) ? r.title + "  ·  " + m.name : r.title) : host.type == Host.LIST && r != null ? host.title() : "";
        if (m.kind == M.BTN && host.source() != null) m = M.of(host.source(), M.POSTER);
        if (host.type == Host.SEARCH) { now = m; picture(m); return; }
        String id = kick + "|" + m.title + "|" + m.desc + "|" + Arrays.toString(m.meta);
        if (!id.equals(shown)) {
            shown = id;
            Hero in = hero[turn ^= 1], out = hero[turn ^ 1];
            in.set(kick, m);
            out.animate().cancel();
            in.animate().cancel();
            out.setAlpha(0);
            in.setAlpha(0);
            in.setTranslationX(shift + (U.rtl ? -1 : 1) * U.px(26));
            in.animate().alpha(1).translationX(shift).setDuration(220).setInterpolator(U.EASE).start();
        }
        now = m;
        picture(m);
    }

    private long moved;
    private void picture(M m) {
        if (watching()) return;
        removeCallbacks(pic);
        // at once; only while a key is held down the picture waits until the cards stand still
        long t = SystemClock.uptimeMillis();
        if (t - moved < 180) postDelayed(pic, 180); else pic.run();
        moved = t;
        Video v = m.live && m.item instanceof Video && host.type == Host.HOME ? (Video) m.item : null;
        if (revealed != null && !revealed.equals(m.channel)) { revealed = null; back.reveal(false); }
        preview.focus(v);
    }
    private final Runnable pic = () -> {
        M m = now;
        if (m == null || watching()) return;
        String k = art(m);
        if (k != null || m.kind != M.BTN) back.show(k);
        removeCallbacks(this.ready);
        postDelayed(this.ready, 220);
    };
    /** The name of the picture behind an item (see Art). */
    private String art(M m) {
        if (m.live || m.channel != null) return Art.frame(m.channel);
        String u = host.art(m);
        if (u == null) u = m.backdrop;
        if (u == null && (m.kind == M.WIDE || m.kind == M.POSTER) && !m.image0().contains("image.tmdb.org") && m.image0().startsWith("http")) u = m.image;
        if (u == null && m.image0().contains("image.tmdb.org")) u = m.image.replace("/w185/", "/w780/");
        return Art.url(a, u);
    }

    /** What the next few key presses can reach is made ready: to both sides, then the rows below and above, where each of them stands. */
    private final Runnable ready = this::ready;
    private void ready() {
        if (ended || rows.list.isEmpty() || watching()) return;
        int i = Math.max(0, Math.min(grid.getSelectedPosition(), rows.list.size() - 1));
        List<String> l = new ArrayList<>();
        int p = rows.list.get(i).pos;
        for (int[] x : new int[][]{{0, 1}, {0, -1}, {1, 0}, {-1, 0}, {0, 2}, {0, -2}, {2, 0}, {0, 3}, {1, 1}, {-1, 1}, {0, 4}, {3, 0}, {1, 2}}) {
            int r = i + x[0];
            if (r < 0 || r >= rows.list.size()) continue;
            String[] s = known(rows.list.get(r), (x[0] == 0 ? p : rows.list.get(r).pos) + x[1]);
            if (s != null) l.add(s[0]);
        }
        Art.ahead(l);
        // and the pictures on the cards that come into sight next
        for (int r = i; r < Math.min(i + 4, rows.list.size()); r++) {
            Rows.R o = rows.list.get(r);
            for (int n = Math.max(0, o.pos) + (r == i ? 5 : 0), e = n + (r == i ? 5 : 7); n < e; n++) {
                String[] s = known(o, n);
                if (s != null && s[1] != null && cards.add(s[1])) Img.ahead(a, s[1], Integer.parseInt(s[2]));
            }
        }
    }
    /** Background, picture of the card and its size: worked out once for every item. */
    private final Map<Object, String[]> known = new IdentityHashMap<>();
    private final Set<String> cards = new HashSet<>();
    private String[] known(Rows.R r, int i) {
        if (i < 0 || i >= r.cards.items.size()) return null;
        Object o = r.cards.items.get(i);
        String[] s = known.get(o);
        if (s != null) return s;
        M m = r.cards.model(i);
        s = new String[]{art(m), Card.url(m), String.valueOf(Card.box(m.kind))};
        if (m.kind != M.ALL) known.put(o, s);
        return s;
    }

    // ---- live pictures ----------------------------------------------------

    @Override public void frame(String key) {
        Art.changed(Art.frame(key));
        for (int i = 0; i < grid.getChildCount(); i++) {
            View l = grid.getChildAt(i);
            if (l instanceof Rows.Line) {
                HorizontalGridView g = ((Rows.Line) l).grid;
                for (int j = 0; j < g.getChildCount(); j++) if (g.getChildAt(j) instanceof Card) {
                    Card c = (Card) g.getChildAt(j);
                    if (c.m != null && key.equals(c.m.channel)) c.frame();
                }
            }
        }
        if (now != null && key.equals(now.channel) && revealed == null) back.renew(Art.frame(key));
    }

    @Override public void live(String key, boolean on) {
        if (on && (watching() ? key.equals(M.key(live.current())) : now != null && key.equals(now.channel))) { revealed = key; back.reveal(true); }
        else if (!on) { revealed = null; back.reveal(false); }
    }

    @Override public void waiting(boolean on) { if (watching()) live.waiting(on); }
    @Override public void failed(String key) { if (watching()) live.failed(); }
    @Override public void ratio(float x) { ratio = x; fit(); }
    @Override public void fill(boolean on) { fill = on; fit(); }

    /** The whole picture, or the whole screen. */
    private void fit() {
        float w = getWidth(), h = getHeight(), s = w / Math.max(1, h);
        if (h == 0) return;
        boolean wide = ratio > s;
        // broadcasts a hair off 16:9 would otherwise get thin black edges
        if (Math.abs(ratio - s) < .03f) { w = h * s; }
        else if (wide != fill) h = w / ratio; else w = h * ratio;
        LayoutParams p = (LayoutParams) video.getLayoutParams();
        if (p == null || p.width == Math.round(w) && p.height == Math.round(h)) return;
        p.width = Math.round(w);
        p.height = Math.round(h);
        video.setLayoutParams(p);
    }

    // ---- watching a channel -----------------------------------------------

    boolean watching() { return live != null && live.on; }

    /** The menus slide away from the picture that is already running. */
    boolean watch(Video v) {
        if (live == null || watching()) return false;
        List<Video> l = new ArrayList<>();
        Rows.R r = null;
        for (Rows.R x : rows.list) for (Object o : x.cards.items) if (o instanceof Video && M.key((Video) o).equals(M.key(v)) && r == null) r = x;
        if (r != null) for (Object o : r.cards.items) if (o instanceof Video && M.isLive((Video) o)) l.add((Video) o);
        if (l.isEmpty()) l.add(v);
        live.open(l, v);
        menus(false);
        subs.setVisibility(VISIBLE);
        preview.play(v);
        return true;
    }

    private void menus(boolean on) {
        View[] all = {hero[0], hero[1], grid, rail, top};
        for (View v : all) {
            v.animate().cancel();
            boolean see = on && v != hero[turn ^ 1];
            v.animate().alpha(see ? 1 : 0).translationY(on ? 0 : v == grid ? U.px(120) : v == rail ? 0 : U.px(-40)).setDuration(on ? 320 : 380).setInterpolator(U.EASE).start();
        }
        back.clear(!on);
    }

    @Override public void find() { host.search(); }
    @Override public void zap(Video v) {
        revealed = null;
        back.show(Art.frame(M.key(v)));
        back.reveal(false);
        preview.play(v);
    }

    @Override public void back() {
        Video v = live.current();
        live.close();
        subs.setVisibility(GONE);
        // the cards stand where the channel is that was watched last
        for (int i = 0; i < rows.list.size(); i++) {
            Rows.R r = rows.list.get(i);
            for (int j = 0; j < r.cards.items.size(); j++) if (r.cards.items.get(j) instanceof Video && M.key((Video) r.cards.items.get(j)).equals(M.key(v))) {
                r.pos = j;
                grid.setSelectedPosition(i);
                View l = grid.getLayoutManager().findViewByPosition(i);
                if (l instanceof Rows.Line) ((Rows.Line) l).grid.setSelectedPosition(j);
                i = rows.list.size();
                break;
            }
        }
        preview.unplay();
        grid.requestFocus();
        menus(true);
    }

    @Override protected void onSizeChanged(int w, int h, int x, int y) { super.onSizeChanged(w, h, x, y); post(this::fit); }

    @Override protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (live == null) return;
        if (v != VISIBLE) { if (!asleep) { asleep = watching(); left = asleep ? preview.place() : null; } preview.halt(); revealed = null; back.reveal(false); }
        else if (asleep) { asleep = false; if (watching()) { back.show(Art.frame(M.key(live.current()))); preview.play(live.current(), left); } left = null; }
    }
    private boolean asleep;
    private Preview.Place left;

    @Override public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        // screen transitions of the app take the focus away; bring it back where it was
        if (on) { focusBack(); postDelayed(this::focusBack, 500); }
        if (on && Hooks.fresh && host.type == Host.LIST) { Hooks.fresh = false; again(); return; }
        if (on && !watching()) { if (host.type == Host.HOME && host.changed()) { a.recreate(); return; } if (rows.list.size() > 0) later(); }
        if (host.type != Host.HOME) return;
        if (watching()) return;
        if (on) { preview.start(); if (now != null) picture(now); } else preview.pause();
    }
    private void focusBack() {
        if (ended || hasFocus()) return;
        if (watching()) { live.requestFocus(); return; }
        if (rail.open) rail.requestFocus(); else if (keys != null && rows.list.isEmpty()) keys.requestFocus(); else grid.requestFocus();
    }

    /** A Home that was built anew can come into a window that already has the focus; then nobody tells it to start the pictures. */
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(() -> { if (!ended && hasWindowFocus() && host.type == Host.HOME && !watching() && getWindowVisibility() == VISIBLE) { preview.start(); if (now != null) picture(now); } }, 700);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        end();
        for (ObjectAdapter x : watched) try { x.unregisterObserver(watch); } catch (Throwable ignored) { }
    }

    // ---- keys -------------------------------------------------------------

    @Override public View focusSearch(View v, int dir) {
        View n = FocusFinder.getInstance().findNextFocus(this, v, dir);
        if (keys != null && n == null) return null;
        return n;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (watching()) return live.key(e);
        preview.touched();
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        pressed |= down;
        View v = findFocus();
        if (k == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) goBack();
            return true;
        }
        if (keys != null && keys.hasFocus()) {
            if (k == KeyEvent.KEYCODE_DPAD_DOWN && keys.last() && rows.list.isEmpty()) return true;
            if (super.dispatchKeyEvent(e)) return true;
            return false;
        }
        if (v instanceof Card) {
            Card c = (Card) v;
            boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
            if (ok) {
                if (down && e.getRepeatCount() == 0) longDone = false;
                else if (down && !longDone && (e.isLongPress() || e.getRepeatCount() > 8)) { longDone = true; longClick(c, line(c)); }
                else if (!down && !longDone && !e.isCanceled()) c.performClick();
                if (!down) longDone = true;
                return true;
            }
            if (k == KeyEvent.KEYCODE_MENU) { if (!down) longClick(c, line(c)); return true; }
            if (k == KeyEvent.KEYCODE_SEARCH && host.canSearch()) { if (!down) host.search(); return true; }
            if (keys != null && k == KeyEvent.KEYCODE_DPAD_UP && grid.getSelectedPosition() <= 0) { if (down) keys.requestFocus(); return true; }
            int start = U.rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
            Rows.R r = line(c);
            if (k == start && r != null && r.pos <= 0) {
                if (down && e.getRepeatCount() == 0 && rail.getVisibility() == VISIBLE) openRail(true);
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    void goBack() {
        if (rail.open) { if (host.type == Host.HOME) host.leave(); else host.leave(); return; }
        if (keys != null) { if (grid.hasFocus()) keys.requestFocus(); else a.finish(); return; }
        if (host.type == Host.HOME && !rows.list.isEmpty()) openRail(true);
        else host.leave();
    }

    private void openRail(boolean on) {
        if (rail.open == on) return;
        rail.open(on);
        final float from = shift, to = on ? (U.rtl ? -1 : 1) * U.px(190) : 0;
        ValueAnimator an = ValueAnimator.ofFloat(0, 1);
        an.setDuration(280);
        an.setInterpolator(U.EASE);
        an.addUpdateListener(x -> {
            shift = from + (to - from) * (float) x.getAnimatedValue();
            grid.setTranslationX(shift);
            hero[0].setTranslationX(shift);
            hero[1].setTranslationX(shift);
        });
        an.start();
        grid.animate().alpha(on ? .45f : 1).setDuration(260).start();
        if (!on) grid.requestFocus();
    }

    @Override public void railTo(int i) {
        if (i < 0 || i >= rows.list.size()) return;
        grid.setSelectedPositionSmooth(i);
        Rows.R r = rows.list.get(i);
        M m = r.cards.model(Math.min(r.pos, r.cards.items.size() - 1));
        if (m != null) show(m, r);
    }
    @Override public void railPick(int i) {
        if (i < 0) { host.search(); return; }
        if (i < rows.list.size() && grid.getSelectedPosition() != i) grid.setSelectedPosition(i);
        openRail(false);
    }
    @Override public void railBack() { goBack(); }

    @Override public void click(Card c, Rows.R r) {
        if (c.m != null) { if (host.type == Host.LIST && c.m.kind == M.WIDE) c.m.show = host.title(); Cover.remember(c.m.kind == M.RADIO ? null : back.now(), c.m); }
        if (r != null && c.m != null) host.click(this, c, r); if (!watching()) preview.resumeSoon(this); }
    @Override public void longClick(Card c, Rows.R r) { if (c.m != null) Cover.remember(back.now(), c.m); if (r != null && c.m != null) host.longClick(this, c, r); }

    /** Rows above the chosen one fade out under the title area. */
    private void fade() {
        float set = 0;
        for (int i = 0; i < grid.getChildCount(); i++) {
            View v = grid.getChildAt(i);
            float t = v.getTop(), on = 1 - Math.min(1, Math.abs(t) / U.px(200));
            v.setAlpha(t >= 0 ? 1 : Math.max(0, 1 + t / U.px(160)));
            if (v instanceof Rows.Line && Math.abs(((Rows.Line) v).on - on) > .01f) { ((Rows.Line) v).on = on; v.invalidate(); }
            int n = version == null ? -1 : grid.getChildAdapterPosition(v);
            if (n >= 0 && n < rows.list.size() && rows.list.get(n).kind == M.SET) set = on;
        }
        if (version != null && version.getAlpha() != set) version.setAlpha(set);
    }

    private Version version;
    /** Which version this is: in the corner under the clock, as long as the settings are the chosen row. */
    private final class Version extends View {
        private final TextPaint p = U.paint(24, 1, U.DIM);
        private final String s = Update.label(a);
        Version() { super(a); }
        @Override public boolean hasOverlappingRendering() { return false; }
        @Override protected void onDraw(Canvas c) { c.drawText(s, U.rtl ? U.px(96) : getWidth() - U.px(96) - p.measureText(s), getHeight() - U.px(60), p); }
    }

    void busy(boolean on) {
        top.busy = on;
        top.invalidate();
        // finished without anything to show: say so instead of "loading" for half a minute
        if (!on && host.type == Host.LIST) { removeCallbacks(slow); postDelayed(slow, 2500); }
    }

    /** Clock and loading sign. */
    private final class Top extends View {
        boolean busy;
        private final TextPaint p = U.paint(27, 1, U.INK);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        Top() {
            super(a);
            busy = host.type == Host.LIST;
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeWidth(U.px(5));
            q.setStrokeCap(Paint.Cap.ROUND);
            q.setColor(U.ACC);
        }
        @Override protected void onDraw(Canvas c) {
            String s = Clock.now();
            float w = p.measureText(s), x = U.rtl ? U.px(96) : getWidth() - U.px(96) - w;
            c.drawText(s, x, U.px(80), p);
            if (busy) {
                float z = U.px(30), l = U.rtl ? x + w + U.px(28) : x - z - U.px(28);
                r.set(l, U.px(56), l + z, U.px(56) + z);
                c.drawArc(r, SystemClock.uptimeMillis() / 3 % 360, 250, false, q);
                postInvalidateOnAnimation();
            } else postInvalidateDelayed(60000 - System.currentTimeMillis() % 60000);
        }
    }
}
