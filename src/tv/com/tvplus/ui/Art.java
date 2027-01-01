// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import com.squareup.picasso.MemoryPolicy;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.RequestCreator;
import java.util.*;
import java.util.concurrent.*;

/**
 * Pictures for the background, made ready before anybody asks for them. What is in focus comes first; then, quietly, whatever
 * the next key press could reach. A picture that is ready only has to be drawn: loading, scaling and shading are done by then.
 * Names: "f:" and a channel for its latest picture, "u:" and an address for everything else.
 */
final class Art {
    /** raw: the picture itself. mix: the same under its shades, as large as the television needs it; the phone draws its own. */
    static final class Pic {
        final Bitmap raw, mix;
        Pic(Bitmap r, Bitmap m) { raw = r; mix = m; }
        int size() { return (raw == null ? 0 : raw.getByteCount()) + (mix == null ? 0 : mix.getByteCount()) + 1; }
    }
    interface Done { void ready(Pic p); }

    private static final int W = 960, H = 540;
    private static final Object LOCK = new Object();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static LruCache<String, Pic> have;
    /** What is being made, and who waits for it. */
    private static final Map<String, List<Done>> making = new HashMap<>();
    private static final ArrayDeque<String> next = new ArrayDeque<>();
    private static int busy;

    /** The newest wish first: whoever moves on quickly does not wait for what was passed. */
    private static final ThreadPoolExecutor NOW = new ThreadPoolExecutor(3, 3, 20, TimeUnit.SECONDS, new LinkedBlockingDeque<Runnable>() {
        @Override public boolean offer(Runnable r) { return offerFirst(r); }
    });
    private static final ThreadPoolExecutor LATER = new ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> new Thread(() -> {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        r.run();
    }, "ahead"));
    static { NOW.allowCoreThreadTimeOut(true); LATER.allowCoreThreadTimeOut(true); }

    private static LruCache<String, Pic> have() {
        synchronized (LOCK) {
            if (have == null) {
                ActivityManager m = (ActivityManager) U.app.getSystemService(Context.ACTIVITY_SERVICE);
                have = new LruCache<String, Pic>(m != null && m.isLowRamDevice() ? 16 << 20 : 40 << 20) { @Override protected int sizeOf(String k, Pic p) { return p.size(); } };
            }
            return have;
        }
    }
    static void forget() { synchronized (LOCK) { next.clear(); if (have != null) have.evictAll(); } }

    static String frame(String channel) { return channel == null ? null : "f:" + channel; }
    static String url(Context c, String u) {
        if (u == null || u.isEmpty()) return null;
        // the large size takes twice as long and looks the same under the shades of a television
        return "u:" + (U.PHONE ? u : u.replace("/w1280/", "/w780/"));
    }

    /** Nothing is fetched on a guess where it costs money. */
    static boolean free() {
        try { return Fix.online() && !((android.net.ConnectivityManager) U.app.getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered(); } catch (Throwable e) { return false; }
    }

    // ---- asking -----------------------------------------------------------

    /** At once if it is ready, otherwise as soon as it is. Null: there is no such picture. */
    static void want(String k, Done d) {
        Pic p = have().get(k);
        if (p != null) { d.ready(p); return; }
        synchronized (LOCK) {
            List<Done> l = making.get(k);
            if (l != null) { l.add(d); return; }
            making.put(k, l = new ArrayList<>());
            l.add(d);
            next.remove(k);
        }
        NOW.execute(() -> make(k, true));
    }

    /** What could be asked for next, the likeliest first. Replaces the list before it. */
    static void ahead(List<String> l) {
        have();
        synchronized (LOCK) {
            next.clear();
            for (String k : l) if (k != null && !next.contains(k) && !making.containsKey(k) && have.get(k) == null) next.add(k);
            while (busy < 2 && busy < next.size()) { busy++; LATER.execute(Art::work); }
        }
    }

    /** A channel has a newer picture. */
    static void changed(String k) {
        have().remove(k);
        synchronized (LOCK) { if (!making.containsKey(k) && !next.contains(k)) next.add(k); if (busy == 0) { busy++; LATER.execute(Art::work); } }
    }

    private static void work() {
        for (;;) {
            String k;
            synchronized (LOCK) {
                k = next.poll();
                if (k == null) { busy--; return; }
                if (making.containsKey(k) || have.get(k) != null) continue;
                making.put(k, new ArrayList<>());
            }
            make(k, false);
        }
    }

    // ---- making -----------------------------------------------------------

    private static void make(String k, boolean now) {
        Pic p = null;
        try { p = k.startsWith("f:") ? live(k.substring(2)) : load(k.substring(2), now); }
        catch (Throwable e) { if (now) Hooks.log("no art: " + e); }
        final Pic r = p;
        final List<Done> l;
        synchronized (LOCK) { if (p != null) have.put(k, p); l = making.remove(k); }
        if (l != null && !l.isEmpty()) MAIN.post(() -> { for (Done d : l) d.ready(r); });
    }

    private static Pic live(String channel) {
        Bitmap b = Preview.frame(channel);
        return b == null ? null : ready(b);
    }

    private static Pic load(String u, boolean now) throws Exception {
        RequestCreator r = Img.req(U.app, u);
        if (r == null) return null;
        Bitmap b = r.config(Bitmap.Config.RGB_565).resize(1280, 1280).centerInside().onlyScaleDown().memoryPolicy(MemoryPolicy.NO_STORE).priority(now ? Picasso.Priority.HIGH : Picasso.Priority.LOW).get();
        if (b == null) return null;
        // small pictures and logos look broken when stretched over the whole screen
        if (!U.PHONE && (b.getWidth() < 380 || b.getWidth() == b.getHeight() && b.getWidth() < 900)) return new Pic(null, plain());
        return ready(b);
    }

    private static Pic ready(Bitmap b) {
        Bitmap m = U.PHONE ? null : mix(b);
        // on its way to the graphics chip before it is needed
        (m == null ? b : m).prepareToDraw();
        return new Pic(b, m);
    }

    // ---- shades -----------------------------------------------------------

    private static Bitmap plain, shade;
    /** A soft light where there is no picture. */
    static synchronized Bitmap plain() { if (plain == null) plain = mix(null); return plain; }
    /** The shades alone, for the running picture of a channel. */
    static synchronized Bitmap shade() {
        if (shade == null) { shade = Bitmap.createBitmap(W / 4, H / 4, Bitmap.Config.ARGB_8888); shades(new Canvas(shade), W / 4f, H / 4f); }
        return shade;
    }

    private static void shades(Canvas c, float w, float h) {
        Paint q = new Paint(Paint.DITHER_FLAG);
        q.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x4d0e1011, 0x8c0e1011, 0xeb0e1011, 0xf50e1011}, new float[]{0, .36f, .6f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, q);
        q.setShader(new LinearGradient(U.rtl ? w : 0, 0, U.rtl ? 0 : w, 0, new int[]{0xe60e1011, 0x800e1011, 0x000e1011}, new float[]{0, .48f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, q);
    }

    /**
     * Picture and shades in one opaque image: a TV box cannot repaint a handful of full screen layers sixty times a second.
     * A small picture gains nothing from a large one.
     */
    private static Bitmap mix(Bitmap x) {
        int w = x != null && x.getWidth() <= 640 ? 640 : W, h = w * 9 / 16;
        Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(o);
        c.drawColor(U.BG);
        Paint q = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        if (x == null || x.isRecycled()) {
            q.setShader(new RadialGradient(U.rtl ? w * .2f : w * .8f, h * .1f, w * .62f, 0xff1e2224, 0x001e2224, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, q);
        } else c.drawBitmap(x, fit(x, w, h), q);
        shades(c, w, h);
        o.setHasAlpha(false);
        return o;
    }

    static Matrix fit(Bitmap x, float w, float h) {
        Matrix m = new Matrix();
        float s = Math.max(w / x.getWidth(), h / x.getHeight());
        m.setScale(s, s);
        m.postTranslate((w - x.getWidth() * s) / 2, (h - x.getHeight() * s) * .2f);
        return m;
    }
}
