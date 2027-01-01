// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.graphics.Bitmap;
import com.squareup.picasso.*;

/** Loads the item pictures the same way the original cards address them. */
final class Img {
    private static com.squareup.picasso.LruCache memory;

    /** The picture library keeps a fixed amount of pictures in memory, and none while the app is not on screen. */
    static void setup(Context c) {
        if (memory != null) return;
        Fix.lanes();
        memory = new com.squareup.picasso.LruCache(U.PHONE ? 16 << 20 : 28 << 20);
        try { Picasso.setSingletonInstance(new Picasso.Builder(c).memoryCache(memory).build()); } catch (IllegalStateException already) { return; }
        c.registerComponentCallbacks(new android.content.ComponentCallbacks2() {
            @Override public void onTrimMemory(int level) { if (level >= TRIM_MEMORY_RUNNING_LOW) { memory.clear(); Preview.forget(); Art.forget(); } }
            @Override public void onLowMemory() { onTrimMemory(TRIM_MEMORY_COMPLETE); }
            @Override public void onConfigurationChanged(android.content.res.Configuration n) { }
        });
    }

    static RequestCreator req(Context c, String u) {
        if (u == null || u.isEmpty()) return null;
        try {
            if (u.startsWith("http://") || u.startsWith("https://")) return Picasso.get().load(u.replaceAll("(?<!:)//", "/"));
            if (u.startsWith("/")) return Picasso.get().load("file:" + u.replaceAll("(?<!:)//", "/"));
            int id = c.getResources().getIdentifier(u, "drawable", c.getPackageName());
            // "themoviedb" is the app's stand-in for "no poster": show the title instead of a stock picture
            if (id == 0 || u.equals("themoviedb") || u.equals("movie_defualt")) return null;
            return Picasso.get().load(id);
        } catch (Throwable e) { return null; }
    }

    static void into(Context c, String u, int box, Target t) {
        RequestCreator r = req(c, u);
        if (r != null) r.resize(box, box).centerInside().onlyScaleDown().into(t);
    }

    /** The picture of a card that is not on the screen yet, in the size the card will ask for. */
    static void ahead(Context c, String u, int box) {
        if (u == null || !u.startsWith("http")) return;
        RequestCreator r = req(c, u);
        if (r != null) r.resize(box, box).centerInside().onlyScaleDown().priority(Picasso.Priority.LOW).fetch();
    }
}
