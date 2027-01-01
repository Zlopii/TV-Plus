// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.tv.app.BrowseSupportFragment;
import com.example.idan.box.tv.app.DetailsSupportFragment;
import com.example.idan.box.tv.app.TvpApp;
import com.example.idan.box.tv.app.SearchSupportFragment;
import com.example.idan.box.tv.widget.*;
import com.tvplus.gen.R;
import com.example.idan.box.Utils;
import com.example.idan.box.model.*;
import com.example.idan.box.presenter.VodCardPresenter;
import com.example.idan.box.ui.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;

/** Connects one original screen (its data and its click code) to the new layout. */
final class Host {
    static final int HOME = 0, LIST = 1, DETAILS = 2, SEARCH = 3;
    final Fragment f;
    final FragmentActivity a;
    final int type;
    private final Map<Long, List<Object>> popular = new HashMap<>();
    Runnable refresh;
    private final Set<Object> asked = new HashSet<>();
    private final android.os.Handler s0 = new android.os.Handler(android.os.Looper.getMainLooper());

    private Host(Fragment f, int type) { this.f = f; a = f.requireActivity(); this.type = type; }

    static Host of(Fragment f) {
        return f instanceof MainFragment ? new Host(f, HOME) : f instanceof DetailsSupportFragment ? new Host(f, DETAILS)
                : f instanceof BrowseSupportFragment ? new Host(f, LIST) : f instanceof SearchSupportFragment ? new Host(f, SEARCH) : null;
    }

    ObjectAdapter rows() {
        if (type == HOME) return ((MainFragment) f).getCategoryRowAdapter();
        if (type == DETAILS) return ((DetailsSupportFragment) f).getAdapter();
        if (type == SEARCH) return TvpApp.searchResults((SearchSupportFragment) f);
        return ((BrowseSupportFragment) f).getAdapter();
    }

    VodGridItem source() {
        Object o = a.getIntent().getParcelableExtra(VideoDetailsActivity.VOD_VIDEO);
        return o instanceof VodGridItem ? (VodGridItem) o : null;
    }

    String title() {
        VodGridItem v = source();
        if (type == HOME || v == null) return "";
        return M.clean(v.title).replace("Moviedb", "").trim();
    }

    private String was = "";
    private String state() {
        android.content.SharedPreferences p = Utils.getDefaultSharedPref(a);
        StringBuilder b = new StringBuilder();
        try { b.append(Utils.isAppShow(a)).append(Clock.half()).append(U.plain()); } catch (Throwable e) { Hooks.log(e); }
        return b.toString();
    }
    /** Programmes that are over give way to the next one; the original looks only now and then. */
    boolean next() {
        boolean any = false;
        ObjectAdapter all = rows();
        if (type != HOME || all == null) return false;
        Fix.guide(a);
        for (int i = 0; i < all.size(); i++) if (all.get(i) instanceof ListRow) for (Object o : list(((ListRow) all.get(i)).getAdapter())) if (o instanceof Video && M.isLive((Video) o)) {
            Video v = (Video) o;
            float done = M.of(v, M.LIVE).progress;
            if (done >= 0 && done < 1) continue;
            String old = v.title;
            try { com.example.idan.box.EPG.EPG_Utils.setEpgToChannel(v); } catch (Throwable e) { Hooks.log(e); }
            any |= !String.valueOf(old).equals(v.title);
        }
        return any;
    }

    private static String tried = "";
    /** Did something change that only a new Home shows? */
    boolean changed() {
        String s = state();
        if (!was.isEmpty() && !s.equals(was)) { was = s; return true; }
        was = s;
        try {
            // favourites that are not in their row yet
            int n = 0, there = 0;
            for (String x : new String[]{"staticFavVodList", "staticFavVideoList"}) { Field f = Utils.class.getDeclaredField(x); f.setAccessible(true); List<?> l = (List<?>) f.get(null); if (l != null) n += l.size(); }
            ObjectAdapter all = rows();
            if (all == null || all.size() == 0) return false;
            for (int i = 0; i < all.size(); i++) if (all.get(i) instanceof ListRow && ((ListRow) all.get(i)).getHeaderItem() != null && is(M.clean(((ListRow) all.get(i)).getHeaderItem().getName()), R.string.FAVORITE_CATEGORY)) there = ((ListRow) all.get(i)).getAdapter().size();
            String k = n + "/" + there;
            if (n == there || k.equals(tried)) return false;
            tried = k;
            return true;
        } catch (Throwable e) { Hooks.log(e); return false; }
    }

    void open() {
        if (type != HOME) return;
        Fix.guide(a);
        java.io.File v = new java.io.File(a.getFilesDir(), "version.txt");
        if (!v.exists()) firstRun(v, 0, new android.os.Handler(android.os.Looper.getMainLooper()));
        for (long id : new long[]{37, 38, 371, 381}) Tmdb.popular(a, id, l -> { popular.put(id, l); if (refresh != null) refresh.run(); });
    }

    /** Radio and the extra channels come from a file that is still on its way at the very first start; load Home again once it is here. */
    private void firstRun(java.io.File v, int n, android.os.Handler h) {
        if (n > 600) return;
        h.postDelayed(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            if (v.length() > 0 && System.currentTimeMillis() - v.lastModified() > 800 && a.hasWindowFocus() && !Hooks.watching(a)) a.recreate();
            else firstRun(v, n + 1, h);
        }, 1000);
    }

    /** Kan's website turns apps away with a browser check. */
    private boolean kan() {
        VodGridItem v = source();
        if (v == null || type == HOME) return false;
        if (kan(v.videoUrl)) return true;
        if (v.vodSubCatItems != null) for (VodGridItem x : v.vodSubCatItems) if (kan(x.videoUrl)) return true;
        return false;
    }
    private static boolean kan(String u) { return u != null && (u.contains("kan.org.il") || u.contains("kankids.org.il")); }

    /** Why a page stayed empty. */
    String silent() {
        return !Fix.online() ? Fix.offline() + U.t(". The page opens by itself as soon as it is back.", ". הדף ייפתח מעצמו ברגע שהחיבור יחזור.") : kan() ? U.t("Kan's website is not letting apps in right now. Try again later. Kan's live channels are not affected.",
                "האתר של כאן לא מאפשר כרגע גישה לאפליקציות. כדאי לנסות שוב מאוחר יותר. השידורים החיים של כאן לא מושפעים.")
                : U.t("This source is not answering right now", "המקור לא מגיב כרגע");
    }

    private static boolean tmdb(long id) { return id == 37 || id == 38 || id == 371 || id == 372 || id == 381 || id == 382; }

    List<Rows.R> build() {
        List<Rows.R> out = new ArrayList<>();
        ObjectAdapter all = rows();
        if (all == null) return out;
        Map<String, Integer> seen = new HashMap<>();
        if (type == HOME) Prefs.HOME.clear();
        for (int i = 0; i < all.size(); i++) {
            Object o = all.get(i);
            if (o instanceof DetailsOverviewRow) {
                ObjectAdapter x = ((DetailsOverviewRow) o).getActionsAdapter();
                List<Object> l = list(x);
                Collections.sort(l, (p, q) -> Long.compare(((Action) p).getId(), ((Action) q).getId()));
                out.add(new Rows.R("actions", "", M.BTN, null, null, x, l));
                continue;
            }
            if (!(o instanceof ListRow)) continue;
            ListRow row = (ListRow) o;
            HeaderItem hi = row.getHeaderItem();
            String name = hi == null || hi.getName() == null ? "" : M.clean(hi.getName());
            Integer n = seen.get(name);
            seen.put(name, n == null ? 1 : n + 1);
            List<Object> l = list(row.getAdapter());
            int kind = M.WIDE;
            String icon = null;
            if (type == HOME) {
                kind = M.SOURCE;
                icon = "list";
                String part = name;   // its name in the settings; the original's name for a section may change with the language
                if (is(name, R.string.CHANNELS_CATEGORY)) { part = "live"; kind = M.LIVE; icon = "tv"; learn(l); }
                else if (is(name, R.string.CHANNELS_EXTRA)) { part = "extra"; kind = M.LIVE; icon = "plus"; learn(l); }
                else if (is(name, R.string.CHANNELS_RADIO_CATEGORY)) { part = "radio"; kind = M.RADIO; icon = "radio"; learn(l); }
                else if (is(name, R.string.CHANNELS_VOD_CATEGORY)) { part = "vod"; icon = "vod"; Past.roots(f, l); }
                else if (is(name, R.string.WATCHING_VOD)) { icon = "clock"; name = U.t("Continue watching", "המשך צפייה"); }
                else if (is(name, R.string.IPTV)) { part = "iptv"; icon = "list"; }
                else if (is(name, R.string.TELEGRAM_MEDIA)) { part = "telegram"; icon = "tg"; }
                else if (is(name, R.string.CHANNELS_MUSIC_CATEGORY)) { part = "music"; icon = "mic"; }
                else if (is(name, R.string.EXTERNAL_APPLICATIONS_CATEGORY)) { part = "apps"; kind = M.APP; icon = "apps"; }
                else if (is(name, R.string.FAVORITE_CATEGORY)) { part = "fav"; kind = M.WIDE; icon = "fav"; }
                else if (is(name, R.string.MOVIES)) { part = "films"; icon = "film"; kind = M.POSTER; add(l, 37); }
                else if (is(name, R.string.TVSHOWS)) { part = "series"; icon = "series"; kind = M.POSTER; add(l, 38); }
                else if (is(name, R.string.KIDS)) { part = "kids"; icon = "kids"; kind = M.POSTER; add(l, 371); add(l, 381); }
                else if (is(name, R.string.SETTINGS_ITEM)) { part = "set"; kind = M.SET; icon = "set"; }
                if (l.isEmpty()) continue;
                // the settings stay, or nobody could bring the rest back; the apps have a switch of the original's
                if (kind != M.SET) {
                    if (kind != M.APP) Prefs.HOME.add(new String[]{part, name, icon});
                    if (Prefs.hidden(part)) continue;
                }
            } else {
                if (type == SEARCH && l.isEmpty()) continue;
                Object first = l.isEmpty() ? null : l.get(0);
                if (first instanceof VodGridItem && tmdb(((VodGridItem) first).id) && ((VodGridItem) first).level <= 1 && !(f instanceof VodEpisodesBrowserGridFragment)) kind = M.POSTER;
                else if (first instanceof VodGridItem && "IPTV".equals(((VodGridItem) first).category)) kind = M.LOGO;
                if (l.isEmpty()) l.add(new Rows.Note(kan() ? silent() : name.contains("לא נמצא") || name.contains("אין ") ? name : U.t("Nothing here", "אין כאן תוכן")));
            }
            if (type == LIST) newest(l);
            out.add(new Rows.R(name + "#" + n, name, kind, icon, row, row.getAdapter(), l));
        }
        if (type == LIST && out.size() > 1) {
            // the newest season first; pages that already do so stay as they are
            int up = 0, down = 0, last = -1;
            for (Rows.R r : out) { int s = season(r.title); if (s < 0) { up = 0; down = 1; break; } if (last >= 0) { if (s > last) up++; else down++; } last = s; }
            if (up > 0 && down == 0) Collections.reverse(out);
        }
        return out;
    }

    private static final java.util.regex.Pattern SEASON = java.util.regex.Pattern.compile("(?:עונה|Season)\\s+(\\d+)");
    private static int season(String s) { java.util.regex.Matcher m = SEASON.matcher(s); return m.find() ? Integer.parseInt(m.group(1)) : -1; }
    /** Cards that are nothing but seasons, oldest first, are turned round. */
    private static void newest(List<Object> l) {
        int last = -1;
        if (l.size() < 2) return;
        for (Object o : l) {
            int s = o instanceof VodGridItem && !"yes".equals(((VodGridItem) o).isPlay) ? season(M.clean(((VodGridItem) o).title)) : -1;
            if (s <= last) return;
            last = s;
        }
        Collections.reverse(l);
    }

    private void add(List<Object> l, long id) { List<Object> x = popular.get(id); if (x != null) l.addAll(x); }

    /** Art for the cards that open a whole library. */
    String art(M m) {
        if (!(m.item instanceof VodGridItem) || m.kind != M.ALL) return null;
        long id = ((VodGridItem) m.item).id;
        List<Object> l = popular.get(id == 372 ? 37 : id == 382 ? 38 : id);
        if (l == null) return null;
        for (int i = id == 372 || id == 382 ? 3 : 0; i < l.size(); i++) { String b = M.of(l.get(i), M.POSTER).backdrop; if (b != null) return b; }
        return null;
    }

    private void learn(List<Object> l) {
        List<Video> v = new ArrayList<>();
        for (Object o : l) if (o instanceof Video) v.add((Video) o);
        M.learn(v);
    }

    private boolean is(String n, int id) { return n.equals(M.clean(a.getString(id))); }

    private static List<Object> list(ObjectAdapter x) {
        List<Object> l = new ArrayList<>();
        if (x != null) for (int i = 0; i < x.size(); i++) { Object o = x.get(i); if (o != null) l.add(o); }
        return l;
    }

    void search() {
        try {
            if (type == HOME) {
                Intent i = new Intent(a, com.example.idan.box.Tasks.Torrentz.TMDB.SearchMoviedbActivity.class);
                i.putExtra("ID", 37L);
                a.startActivity(i);
                return;
            }
            Class<?> c = f.getClass();
            while (c != null) {
                for (Field x : c.getDeclaredFields()) if (View.OnClickListener.class.isAssignableFrom(x.getType())) {
                    x.setAccessible(true);
                    View.OnClickListener l = (View.OnClickListener) x.get(f);
                    if (l != null) { l.onClick(new View(a)); return; }
                }
                c = c.getSuperclass();
            }
        } catch (Throwable e) { Hooks.log(e); }
    }

    /** Live channels go to another player when the settings say so. */
    private boolean outside() {
        android.content.SharedPreferences p = Utils.getDefaultSharedPref(a);
        return p != null && p.getBoolean("use_external_mxplayer", false) && p.getBoolean("use_external_mxplayer_for_live", false);
    }

    boolean canSearch() { return type == HOME || type == LIST; }

    private boolean extra(Object o) { for (List<Object> l : popular.values()) for (Object x : l) if (x == o) return true; return false; }

    private long opened;
    private static long tapped;
    /** Milliseconds since a card was chosen. */
    static long tapped() { return SystemClock.elapsedRealtime() - tapped; }
    void click(Stage s, Card c, Rows.R r) {
        Object o = c.m.item;
        if (o == null || o instanceof Rows.Note) return;
        // the second of two quick presses would open another film over the first
        long tap = SystemClock.elapsedRealtime();
        if (tap - opened < 1500) return;
        if (o instanceof Video && !(type == HOME && M.isLive((Video) o)) || o instanceof VodGridItem) opened = tap;
        tapped = tap;
        Hooks.log("click " + c.m.title);
        if (type == HOME && o instanceof Video && M.isLive((Video) o) && !outside() && s.watch((Video) o)) return;
        Preview.userClick();
        if (o instanceof com.example.idan.box.model.SettingItem && ((com.example.idan.box.model.SettingItem) o).id == 2) { Update.open(a); return; }
        try {
            if (o instanceof Action) {
                for (Class<?> k = f.getClass(); k != null; k = k.getSuperclass()) for (Method m : k.getDeclaredMethods()) {
                    Class<?>[] p = m.getParameterTypes();
                    if (p.length == 1 && p[0] == Action.class && m.getName().contains("lambda")) { m.setAccessible(true); m.invoke(f, o); return; }
                }
                return;
            }
            if (type == HOME && extra(o)) {
                new com.example.idan.box.Tasks.Vod.Telegram.backupAndRestore(Utils.getCureentActivity(), "MainFragment")
                        .AsycRestore(true, i -> Utils.playVodItem(a, R.id.main_frame, (VodGridItem) o));
                return;
            }
            RowPresenter.ViewHolder rh = TvpRow.holder(a, r.row);
            Presenter.ViewHolder ih = original(s, c, r, o);
            // the original expects a browse screen underneath and fails when search was opened from Home
            if (type == SEARCH && o instanceof VodGridItem && f.getClass().getSimpleName().startsWith("SearchMoviedb")) { Utils.playVodItem(a, android.R.id.content, (VodGridItem) o); return; }
            if (type == SEARCH) { TvpApp.searchClick((SearchSupportFragment) f).onItemClicked(ih, o, rh, r.row); return; }
            OnItemViewClickedListener l = type == DETAILS ? detailsClick() : ((BrowseSupportFragment) f).getOnItemViewClickedListener();
            if (l != null) l.onItemClicked(ih, o, rh, r.row);
        } catch (Throwable e) { Hooks.log(e); }
    }

    private OnItemViewClickedListener detailsClick() throws Exception { return TvpApp.detailsClick((DetailsSupportFragment) f); }

    /** The app's own card for an item, placed unseen under the new one, so its menus open in the right place. */
    private Presenter.ViewHolder original(Stage s, Card c, Rows.R r, Object o) {
        try {
            View old = s.findViewWithTag("tvplus-orig");
            if (old != null) s.removeView(old);
            Presenter p = extra(o) || r.src == null ? new VodCardPresenter(1) : r.src.getPresenter(o);
            if (p == null) return null;
            FrameLayout box = new FrameLayout(a);
            box.setTag("tvplus-orig");
            Presenter.ViewHolder h = p.onCreateViewHolder(box);
            p.onBindViewHolder(h, o);
            h.view.setFocusable(false);
            box.addView(h.view, new FrameLayout.LayoutParams(c.getWidth(), Math.min(c.getHeight(), U.px(300))));
            box.setVisibility(View.INVISIBLE);
            box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            int[] at = new int[2], me = new int[2];
            c.getLocationInWindow(at);
            s.getLocationInWindow(me);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(c.getWidth(), Math.min(c.getHeight(), U.px(300)), android.view.Gravity.TOP | android.view.Gravity.LEFT);
            lp.leftMargin = at[0] - me[0];
            lp.topMargin = at[1] - me[1];
            s.addView(box, 0, lp);
            return h;
        } catch (Throwable e) { Hooks.log(e); return null; }
    }

    void longClick(Stage s, Card c, Rows.R r) {
        Object o = c.m.item;
        if (o == null || o instanceof Action || o instanceof Rows.Note) return;
        Presenter.ViewHolder h = original(s, c, r, o);
        if (h != null) h.view.post(() -> { try { h.view.performLongClick(); } catch (Throwable e) { Hooks.log(e); } });
    }

    /** The original loads the next page when the last item gets the focus; here a little earlier. */
    void near(Rows.R r, int pos) {
        if (type != LIST || !(f instanceof VodBrowserGridFragment) || r.row == null) return;
        ObjectAdapter x = r.row.getAdapter();
        int n = x.size();
        if (n == 0 || pos < n - 5) return;
        String k = System.identityHashCode(r.row) + ":" + n;
        if (!Fix.online() || !asked.add(k)) return;
        // nothing came: it may be asked for again
        s0.postDelayed(() -> { if (x.size() == n) asked.remove(k); }, 12000);
        try {
            OnItemViewSelectedListener l = (OnItemViewSelectedListener) TvpApp.selected((BrowseSupportFragment) f);
            if (l != null) l.onItemSelected(null, x.get(n - 1), TvpRow.holder(a, r.row), r.row);
        } catch (Throwable e) { Hooks.log(e); }
    }

    /** BACK on the open side list. */
    void leave() {
        if (type == HOME) {
            try {
                Field x = MainActivity.class.getDeclaredField("doubleBackToExitPressedOnce");
                x.setAccessible(true);
                x.set(a, true);
            } catch (Throwable e) { Hooks.log(e); }
            a.onBackPressed();
        } else a.finish();
    }
}
