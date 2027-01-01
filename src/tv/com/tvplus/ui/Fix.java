// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.tvplus.gen.R;
import com.example.idan.box.Classes.Dtos.EpgItemDto;
import com.example.idan.box.EPG.EPG_Utils;
import com.example.idan.box.SqlLiteHelpers.WatchDBHelper;
import com.example.idan.box.Tasks.Vod.IPTV.myIPTVAsyncRemoveTask;
import com.example.idan.box.Utils;
import com.example.idan.box.model.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.datasource.HttpDataSource;
import java.lang.reflect.Field;
import java.util.*;

/** Repairs of mistakes in the original code; scripts/fixes.py puts the calls in. */
public final class Fix {
    private Fix() { }

    // ---- looking for sources --------------------------------------------------

    /** When this thread's round of questions ends, and when it last got an answer. */
    private static final ThreadLocal<long[]> ROUND = new ThreadLocal<>();
    public static Object answer(java.util.concurrent.Future<?> f) throws Exception {
        long now = SystemClock.elapsedRealtime();
        long[] r = ROUND.get();
        if (r == null || now - r[1] > 500) ROUND.set(r = new long[]{now + 8000, 0});
        try { return f.get(Math.max(1, r[0] - now), java.util.concurrent.TimeUnit.MILLISECONDS); }
        finally { r[1] = SystemClock.elapsedRealtime(); }
    }

    // ---- the programme guide -------------------------------------------------

    private static Object read;
    private static final Map<String, List<EpgItemDto>> GUIDE = new HashMap<>();
    static String plain(String s) { return s.substring(s.indexOf('/') + 1).toLowerCase(Locale.US).replaceAll("[^a-z0-9]|hd", ""); }

    /** The name of a channel in the guide and in the files of the past days. */
    static String want(String channel) { String k = plain(channel); return k.equals("kan11") ? "kan" : k.equals("channel16") ? "rw16" : k; }

    // Channels, guide and sources come from the files that the repository of TV-Plus renews several times a day (scripts/data.py).
    private static String base;
    static synchronized String data(String file) {
        if (base == null) {
            base = "https://raw.githubusercontent.com/Zlopii/TV-Plus/data/";
            try (java.io.Reader r = new java.io.InputStreamReader(Utils.getAppContext().getAssets().open("tvplus/update.json"), "UTF-8")) {
                com.google.gson.JsonElement e = com.google.gson.JsonParser.parseReader(r).getAsJsonObject().get("data");
                if (e != null && !e.getAsString().isEmpty()) base = e.getAsString();
            } catch (Throwable e) { Hooks.log(e); }
        }
        return base + file;
    }
    public static String channels() { return data("channels.json"); }
    public static String sources() { return data("addons.json"); }
    public static String book() { return data("guide.zip"); }

    /** Whole or not at all: a file that breaks off must not take the place of a good one. */
    static void fetch(String at, java.io.File f) throws java.io.IOException {
        java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(at).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(15000);
        h.setRequestProperty("User-Agent", "TV-Plus");
        java.io.File t = new java.io.File(f.getPath() + ".new");
        try {
            if (h.getResponseCode() != 200) throw new java.io.IOException("answer " + h.getResponseCode());
            try (java.io.InputStream i = h.getInputStream(); java.io.FileOutputStream o = new java.io.FileOutputStream(t)) {
                byte[] b = new byte[16384];
                for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
                // really on the disk before it takes the place of the last one: televisions get unplugged
                o.getFD().sync();
            }
            if (t.length() == 0 || !t.renameTo(f)) throw new java.io.IOException("not written");
        } finally { t.delete(); h.disconnect(); }
    }

    private static final String GUIDE_NAME = "tv-guide/";
    /** Names of the guide that an older version wrote down, in the saved channel list and in favourites: same length, other words. */
    static void moved(Context c) {
        try {
            java.io.File f = new java.io.File(c.getFilesDir(), "version.txt");
            android.content.SharedPreferences p = c.getSharedPreferences("tvplus_ui", 0);
            if (p.getInt("data", 0) >= 1) return;
            if (f.length() > 0 && f.length() < 4 << 20) {
                byte[] b = new byte[(int) f.length()];
                try (java.io.DataInputStream i = new java.io.DataInputStream(new java.io.FileInputStream(f))) { i.readFully(b); }
                String s = new String(b, "UTF-8"), n = s.replaceAll("(\"epg\"\\s*:\\s*\")[^\"/]{8}/", "$1" + GUIDE_NAME);
                if (!n.equals(s)) try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(n.getBytes("UTF-8")); }
            }
            p.edit().putInt("data", 1).apply();
        } catch (Throwable e) { Hooks.log(e); }
    }

    /** The day's guide. Kept apart: the original may put an old one, in another form, in its own place for a day after an update. */
    static volatile com.google.gson.JsonObject day;
    private static long tried;
    private static boolean fetching;
    /** The guide of the day is one small file. */
    static synchronized void guide(Context c) {
        long now = SystemClock.elapsedRealtime();
        boolean there = day != null;
        if (there && EPG_Utils.getEpgJson() != day) EPG_Utils.setEpgJson(day);
        if (fetching || tried > 0 && now - tried < (there ? 3 * 3600_000L : 30_000)) return;
        fetching = true;
        tried = now;
        java.io.File f = new java.io.File(c.getCacheDir(), "guide.zip");
        new Thread(() -> {
            try {
                long age = Math.abs(System.currentTimeMillis() - f.lastModified());
                boolean old = age > 3 * 3600_000L;
                if (!there && f.length() > 0 && age < 30 * 3600_000L) try { unpack(f); } catch (Exception e) { Hooks.log("guide: " + e); }
                if (!old && day != null) return;
                java.io.File t = new java.io.File(c.getCacheDir(), "guide.tmp");
                fetch(book(), t);
                unpack(t);
                t.renameTo(f);
            } catch (Throwable e) { Hooks.log(e); } finally { fetching = false; }
        }, "guide").start();
    }
    private static void unpack(java.io.File f) throws Exception {
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)))) {
            if (z.getNextEntry() == null) throw new java.io.IOException("guide: empty");
            day = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(z, "UTF-8")).getAsJsonObject();
            EPG_Utils.setEpgJson(day);
        }
    }

    /** The original gathers the coming days channel by channel, and only while nobody watches. What runs now comes from the file of the day. */
    public static synchronized List<EpgItemDto> guide(List<EpgItemDto> has, String channel) {
        if (channel == null) return has;
        try {
            com.google.gson.JsonObject j = day;
            if (j == null) return has;
            if (j != read) { GUIDE.clear(); read = j; }
            String k = want(channel);
            List<EpgItemDto> l = GUIDE.get(k);
            if (l == null) {
                l = new ArrayList<>();
                for (String s : j.keySet()) if (plain(s).equals(k)) {
                    for (EpgItemDto e : new com.google.gson.Gson().fromJson(j.get(s), EpgItemDto[].class)) if (e != null && e.start > 0 && e.end > e.start) l.add(e);
                    break;
                }
                GUIDE.put(k, l);
            }
            if (l.isEmpty()) return has;
            if (has == null || has.isEmpty()) return new ArrayList<>(l);
            long from = Long.MAX_VALUE;
            for (EpgItemDto e : has) from = Math.min(from, e.start);
            List<EpgItemDto> both = new ArrayList<>();
            for (EpgItemDto e : l) if (e.start < from) both.add(e);
            both.addAll(has);
            return both;
        } catch (Throwable e) { Hooks.log(e); return has; }
    }
    /** The title is about to become the programme's: this is the last moment the channel's own name is there. */
    public static void named(Video v) { if (v != null) try { if (v.epgId != null && v.epgId.indexOf('/') == 8 && !v.epgId.startsWith(GUIDE_NAME)) v.epgId = GUIDE_NAME + v.epgId.substring(9);  M.learn(Collections.singletonList(v)); } catch (Throwable e) { Hooks.log(e); } }

    /** The original's own list for a channel: from a name with a slash to the programmes still to come. */
    private static final java.lang.reflect.Method DAY = day();
    private static java.lang.reflect.Method day() {
        for (java.lang.reflect.Method m : EPG_Utils.class.getDeclaredMethods()) if (m.getName().endsWith("Upcoming") && m.getParameterTypes().length == 1 && m.getParameterTypes()[0] == String.class) { m.setAccessible(true); return m; }
        return null;
    }
    /** Everything known about a channel's day. */
    @SuppressWarnings("unchecked")
    static List<EpgItemDto> guide(Video v) {
        List<EpgItemDto> l = v.epgList;
        try {
            List<EpgItemDto> day = v.epgId != null && v.epgId.indexOf('/') > 0 && DAY != null ? (List<EpgItemDto>) DAY.invoke(null, v.epgId) : null;
            if (day != null && !day.isEmpty()) l = day;
            else if (l == null || l.isEmpty()) { EPG_Utils.setEpgToChannel(v); l = v.epgList; }
        } catch (Throwable e) { Hooks.log(e); }
        return l == null ? Collections.emptyList() : l;
    }

    // ---- copies keep their level ---------------------------------------------

    private static final ThreadLocal<VodGridItem> FROM = new ThreadLocal<>();

    /** A copy of an item is about to be built. */
    public static void from(VodGridItem v) { FROM.set(v); }

    /** The original forgets the level when it copies an item, and a film then looks like the library it came from. */
    public static void level(VodGridItem.VideoBuilder b) {
        VodGridItem v = FROM.get();
        if (v == null) return;
        FROM.remove();
        b.level(v.level);
    }

    // ---- how far something was watched ------------------------------------

    private static Object who;
    private static long at, length;
    /** The question whether to go on is open, or was left with BACK. */
    static boolean asked;
    static Video asking;

    static void seen(Object player, long a, long l) { if (l > 0) { who = player; at = a; length = l; } }

    private static WatchItem old() {
        Video v = asked ? asking : null;
        Object w = v == null || v.watchItem == null || v.watchItem.isEmpty() ? null : v.watchItem.get(0);
        return w instanceof WatchItem && ((WatchItem) w).time > 0 && ((WatchItem) w).duration > 0 ? (WatchItem) w : null;
    }
    /** After a lost connection the player knows no length any more, and the original then took everything for watched to the end. */
    public static long length(ExoPlayer p) {
        WatchItem w = old();
        if (w != null) return w.duration;
        long d = p.getDuration();
        return d > 0 ? d : who == p && length > 0 ? length : 1;
    }
    public static long at(ExoPlayer p) {
        WatchItem w = old();
        if (w != null) return w.time;
        if (asked) return 0;
        return p.getDuration() > 0 ? p.getCurrentPosition() : who == p && length > 0 ? at : 0;
    }

    // ---- errors while playing ---------------------------------------------

    /** True: taken care of. */
    public static boolean error(PlaybackException x0) {
        try { ExoPlaybackException e = (ExoPlaybackException) x0; Deck d = Deck.now; return d != null && d.broke(e); } catch (Throwable x) { Hooks.log(x); return false; }
    }
    static int code(Throwable e) {
        for (; e != null; e = e.getCause()) if (e instanceof HttpDataSource.InvalidResponseCodeException) return ((HttpDataSource.InvalidResponseCodeException) e).responseCode;
        return 0;
    }
    @SuppressWarnings("deprecation")
    static boolean online() {
        try { android.net.NetworkInfo i = ((android.net.ConnectivityManager) U.app.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo(); return i != null && i.isConnected(); }
        catch (Throwable e) { return true; }
    }
    static String offline() { return U.t("No internet connection", "אין חיבור לאינטרנט"); }

    // ---- the network ------------------------------------------------------

    /** The original built everything anew for each request, so each one began with a full handshake. Now they share their connections. */
    private static final okhttp3.ConnectionPool POOL = new okhttp3.ConnectionPool(8, 4, java.util.concurrent.TimeUnit.MINUTES);
    private static javax.net.ssl.SSLSocketFactory sockets;
    private static javax.net.ssl.X509TrustManager trust;
    private static javax.net.ssl.HostnameVerifier names;
    private static final HashMap<String, okhttp3.Dns> DNS = new HashMap<>();
    private static okhttp3.OkHttpClient plain;

    public static synchronized okhttp3.OkHttpClient client(okhttp3.OkHttpClient.Builder b) {
        try {
            b.connectionPool(POOL);
            // connections are only shared between clients with the very same parts
            if (b.getSslSocketFactoryOrNull$okhttp() != null) {
                if (sockets == null) { sockets = b.getSslSocketFactoryOrNull$okhttp(); trust = b.getX509TrustManagerOrNull$okhttp(); names = b.getHostnameVerifier$okhttp(); }
                b.sslSocketFactory(sockets, trust).hostnameVerifier(names);
            }
            if (b.getDns$okhttp() instanceof okhttp3.dnsoverhttps.DnsOverHttps) {
                String k = ((okhttp3.dnsoverhttps.DnsOverHttps) b.getDns$okhttp()).url().host().replace("google.com", "google");
                okhttp3.Dns d = DNS.get(k);
                if (d == null) DNS.put(k, d = new Names(b.getDns$okhttp()));
                b.dns(d);
            }
            b.addInterceptor(Pages.ONE);
            if (TRACE) b.addInterceptor(TIMES);
        } catch (Throwable e) { Hooks.log(e); }
        return b.build();
    }
    public static synchronized okhttp3.OkHttpClient plain() { if (plain == null) plain = client(new okhttp3.OkHttpClient.Builder()); return plain; }

    /** A client with the same parts as the original's, so that its connections are used on. */
    static synchronized okhttp3.OkHttpClient same() {
        okhttp3.OkHttpClient.Builder b = new okhttp3.OkHttpClient.Builder().callTimeout(15, java.util.concurrent.TimeUnit.SECONDS);
        if (sockets != null) b.sslSocketFactory(sockets, trust).hostnameVerifier(names);
        for (okhttp3.Dns d : DNS.values()) b.dns(d);
        return client(b);
    }

    /** The original keeps up to minutes of film in memory; here a limit in bytes holds, and the picture starts as soon as there is a second of it. */
    public static DefaultLoadControl.Builder buffer(DefaultLoadControl.Builder b, int least, int most, int start, int again) {
        least = Math.min(least, 60_000);
        return b.setBufferDurationsMs(least, Math.max(least, Math.min(most, 120_000)), Math.min(start, 1000), Math.min(again, 2500)).setTargetBufferBytes(U.PHONE ? 128 << 20 : 96 << 20).setPrioritizeTimeOverSizeThresholds(false);
    }
    /** What was already seen stays for one jump back. */
    public static DefaultLoadControl.Builder past(DefaultLoadControl.Builder b, int ms, boolean key) { return b.setBackBuffer(Math.min(ms, 11_000), key); }

    /** Addresses that were just looked up over the secure way are kept for some minutes. */
    private static final class Names implements okhttp3.Dns {
        final okhttp3.Dns of;
        final HashMap<String, List<java.net.InetAddress>> known = new HashMap<>();
        final HashMap<String, Long> when = new HashMap<>();
        Names(okhttp3.Dns d) { of = d; }
        @Override public List<java.net.InetAddress> lookup(String n) throws java.net.UnknownHostException {
            synchronized (this) { Long t = when.get(n); if (t != null && SystemClock.elapsedRealtime() - t < 5 * 60_000) return known.get(n); }
            List<java.net.InetAddress> l = of.lookup(n);
            if (!l.isEmpty()) synchronized (this) { known.put(n, l); when.put(n, SystemClock.elapsedRealtime()); }
            return l;
        }
    }

    /** A player that closes while the next film is already on its way (small window) must not take that one's cookies away. */
    private static final java.util.WeakHashMap<Object, Long> BORN = new java.util.WeakHashMap<>();
    static void born(Object f) { BORN.put(f, SystemClock.elapsedRealtime()); }
    public static void clean(Object f) {
        Long b = BORN.get(f);
        if (b != null && Host.tapped() < 30_000 && SystemClock.elapsedRealtime() - Host.tapped() > b) return;
        com.example.idan.box.Classes.WebapiSingleton.clearCookieJar();
        com.example.idan.box.Classes.WebapiSingleton.clearHeaders();
        com.example.idan.box.Classes.WebapiSingleton.clearBasicToken();
    }

    static final boolean TRACE = false;
    private static final okhttp3.Interceptor TIMES = c -> {
        long t = SystemClock.elapsedRealtime();
        okhttp3.Response r = c.proceed(c.request());
        Hooks.log("net " + (SystemClock.elapsedRealtime() - t) + " ms " + r.code() + " " + c.request().method() + " " + c.request().url().host() + c.request().url().encodedPath());
        return r;
    };

    /** Channel 9 waited without an end for a page that no longer exists. */
    private static final ThreadLocal<long[]> NAP = new ThreadLocal<>();
    public static void nap(long ms) {
        long now = SystemClock.elapsedRealtime();
        long[] n = NAP.get();
        if (n == null || now - n[1] > 3000) NAP.set(n = new long[]{now, now});
        if (now - n[0] > 12_000) { NAP.remove(); throw new IllegalStateException("no answer"); }
        n[1] = now + ms;
        SystemClock.sleep(ms);
    }

    /** The original's tasks run one after the other, so one that hangs kept every list in the app waiting. Here the next one starts after four seconds. */
    private static final class Lane implements java.util.concurrent.Executor {
        final java.util.concurrent.Executor pool = new java.util.concurrent.ThreadPoolExecutor(0, 64, 20, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.SynchronousQueue<>(), r -> new Thread(r, "lane"));
        final java.util.ArrayDeque<Runnable> wait = new java.util.ArrayDeque<>();
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable on;
        @Override public synchronized void execute(Runnable r) { wait.add(r); if (on == null) next(); }
        private void next() {
            final Runnable r = on = wait.poll();
            if (r == null) return;
            final Runnable late = () -> done(r);
            h.postDelayed(late, 4000);
            pool.execute(() -> { try { r.run(); } finally { h.removeCallbacks(late); done(r); } });
        }
        private synchronized void done(Runnable r) { if (on == r) next(); }
    }
    static void lanes() {
        try { android.os.AsyncTask.class.getMethod("setDefaultExecutor", java.util.concurrent.Executor.class).invoke(null, new Lane()); } catch (Throwable e) { Hooks.log(e); }
    }

    /** The original waits for one station before it asks for anything else. */
    public static android.os.AsyncTask run(android.os.AsyncTask t, Object[] x) { return t.executeOnExecutor(android.os.AsyncTask.THREAD_POOL_EXECUTOR, x); }

    // ---- lists of channels ------------------------------------------------

    /** All menu entries ended here, so "more info" on a film also deleted a list of that name and loaded the page again. */
    public static void delete(MenuItem i, FragmentActivity a, VodGridItem v) {
        if (i.getItemId() != R.id.delete_item_btn) return;
        show(new AlertDialog.Builder(a).setMessage(U.t("Delete the list \"" + v.title + "\"?", "למחוק את הרשימה \"" + v.title + "\"?"))
                .setPositiveButton(U.t("Delete", "מחיקה"), (d, n) -> { new myIPTVAsyncRemoveTask().removeItem(a, v.title); a.recreate(); })
                .setNegativeButton(U.t("Cancel", "ביטול"), (d, n) -> { }));
    }

    // ---- favourites -------------------------------------------------------

    /** The original looks for an exact copy; one that was watched since then stayed in the list for good. */
    public static void unfav(Object o) {
        try {
            for (String n : new String[]{"staticFavVodList", "staticFavVideoList"}) {
                Field f = Utils.class.getDeclaredField(n);
                f.setAccessible(true);
                List<?> l = (List<?>) f.get(null);
                if (l != null) for (Iterator<?> i = l.iterator(); i.hasNext(); ) {
                    Object x = i.next();
                    if (o instanceof VodGridItem && x instanceof VodGridItem && ((VodGridItem) x).forCompare().equals(((VodGridItem) o).forCompare())
                            || o instanceof Video && x instanceof Video && ((Video) x).forCompare().equals(((Video) o).forCompare())) i.remove();
                }
            }
        } catch (Throwable e) { Hooks.log(e); }
    }

    // ---- windows ----------------------------------------------------------

    static Activity of(Context c) {
        while (!(c instanceof Activity) && c instanceof android.content.ContextWrapper) c = ((android.content.ContextWrapper) c).getBaseContext();
        return c instanceof Activity ? (Activity) c : Utils.getCureentActivity();
    }

    /** The window that waits while the sources for a film are searched: quiet, readable, and BACK stops it like its button. */
    public static void waiting(android.app.Dialog d) {
        try {
            U.init(d.getContext());
            d.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xe60b0d0e));
            List<View> l = new ArrayList<>();
            views(d.getWindow().getDecorView(), l);
            Button no = null;
            for (View v : l) {
                if (v instanceof Button) {
                    Button b = no = (Button) v;
                    android.graphics.drawable.StateListDrawable g = new android.graphics.drawable.StateListDrawable();
                    float r = U.PHONE ? 22 : 30;
                    if (!U.PHONE) g.addState(new int[]{android.R.attr.state_focused}, U.box(U.INK, r, 0, 0));
                    g.addState(new int[]{android.R.attr.state_pressed}, U.box(U.SOFT, r, 0, 0));
                    g.addState(new int[0], U.box(U.HI, r, 0, 0));
                    b.setBackground(g);
                    b.setStateListAnimator(null);
                    b.setTextColor(new android.content.res.ColorStateList(new int[][]{{U.PHONE ? android.R.attr.state_pressed : android.R.attr.state_focused}, {}}, new int[]{U.DARK, U.INK}));
                    b.setTypeface(U.T[2]);
                    b.setTextSize(0, U.px(U.PHONE ? 15 : 26));
                    b.setMinHeight(U.px(U.PHONE ? 44 : 60));
                    b.setPadding(U.px(U.PHONE ? 30 : 44), 0, U.px(U.PHONE ? 30 : 44), 0);
                } else if (v instanceof TextView) {
                    TextView t = (TextView) v;
                    t.setTypeface(U.T[1]);
                    t.setTextColor(U.INK);
                    t.setTextSize(0, U.px(U.PHONE ? 16 : 28));
                    t.setLineSpacing(U.px(U.PHONE ? 5 : 8), 1);
                    t.setPadding(U.px(U.PHONE ? 24 : 80), 0, U.px(U.PHONE ? 24 : 80), 0);
                }
            }
            final Button stop = no;
            if (stop != null) d.setOnKeyListener((x, k, e) -> {
                if (k != KeyEvent.KEYCODE_BACK) return false;
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) stop.performClick();
                return true;
            });
        } catch (Throwable e) { Hooks.log(e); }
    }
    private static void views(View v, List<View> l) { l.add(v); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) views(((ViewGroup) v).getChildAt(i), l); }

    // ---- signing in to Telegram --------------------------------------------

    /** The page whose QR button was pressed. */
    private static java.lang.ref.WeakReference<Activity> qr = new java.lang.ref.WeakReference<>(null);
    public static void qr() { qr = new java.lang.ref.WeakReference<>(Utils.getCureentActivity()); }
    private static boolean leaving;
    private static int again;

    /**
     * Whoever closed the page at the QR code was left in the middle of that way: every later visit showed the code again, and a phone number
     * was refused. If nobody asked for the code on this page, the unfinished attempt is given up and the page begins at its first step.
     */
    public static boolean stale(Activity a, org.drinkless.tdlib.TdApi.AuthorizationState s) {
        try {
            if (leaving) return true;
            if (!(s instanceof org.drinkless.tdlib.TdApi.AuthorizationStateWaitOtherDeviceConfirmation) || qr.get() == a) return false;
            if (again++ > 1) return false;
            leaving = true;
            Hooks.log("telegram: the unfinished QR login is given up");
            com.example.idan.box.Tasks.Vod.Telegram.TGClient.markClientForDiscard();
            com.example.idan.box.Tasks.Vod.Telegram.TGClient.getClient().send(new org.drinkless.tdlib.TdApi.LogOut(), x -> { });
            final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
            final long till = SystemClock.uptimeMillis() + 10000;
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    boolean has = com.example.idan.box.Tasks.Vod.Telegram.TGClient.hasClient();
                    if (has && SystemClock.uptimeMillis() < till) { h.postDelayed(this, 150); return; }
                    Hooks.log("telegram: " + (has ? "still there" : "a new start"));
                    leaving = false;
                    if (!has) again = 0;
                    Activity n = Utils.getCureentActivity();   // perhaps the page was closed and opened again meanwhile
                    if (n instanceof com.example.idan.box.Tasks.Vod.Telegram.TelegramLoginActivity && !n.isFinishing() && !n.isDestroyed()) n.recreate();
                }
            }, 150);
            return true;
        } catch (Throwable e) { Hooks.log(e); leaving = false; return false; }
    }

    private static final String[][] WORDS = {
            {"OK", "אישור"}, {"Ok", "אישור"}, {"Cancel", "ביטול"}, {"Password was set", "הסיסמה נשמרה"}, {"Error !!! please ask you parents.", "הסיסמה הנוכחית לא נכונה"},
            {"Enter iptv name and address :", "שם לבחירתך וכתובת של רשימת ערוצים (M3U)"}, {"name", "שם"}, {"שגיאת טעינה... ", "הסרטון לא זמין כרגע"}, {"https://", "כתובת, למשל https://…"}};
    /** The original shows what its code complains about; a person gets a sentence. */
    static CharSequence plainly(CharSequence s) {
        if (s == null || s.toString().trim().isEmpty() || s.toString().matches("(?is)null|timeout|.*(attempt to |java\\.|exception|unable to resolve|failed to connect|null object|end of input|expected .* but was|unexpected ).*"))
            return online() ? U.t("Something went wrong. Please try again.", "משהו השתבש, כדאי לנסות שוב.") : offline();
        return word(s);
    }
    static CharSequence word(CharSequence s) { if (U.he && s != null) for (String[] w : WORDS) if (w[0].contentEquals(s)) return w[1]; return s; }

    public static AlertDialog show(AlertDialog.Builder b) { AlertDialog d = b.create(); show(d); return d; }

    /** The first press of OK used to go to nothing, some windows did not react to BACK, and some were English in the middle of Hebrew. */
    public static void show(AlertDialog d) {
        d.show();
        try {
            if (U.app == null) U.init(d.getContext());
            View root = d.getWindow().getDecorView();
            root.setLayoutDirection(U.rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            TextView m = d.findViewById(android.R.id.message);
            if (m != null) m.setText(word(m.getText()).toString().replaceAll("\\+\\([0-9() ]+[0-9]", "\u2066$0\u2069"));
            for (int i : new int[]{-1, -2, -3}) { Button x = d.getButton(i); if (x != null) x.setText(word(x.getText())); }
            List<EditText> l = new ArrayList<>();
            fields(root, l);
            for (EditText e : l) e.setHint(word(e.getHint()));
            final Activity a = of(d.getContext());
            final boolean form = a != null && (a.getClass().getSimpleName().equals("IPTVLoginActivity") || a.getClass().getSimpleName().equals("TelegramLoginActivity"));
            // under a form lies nothing but an empty page
            if (form) d.setOnCancelListener(x -> a.finish());
            // the window of the source search has its own way back, see waiting()
            if (!(d instanceof com.example.idan.box.ui.CenteredProgressDialog)) d.setOnKeyListener((x, k, e) -> {
                Button no = d.getButton(-2);
                boolean say = no != null && no.getVisibility() == View.VISIBLE && no.getText().length() > 0;
                if (k != KeyEvent.KEYCODE_BACK || !form && !say) return false;
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) { if (form) d.cancel(); else no.performClick(); }
                return true;
            });
            if (form && !U.PHONE) {
                Hooks.style(d);
                final Button ok = d.getButton(-1);
                Runnable check = () -> { boolean good = true; for (EditText e : l) good &= e.getText().toString().trim().length() > 0; if (ok != null) { ok.setEnabled(good); ok.setAlpha(good ? 1 : .4f); } };
                for (int i = 0; i < l.size(); i++) {
                    EditText e = l.get(i);
                    e.setBackground(U.box(U.HI, 14, 0, 0));
                    e.setTextColor(U.INK);
                    e.setHintTextColor(U.DIM);
                    e.setTextSize(0, U.px(28));
                    e.setPadding(U.px(28), U.px(20), U.px(28), U.px(20));
                    e.setSingleLine(true);
                    e.setImeOptions(i == l.size() - 1 ? 6 : 5);
                    final View then = i < l.size() - 1 ? l.get(i + 1) : ok;
                    next(e, then);
                    if (e.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) { ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) e.getLayoutParams(); p.width = -1; p.setMargins(U.px(48), U.px(8), U.px(48), U.px(8)); e.setLayoutParams(p); }
                    e.addTextChangedListener(new android.text.TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence x, int s, int n, int k) { }
                        @Override public void onTextChanged(CharSequence x, int s, int n, int k) { }
                        @Override public void afterTextChanged(android.text.Editable x) { check.run(); }
                    });
                }
                if (!l.isEmpty()) check.run();
            }
            Runnable f = () -> focus(d, l);
            f.run();
            root.post(f);
        } catch (Throwable e) { Hooks.log(e); }
    }
    /** The "next" key of a keyboard goes to the next field, with the keys of a remote too. */
    static void next(EditText e, View then) {
        e.setOnEditorActionListener((v, id, k) -> {
            if (k != null && k.getAction() != KeyEvent.ACTION_UP) return true;
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) v.getContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (then != null && then.isEnabled()) then.requestFocus();
            if (then instanceof EditText) im.showSoftInput(then, 0); else im.hideSoftInputFromWindow(v.getWindowToken(), 0);
            return true;
        });
    }
    static void focus(AlertDialog d, List<EditText> l) {
        if (!l.isEmpty()) return;
        if (d.getListView() != null) { if (!d.getListView().hasFocus()) d.getListView().requestFocus(); return; }
        for (int i : new int[]{-1, -2, -3}) { Button x = d.getButton(i); if (x != null && x.hasFocus()) return; }
        for (int i : new int[]{-1, -2, -3}) { Button x = d.getButton(i); if (x != null && x.getVisibility() == View.VISIBLE) { x.requestFocus(); return; } }
    }
    private static void fields(View v, List<EditText> l) {
        if (v instanceof EditText) l.add((EditText) v);
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fields(((ViewGroup) v).getChildAt(i), l);
    }

    private static long no;
    /** "Cancel" in the password window is not a wrong password. */
    public static void cancelled() { no = SystemClock.elapsedRealtime(); }
    public static boolean quiet(String s) { return s == null && SystemClock.elapsedRealtime() - no < 1000; }

    private static String pressed;
    private static long when;
    /** What takes a moment to open says so, and opens only once. */
    public static boolean again(androidx.preference.PreferenceFragment f, androidx.preference.Preference p) {
        try {
            // a finger moves no focus: without this the list was back at its top after a choice
            Object l = f.getListView();
            if (l instanceof androidx.leanback.widget.VerticalGridView) {
                androidx.leanback.widget.VerticalGridView g = (androidx.leanback.widget.VerticalGridView) l;
                int i = ((androidx.preference.PreferenceGroup.PreferencePositionCallback) g.getAdapter()).getPreferenceAdapterPosition(p);
                if (i >= 0 && i != g.getSelectedPosition()) g.setSelectedPosition(i);
            }
            String k = p.getKey();
            if (!"rd_login".equals(k)) return false;
            long now = SystemClock.elapsedRealtime();
            if (k.equals(pressed) && now - when < 6000) return true;
            pressed = k;
            when = now;
            Hooks.toast(p.getContext(), U.t("One moment…", "רגע…"), 0).show();
        } catch (Throwable e) { Hooks.log(e); }
        return false;
    }

    /** The settings have been opened. */
    public static void settings(Activity a) { try { Setup.open(a); } catch (Throwable e) { Hooks.log(e); } }

    /** BACK goes from the list of choices to the settings, not out of them. */
    @SuppressWarnings("deprecation")
    public static boolean back(Activity a) {
        try {
            if (Setup.back(a)) return true;
            android.app.Fragment f = a.getFragmentManager().findFragmentById(R.id.settingsFragment);
            return f != null && f.getChildFragmentManager().popBackStackImmediate();
        } catch (Throwable e) { Hooks.log(e); return false; }
    }

    /** From Android 11 on the download folder is open without asking; before that there is one question, for files. */
    public static boolean allowed(Context c, String[] what) { return android.os.Build.VERSION.SDK_INT >= 30 || c == null || c.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == 0; }
}
