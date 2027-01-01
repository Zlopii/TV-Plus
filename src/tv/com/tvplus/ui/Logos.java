// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The logos that come with the app, in colour or in white. Only the ones used last stay in memory. */
final class Logos {
    private static final LruCache<String, Bitmap> KEPT = new LruCache<String, Bitmap>(16 << 20) {
        @Override protected int sizeOf(String n, Bitmap b) { return b.getByteCount(); }
    };
    private static final Set<String> NONE = Collections.synchronizedSet(new HashSet<>());
    private static final ExecutorService AHEAD = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "logos"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static Set<String> radio;

    static Bitmap get(String n) {
        if (n == null) return null;
        boolean plain = U.plain();
        String k = (plain ? "plain/" : "") + n;
        Bitmap b = KEPT.get(k);
        if (b != null || NONE.contains(k)) return b;
        b = read(k);
        if (b == null && plain) b = read(n);   // not every logo has a white one
        if (b == null) NONE.add(k); else KEPT.put(k, b);
        return b;
    }

    private static Bitmap read(String n) {
        try (InputStream i = U.app.getAssets().open("tvplus/" + n + ".webp")) { return BitmapFactory.decodeStream(i); } catch (Throwable e) { return null; }
    }

    /** Reads a logo before it is drawn, so that a long row does not stutter. */
    static void soon(String n) {
        if (n != null && KEPT.get((U.plain() ? "plain/" : "") + n) == null) AHEAD.execute(() -> get(n));
    }

    /** The logo of a radio station, or null when there is none and its name has to do. */
    static synchronized String radio(String tag) {
        if (tag == null) return null;
        switch (tag) {
            case "glglz": case "glz": return tag;
            case "kan-88": case "88": return "radio88";
            case "103fm": case "90fm": case "97fm": case "100fm": case "102fm": return "radio" + tag;
            case "radio-darom": return "radio97fm";
            case "99fm": case "eco99fm": case "eco99": return "eco99fm";
        }
        if (radio == null) try { radio = new HashSet<>(Arrays.asList(U.app.getAssets().list("tvplus/radio"))); } catch (Throwable e) { radio = new HashSet<>(); }
        return radio.contains(tag + ".webp") ? "radio/" + tag : null;
    }
}
