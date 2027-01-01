// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import okhttp3.*;
import org.json.*;

/**
 * Lists of shows, seasons and films are kept for ten minutes, so going back and forth costs nothing, and the ones a person
 * uses most are fetched ahead when Home has come to rest. Addresses of videos are never kept: they are only good for one visit.
 */
final class Pages implements Interceptor {
    static final Pages ONE = new Pages();
    private static final long FRESH = 10 * 60_000L;
    private static final int MOST = 60, AHEAD = 5;
    private static final Pattern LISTS = Pattern.compile("^https?://(?:www\\.mako\\.co\\.il/mako-vod(?!.*/VOD-)|13tv\\.co\\.il/(?:$|_next/data/)|www\\.kan\\.org\\.il/lobby|www\\.kankids\\.org\\.il/lobby|api\\.themoviedb\\.org/3/).*");
    private final Map<String, Object> locks = new HashMap<>();
    private final ThreadLocal<Boolean> quiet = new ThreadLocal<>();

    private static File dir() { return new File(U.app.getCacheDir(), "pages"); }
    private static File file(String u) { return new File(dir(), Integer.toHexString(u.hashCode()) + "_" + u.length()); }

    @Override public Response intercept(Chain c) throws IOException {
        Request r = c.request();
        String u = r.url().toString();
        if (U.app == null || !"GET".equals(r.method()) || !LISTS.matcher(u).matches()) return c.proceed(r);
        if (quiet.get() == null) warm(u);
        Object lock;
        synchronized (locks) { lock = locks.get(u); if (lock == null) locks.put(u, lock = new Object()); }
        // the same page asked for twice at once is fetched once
        synchronized (lock) {
            File f = file(u);
            if (f.exists() && Math.abs(System.currentTimeMillis() - f.lastModified()) < FRESH) try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
                if (in.readUTF().equals(u.length() > 9000 ? "" : u)) {
                    String type = in.readUTF();
                    byte[] b = new byte[in.readInt()];
                    in.readFully(b);
                    if (quiet.get() == null) used(r);
                    return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("OK").header("Content-Type", type).body(ResponseBody.create(b, MediaType.parse(type))).build();
                }
            } catch (Throwable e) { f.delete(); }
            Response x = c.proceed(r);
            MediaType t = x.body() == null ? null : x.body().contentType();
            if (x.code() != 200 || t == null || !(t.subtype().contains("html") || t.subtype().contains("json")) || x.body().contentLength() > 4 << 20) return x;
            byte[] b = x.body().bytes();
            if (b.length > 500) save(f, u, t.toString(), b);
            if (quiet.get() == null) used(r);
            return x.newBuilder().body(ResponseBody.create(b, t)).build();
        }
    }

    /** The servers that hand out the films of this archive are greeted while the person is still choosing. */
    private static long warmed;
    private static void warm(String u) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (!u.contains("mako.co.il/") || warmed > 0 && now - warmed < 100_000) return;
        warmed = now;
        new Thread(() -> {
            OkHttpClient c = Fix.same();
            for (String x : new String[]{"https://mass.mako.co.il/", "https://mako-vod.akamaized.net/"}) try (Response r = c.newCall(new Request.Builder().url(x).head().build()).execute()) { r.code(); } catch (Throwable ignored) { }
        }, "warm").start();
    }

    private static void save(File f, String u, String type, byte[] b) {
        try {
            dir().mkdirs();
            File n = new File(f.getPath() + ".new");
            try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(n)))) { o.writeUTF(u.length() > 9000 ? "" : u); o.writeUTF(type); o.writeInt(b.length); o.write(b); }
            if (!n.renameTo(f)) n.delete();
            File[] l = dir().listFiles();
            if (l != null && l.length > MOST) {
                Arrays.sort(l, (p, q) -> Long.compare(p.lastModified(), q.lastModified()));
                for (int i = 0; i < l.length - MOST * 3 / 4; i++) l[i].delete();
            }
        } catch (Throwable e) { Hooks.log(e); }
    }

    // ---- fetched ahead ----------------------------------------------------

    private static SharedPreferences store() { return U.app.getSharedPreferences("tvplus_pages", 0); }

    /** Counts how often a page is opened; old habits fade. */
    private static synchronized void used(Request r) {
        try {
            JSONArray l = new JSONArray(store().getString("used", "[]")), n = new JSONArray();
            String u = r.url().toString();
            double c = 1;
            for (int i = 0; i < l.length(); i++) {
                JSONObject o = l.getJSONObject(i);
                if (o.getString("u").equals(u)) { if (System.currentTimeMillis() - o.optLong("t") < 60_000) return; c += o.optDouble("c"); }
                else { o.put("c", o.optDouble("c") * .97); n.put(o); }
            }
            JSONObject h = new JSONObject();
            for (String k : r.headers().names()) if (!k.equalsIgnoreCase("Cookie") && !k.equalsIgnoreCase("Authorization")) h.put(k, r.header(k));
            JSONArray out = new JSONArray().put(new JSONObject().put("u", u).put("c", c).put("t", System.currentTimeMillis()).put("h", h));
            for (int i = 0; i < Math.min(29, n.length()); i++) out.put(n.get(i));
            store().edit().putString("used", out.toString()).apply();
        } catch (Throwable e) { Hooks.log(e); }
    }

    private static long last;
    /** Home has come to rest: the pages used most are made ready, one after the other. Not on mobile data. */
    static void ahead() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (last > 0 && now - last < FRESH) return;
        last = now;
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try {
                if (!Fix.online() || ((ConnectivityManager) U.app.getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered()) return;
                List<JSONObject> l = new ArrayList<>();
                JSONArray a = new JSONArray(store().getString("used", "[]"));
                for (int i = 0; i < a.length(); i++) l.add(a.getJSONObject(i));
                Collections.sort(l, (p, q) -> Double.compare(q.optDouble("c"), p.optDouble("c")));
                ONE.quiet.set(true);
                OkHttpClient c = Fix.same();
                for (int i = 0; i < Math.min(AHEAD, l.size()); i++) {
                    Request.Builder b = new Request.Builder().url(l.get(i).getString("u"));
                    JSONObject h = l.get(i).optJSONObject("h");
                    if (h != null) for (Iterator<String> k = h.keys(); k.hasNext(); ) { String n = k.next(); b.header(n, h.getString(n)); }
                    try (Response r = c.newCall(b.build()).execute()) { if (r.code() == 404) forget(l.get(i).getString("u")); }
                    catch (IOException e) { Hooks.log("ahead " + e); }
                }
            } catch (Throwable e) { Hooks.log(e); }
        }, "pages").start();
    }
    private static synchronized void forget(String u) throws JSONException {
        JSONArray l = new JSONArray(store().getString("used", "[]")), n = new JSONArray();
        for (int i = 0; i < l.length(); i++) if (!l.getJSONObject(i).getString("u").equals(u)) n.put(l.get(i));
        store().edit().putString("used", n.toString()).apply();
    }
}
