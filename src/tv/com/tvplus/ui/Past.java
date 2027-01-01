// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.os.*;
import android.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.Classes.Dtos.EpgItemDto;
import com.example.idan.box.Tasks.IsrVOD.*;
import com.example.idan.box.Utils;
import com.example.idan.box.model.*;
import com.example.idan.box.tv.app.BrowseSupportFragment;
import com.example.idan.box.tv.widget.*;
import com.example.idan.box.ui.*;
import com.tvplus.gen.R;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The whole schedule of a channel: what the station's timeline still holds, what comes, and the programmes of the last days. Those that
 * are no longer on the timeline are looked up in the channel's archive. Only what is surely the same episode can be chosen; the rest
 * says that it is not there.
 */
final class Past {
    private Past() { }

    /** One line of the schedule. */
    static final class E {
        String title, sub, day;
        long from;
        /** On the screen now; still on the timeline; in the archive; not decided yet; nowhere any more. */
        boolean on, can, vod, wait, gone;
        private Hit hit;
    }

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final long HOUR = 3600_000L;
    private static final java.util.concurrent.ExecutorService WORK = java.util.concurrent.Executors.newFixedThreadPool(2, r -> new Thread(() -> { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run(); }, "past"));

    // ---- the archives ------------------------------------------------------

    /** The archives of Home, by number. */
    private static final Map<Long, VodGridItem> ROOTS = new ConcurrentHashMap<>();
    private static WeakReference<BrowseSupportFragment> home = new WeakReference<>(null);
    static void roots(Fragment f, List<Object> l) {
        if (!(f instanceof MainFragment)) return;
        home = new WeakReference<>((BrowseSupportFragment) f);
        for (Object o : l) if (o instanceof VodGridItem) ROOTS.put(((VodGridItem) o).id, (VodGridItem) o);
    }

    private static final class Show { final Match.Show name; final VodGridItem v; Show(VodGridItem x) { v = x; name = new Match.Show(M.clean(x.title)); } }
    private static final class Archive { List<Show> l = Collections.emptyList(); long when; boolean busy; }
    private static final Map<Long, Archive> ARCHIVES = new ConcurrentHashMap<>();

    /** Which archives may hold the programmes of a channel. */
    private static long[] archives(String k) {
        long[] a;
        switch (k) {
            case "kan": a = new long[]{11, 23}; break;
            case "kaneducational": a = new long[]{23, 11}; break;
            case "keshet": a = new long[]{12}; break;
            case "music24": a = new long[]{24, 12}; break;
            case "reshet": case "bigbrother": case "realitychannelreshet": a = new long[]{13}; break;
            case "rw16": a = new long[]{9010}; break;
            default: return new long[0];
        }
        int n = 0;
        for (long i : a) if (ROOTS.containsKey(i)) a[n++] = i;
        return Arrays.copyOf(a, n);
    }

    private static List<VodGridItem> flat(List<ListRow> rows) {
        List<VodGridItem> l = new ArrayList<>();
        if (rows != null) for (ListRow r : rows) for (int i = 0; r.getAdapter() != null && i < r.getAdapter().size(); i++) if (r.getAdapter().get(i) instanceof VodGridItem) l.add((VodGridItem) r.getAdapter().get(i));
        return l;
    }

    // The original's own loaders do the work. They are run by hand here, off the main thread, and show nothing by themselves.
    private static final class Mako extends Channel12VodJsonAsyncTask {
        Mako(BrowseSupportFragment f) { super(f, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
        @Override protected void onProgressUpdate(Pair<ListRow, Integer>... p) { }
    }
    private static final class MakoShow extends Channel12VodEpisodesJsonAsyncTask {
        MakoShow(BrowseSupportFragment f) { super(f, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
        @Override protected void onProgressUpdate(ListRow... p) { }
    }
    private static final class Reshet extends Channel13VodAsyncTask {
        Reshet(int what) { super(U.app, what, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
    }
    private static final class Ch16 extends Channel16ImmergoVodAsyncTask {
        Ch16(boolean show) { super(U.app, show, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
    }
    private static final class Kan extends Channel11VodEpisodesAsyncTask {
        Kan(BrowseSupportFragment f) { super(f, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
    }
    private static final class Kids extends Channel23VodEpisodesAsyncTask {
        Kids(BrowseSupportFragment f) { super(f, x -> { }); }
        List<ListRow> load(VodGridItem v) { return doInBackground(v); }
    }

    private static List<VodGridItem> shows(BrowseSupportFragment f, VodGridItem root) {
        long id = root.id;
        // a copy: the loaders hang what they find under the item, and the page of the archive would show it twice
        VodGridItem v = copy(root);
        if (id == 12 || id == 24) return flat(new Mako(f).load(v));
        if (id == 13) return flat(new Reshet(0).load(v));
        if (id == 9010) return flat(new Ch16(false).load(v));
        List<VodGridItem> l = new ArrayList<>();
        if (v.vodSubCatItems != null) for (VodGridItem c : v.vodSubCatItems) {
            if (c.packageId == null || !c.packageId.matches("\\d+")) continue;
            try { for (KanMobileApi.Program p : KanMobileApi.fetchPrograms(c.packageId, c.videoUrl)) l.add(KanVodRowAdapter.toProgramItem(id, p.title, p.description, p.imageUrl, p.pageUrl, String.valueOf(id))); } catch (Exception e) { Hooks.log(e); }
        }
        return l;
    }
    private static VodGridItem copy(VodGridItem v) {
        Parcel p = Parcel.obtain();
        try { v.writeToParcel(p, 0); p.setDataPosition(0); return VodGridItem.CREATOR.createFromParcel(p); } finally { p.recycle(); }
    }
    private static List<ListRow> episodes(BrowseSupportFragment f, VodGridItem show) {
        VodGridItem v = copy(show);
        return v.id == 12 || v.id == 24 ? new MakoShow(f).load(v) : v.id == 13 ? new Reshet(1).load(v) : v.id == 11 ? new Kan(f).load(v) : v.id == 23 ? new Kids(f).load(v) : new Ch16(true).load(v);
    }

    /** The shows of an archive: asked for once, kept for half a day. Null while they are on their way. */
    private static List<Show> archive(long id) {
        Archive a = ARCHIVES.computeIfAbsent(id, x -> new Archive());
        long now = SystemClock.elapsedRealtime();
        synchronized (a) {
            boolean old = a.when == 0 || now - a.when > (a.l.isEmpty() ? 60_000 : 12 * HOUR);
            if (!old) return a.l;
            BrowseSupportFragment f = home.get();
            if (!a.busy && f != null && f.getActivity() != null) {
                a.busy = true;
                WORK.execute(() -> {
                    List<Show> l = new ArrayList<>();
                    try { Set<String> seen = new HashSet<>(); for (VodGridItem v : shows(f, ROOTS.get(id))) if (v.title != null && seen.add(v.title + v.videoUrl)) l.add(new Show(v)); } catch (Throwable e) { Hooks.log(e); }
                    Hooks.log("archive " + id + ": " + l.size() + " in " + (SystemClock.elapsedRealtime() - now) + " ms");
                    synchronized (a) { if (!l.isEmpty() || a.l.isEmpty()) a.l = l; a.when = SystemClock.elapsedRealtime(); a.busy = false; }
                    FOUND.clear();
                    H.post(TELL);
                });
            }
            return a.l.isEmpty() ? null : a.l;
        }
    }

    // ---- the last days -----------------------------------------------------

    private static final class Days { List<EpgItemDto> l = Collections.emptyList(); long when; boolean busy; }
    private static final Map<String, Days> DAYS = new ConcurrentHashMap<>();
    private static List<EpgItemDto> days(String k) {
        Days d = DAYS.computeIfAbsent(k, x -> new Days());
        long now = SystemClock.elapsedRealtime();
        synchronized (d) {
            if (!d.busy && (d.when == 0 || now - d.when > (d.l.isEmpty() ? 60_000 : 3 * HOUR))) {
                d.busy = true;
                WORK.execute(() -> {
                    List<EpgItemDto> l = null;
                    File f = new File(U.app.getCacheDir(), "past-" + k + ".json");
                    try {
                        // a file the power went off on is as good as none
                        if (f.exists()) try { l = read(f); put(d, l, false); } catch (Exception e) { l = null; }
                        long age = System.currentTimeMillis() - f.lastModified();
                        if (l == null || age < 0 || age > 3 * HOUR) { Fix.fetch(Fix.data("past/" + k + ".json"), f); l = read(f); }
                    } catch (Throwable e) { Hooks.log("past " + k + ": " + e); }
                    put(d, l, true);
                });
            }
            return d.l;
        }
    }
    private static void put(Days d, List<EpgItemDto> l, boolean last) {
        synchronized (d) { if (l != null && !l.isEmpty()) d.l = l; if (last) { d.when = SystemClock.elapsedRealtime(); d.busy = false; } }
        H.post(TELL);
    }
    private static List<EpgItemDto> read(File f) throws Exception {
        List<EpgItemDto> l = new ArrayList<>();
        try (Reader r = new InputStreamReader(new BufferedInputStream(new FileInputStream(f)), "UTF-8")) {
            for (com.google.gson.JsonElement x : com.google.gson.JsonParser.parseReader(r).getAsJsonArray()) {
                com.google.gson.JsonArray a = x.getAsJsonArray();
                EpgItemDto e = new EpgItemDto();
                e.start = a.get(0).getAsLong(); e.end = a.get(1).getAsLong(); e.name = a.get(2).getAsString(); e.description = a.get(3).getAsString();
                l.add(e);
            }
        } catch (Exception e) { f.delete(); throw e; }
        return l;
    }

    // ---- putting it together ----------------------------------------------

    /** A show that may be the one, and how well its name fits. */
    private static final class Maybe { final VodGridItem v; final int fit; Maybe(VodGridItem x, int f) { v = x; fit = f; } }
    /** The episode of a broadcast, or that there is none, and when it is worth another look. */
    private static final class Hit {
        final VodGridItem ep; final String show; final long again;
        Hit(VodGridItem e, String s) { ep = e; show = s; again = Long.MAX_VALUE; }
        Hit(long wait) { ep = null; show = null; again = wait == 0 ? Long.MAX_VALUE : SystemClock.elapsedRealtime() + wait; }
    }
    /** One broadcast that is over. */
    private static final class Run {
        final String key, title; final long from, to; final Match.Cast cast; Hit hit; Match.On on;
        /** Its shows in the order they fit, and what each of them had: a worse one only counts when the better ones have nothing. */
        final List<String> ask = new ArrayList<>(); final Map<String, Hit> got = new HashMap<>();
        Run(String k, String t, String d, long a, long b) { title = t; from = a; to = b; key = k + a + t; cast = new Match.Cast(air(t), d, a, b); }
        synchronized void answer(String id, Hit h) {
            got.put(id, h);
            long again = Long.MAX_VALUE;
            for (String s : ask) {
                Hit g = got.get(s);
                if (hit != null || g == null) return;
                if (g.ep != null) { hit = g; HITS.put(key, g); return; }
                again = Math.min(again, g.again);
            }
            HITS.put(key, again == Long.MAX_VALUE ? new Hit(0) : new Hit(Math.max(1, again - SystemClock.elapsedRealtime())));
        }
    }

    /** Programme and its shows in the archive, best first. Looked up off the main thread, a whole channel at a time. */
    private static final Map<String, List<Maybe>> FOUND = new ConcurrentHashMap<>();
    private static final Map<String, Match.Air> AIRS = new ConcurrentHashMap<>();
    private static final Map<String, Hit> HITS = new ConcurrentHashMap<>();
    private static final Set<String> SEARCHING = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static Match.Air air(String n) { return AIRS.computeIfAbsent(n, Match.Air::new); }

    private static void search(String k, Set<String> names, List<List<Show>> in) {
        if (names.isEmpty() || !SEARCHING.add(k)) return;
        WORK.execute(() -> {
            try {
                long t = SystemClock.elapsedRealtime();
                for (String n : names) {
                    Match.Air a = air(n);
                    TreeMap<Integer, List<Maybe>> best = new TreeMap<>(Collections.reverseOrder());
                    for (int i = 0; i < in.size(); i++) for (Show s : in.get(i)) { int p = Match.show(a, s.name); if (p > 0) best.computeIfAbsent(p * 2 - i, x -> new ArrayList<>()).add(new Maybe(s.v, p)); }
                    List<Maybe> l = new ArrayList<>();
                    // names that only resemble it count when there is no show of that very name
                    for (List<Maybe> x : best.values()) for (Maybe v : x) if (l.size() < 3 && (v.fit > Match.LOOSE || l.isEmpty() || l.get(0).fit <= Match.LOOSE)) l.add(v);
                    FOUND.put(k + n, l);
                }
                Hooks.log("past " + k + ": " + names.size() + " names in " + (SystemClock.elapsedRealtime() - t) + " ms");
            } catch (Throwable e) { Hooks.log(e); } finally { SEARCHING.remove(k); }
            H.post(TELL);
        });
    }

    /** The channel whose schedule is open. */
    private static volatile String asked = "";
    private static final java.util.concurrent.ExecutorService LOOK = java.util.concurrent.Executors.newFixedThreadPool(3, r -> new Thread(() -> { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run(); }, "past-look"));

    /** Goes through the shows of the broadcasts that are not decided yet, the latest first, and finds the very episodes. */
    private static void look(String k, List<Run> open, List<Run> all) {
        BrowseSupportFragment f = home.get();
        if (open.isEmpty() || f == null || f.getActivity() == null || !Fix.online() || !SEARCHING.add(k)) return;
        LOOK.execute(() -> {
            LinkedHashMap<String, List<Run>> of = new LinkedHashMap<>();
            Map<String, Maybe> shows = new HashMap<>();
            try {
                Map<String, List<Match.Cast>> same = new HashMap<>();
                for (Run r : all) same.computeIfAbsent(air(r.title).base, x -> new ArrayList<>()).add(r.cast);
                for (int i = open.size() - 1; i >= 0; i--) {
                    Run r = open.get(i);
                    r.on = Match.on(r.cast, same.get(air(r.title).base), TimeZone.getDefault().getOffset(r.from * 1000) / 1000);
                    for (Maybe m : FOUND.get(k + r.title)) {
                        String id = m.v.id + m.v.videoUrl;
                        r.ask.add(id);
                        shows.put(id, m);
                        of.computeIfAbsent(id, x -> new ArrayList<>()).add(r);
                    }
                }
            } catch (Throwable e) { Hooks.log(e); }
            Iterator<Map.Entry<String, List<Run>>> todo = of.entrySet().iterator();
            java.util.concurrent.atomic.AtomicInteger at = new java.util.concurrent.atomic.AtomicInteger(3);
            long t = SystemClock.elapsedRealtime();
            Runnable one = () -> {
                try {
                    while (k.equals(asked)) {
                        Map.Entry<String, List<Run>> x;
                        synchronized (todo) { if (!todo.hasNext()) break; x = todo.next(); }
                        boolean need = false;
                        for (Run r : x.getValue()) need |= r.hit == null;
                        if (!need) continue;
                        try { decide(f, shows.get(x.getKey()), x.getKey(), x.getValue(), k); }
                        catch (Throwable e) { Hooks.log("past " + x.getKey() + ": " + e); for (Run r : x.getValue()) r.answer(x.getKey(), new Hit(120_000)); }
                        H.removeCallbacks(TELL);
                        H.postDelayed(TELL, 250);
                    }
                } finally {
                    if (at.decrementAndGet() == 0) { SEARCHING.remove(k); Hooks.log("past " + k + ": " + of.size() + " shows in " + (SystemClock.elapsedRealtime() - t) + " ms"); H.post(TELL); }
                }
            };
            LOOK.execute(one);
            LOOK.execute(one);
            one.run();
        });
    }
    private static void decide(BrowseSupportFragment f, Maybe show, String id, List<Run> runs, String k) {
        List<Match.Ep> l = new ArrayList<>();
        List<VodGridItem> all = new ArrayList<>();
        for (ListRow r : episodes(f, show.v)) for (VodGridItem v : flat(Collections.singletonList(r))) {
            WatchItem w = v.watchItem == null || v.watchItem.isEmpty() ? null : v.watchItem.get(0);
            l.add(new Match.Ep(show.v.title, v.title, v.description + " " + v.studio, r.getHeaderItem() == null ? "" : r.getHeaderItem().getName(), w == null ? "" : String.valueOf(w.season), w == null ? "" : String.valueOf(w.episode), since(v)));
            all.add(v);
        }
        if (all.isEmpty()) throw new IllegalStateException("no episodes");
        for (Run r : runs) {
            int i = Match.episode(air(r.title), r.on, show.fit, l);
            if (i >= 0) { r.answer(id, new Hit(all.get(i), Match.undated(M.clean(show.v.title)))); Hooks.log("past " + k + ": " + r.title + " = " + show.v.title + " / " + all.get(i).title + " / " + (all.get(i).studio + "").replace('\n', ' ')); }
            else r.answer(id, new Hit(System.currentTimeMillis() / 1000 - r.to < 24 * 3600 ? HOUR : 0));   // what has only just been on may still come in
        }
    }

    /** Gets everything ready before someone opens the schedule. */
    static void warm(Video v) { warming = v; try { lines(v, null, null); } catch (Throwable e) { Hooks.log(e); } }
    private static Video warming;
    /** Whoever shows a schedule now, no matter who asked for what has arrived. */
    private static WeakReference<Runnable> seen = new WeakReference<>(null);
    private static final Runnable TELL = () -> { if (warming != null) warm(warming); Runnable r = seen.get(); if (r != null) r.run(); };

    /**
     * @param s the timeline of the station, or null
     * @param then is called whenever more is known; whoever asks keeps hold of it
     */
    static List<E> lines(Video v, long[] s, Runnable then) {
        if (then != null) seen = new WeakReference<>(then);
        String k = v.epgId == null ? "" : Fix.want(v.epgId);
        long[] in = archives(k);
        if (then != null) asked = k;
        List<EpgItemDto> all = new ArrayList<>(Fix.guide(v));
        boolean far = in.length > 0;
        if (far) {
            long first = Long.MAX_VALUE;
            for (EpgItemDto x : all) first = Math.min(first, Math.min(x.start, x.end));
            List<EpgItemDto> old = new ArrayList<>();
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DATE, -6);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            for (EpgItemDto x : days(k)) if (x.start < first && x.start >= c.getTimeInMillis() / 1000) old.add(x);
            // the last one before today's list may reach into it
            all.addAll(0, old);
        }
        List<List<Show>> shows = new ArrayList<>();
        boolean loading = false;
        for (long i : in) { List<Show> l = archive(i); if (l == null) loading = true; else shows.add(l); }

        List<E> out = new ArrayList<>();
        Set<String> open = new LinkedHashSet<>();
        List<Run> runs = new ArrayList<>(), undecided = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000, here = s == null || s[1] - s[2] < 15000 ? now : s[2] / 1000;
        java.text.SimpleDateFormat d = new java.text.SimpleDateFormat("EEEE", U.he ? new Locale("iw") : Locale.ENGLISH);
        String today = d.format(new Date()), yesterday = d.format(new Date(System.currentTimeMillis() - 24 * HOUR));
        int next = 0;
        for (EpgItemDto x : all) {
            long a = Math.min(x.start, x.end), b = Math.max(x.start, x.end);
            if (a == b || x.name == null || !far && b <= now && (s == null || b < s[0] / 1000 - 6 * 3600)) continue;
            if (a > now && next++ > 80) break;
            E e = new E();
            e.title = M.clean(x.name);
            e.from = a;
            Run run = new Run(k, e.title, x.description, a, b);
            if (far) runs.add(run);
            // what already ran can be watched as far as the station still keeps it
            e.can = s != null && a < now && b > s[0] / 1000 + 60;
            e.on = a <= here && here < b;
            boolean cut = e.can && a < s[0] / 1000;
            if (b <= now && !e.can) {
                List<Maybe> l = FOUND.get(k + e.title);
                if (l == null && far) { if (!shows.isEmpty()) open.add(e.title); e.wait = loading || !shows.isEmpty(); }
                else if (l != null && !l.isEmpty()) {
                    Hit hit = HITS.get(run.key);
                    if (hit != null && SystemClock.elapsedRealtime() > hit.again) { HITS.remove(run.key); hit = null; }
                    if (hit == null) { undecided.add(run); e.wait = true; }
                    else if (hit.ep != null) { e.vod = true; e.hit = hit; }
                }
                e.gone = !e.wait && !e.vod;
            }
            String day = d.format(new Date(a * 1000));
            e.day = day.equals(today) ? U.t("Today", "היום") : day.equals(yesterday) && a < now ? U.t("Yesterday", "אתמול") : day;
            e.sub = (day.equals(today) ? "" : e.day + "  ") + U.span(Clock.raw(a * 1000), Clock.raw(b * 1000)) + (cut ? U.t("  ·  from ", "  ·  זמין מ-") + Clock.at(s[0]) : e.vod ? "  ·  VOD" + (Match.AID.matcher(e.hit.show + e.hit.ep.title).find() ? U.t("  ·  accessible version", "  ·  גרסה מונגשת") : "") : "");
            out.add(e);
        }
        if (!loading) { if (!open.isEmpty()) search(k, open, shows); else if (then != null || k.equals(asked)) look(k, undecided, runs); }
        return out;
    }

    // ---- playing ----------------------------------------------------------

    private static boolean busy;

    /** Starts a programme from the archive. */
    static void play(FragmentActivity a, Video ch, E e) {
        if (busy || e.hit == null || a.isFinishing()) return;
        if (!Fix.online()) { Hooks.toast(a, Fix.offline(), 0).show(); return; }
        busy = true;
        H.postDelayed(FREE, 1500);
        try {
            // the player takes its title from what was chosen last
            M m = M.of(e.hit.ep, M.WIDE);
            m.show = e.hit.show;
            Cover.remember(null, m);
            Utils.playVodEpItem(a, null, R.id.main_frame, e.hit.ep);
        } catch (Throwable x) { Hooks.log(x); }
    }
    private static final Runnable FREE = new Runnable() { @Override public void run() { H.removeCallbacks(this); busy = false; } };

    /** When an episode was put into the archive, in seconds: the numbers of two of them tell. */
    private static long since(VodGridItem v) {
        try { if (v.id == 13) return v.sortOrder; if (v.packageId != null && v.packageId.matches("[0-9a-f]{24}")) return Long.parseLong(v.packageId.substring(0, 8), 16); } catch (Exception e) { }
        return 0;
    }
}
