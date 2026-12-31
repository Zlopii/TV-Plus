package com.tvplus.ui;

import android.content.Context;
import android.graphics.Bitmap;
import com.squareup.picasso.*;

/** Loads the item pictures the same way the original cards address them. */
final class Img {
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

    static void backdrop(Context c, String u, Target t) {
        RequestCreator r = req(c, u);
        if (r != null) r.config(Bitmap.Config.RGB_565).resize(1280, 1280).centerInside().onlyScaleDown().into(t);
    }
}
