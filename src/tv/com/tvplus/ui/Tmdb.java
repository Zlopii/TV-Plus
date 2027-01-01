// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.example.idan.box.Utils;
import com.example.idan.box.model.VodGridItem;
import com.example.idan.box.model.WatchItem;
import com.google.gson.*;
import java.io.*;
import java.util.*;
import okhttp3.*;

/** Popular titles for the home rows, built exactly like the original browse screens build them. */
final class Tmdb {
    interface Done { void items(List<Object> l); }

    static void popular(Context c, long id, Done d) {
        boolean tv = id == 38 || id == 381, kids = id == 371 || id == 381;
        String base = "&include_adult=false&include_video=false&sort_by=popularity.desc&language=he&with_original_language=en|he" + (kids ? "&with_genres=" + (tv ? "10762" : "16,10751") : "") + "&page=1";
        String url = "https://api.themoviedb.org/3/discover/" + (tv ? "tv" : "movie") + "?" + Utils.App_TMDBKEY() + base;
        File f = new File(c.getCacheDir(), "row" + id + ".json");
        Handler h = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String s = f.exists() ? read(f) : null;
            if (s != null) send(h, d, s, id, tv, url);
            if (s != null && System.currentTimeMillis() - f.lastModified() < 6 * 3600_000L) return;
            try (Response r = new OkHttpClient().newCall(new Request.Builder().url(url).build()).execute()) {
                if (r.code() != 200) return;
                String n = r.body().string();
                List<Object> l = parse(n, id, tv, url);
                if (l.isEmpty()) return;
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(n.getBytes("UTF-8")); }
                if (!n.equals(s)) h.post(() -> d.items(l));
            } catch (Throwable e) { Hooks.log(e); }
        }).start();
    }

    private static void send(Handler h, Done d, String s, long id, boolean tv, String url) {
        List<Object> l = parse(s, id, tv, url);
        if (!l.isEmpty()) h.post(() -> d.items(l));
    }

    private static List<Object> parse(String s, long id, boolean tv, String url) {
        List<Object> out = new ArrayList<>();
        try {
            long pos = 1;
            for (JsonElement e : JsonParser.parseString(s).getAsJsonObject().getAsJsonArray("results")) {
                JsonObject j = e.getAsJsonObject();
                JsonElement p = j.get("poster_path"), o = j.get("overview");
                if (p == null || p.isJsonNull()) continue;
                String title = j.get(tv ? "name" : "title").getAsString();
                List<WatchItem> w = new ArrayList<>();
                w.add(new WatchItem.WatchBuilder().isWatched(false).id(id).getTMDB_ID(j.get("id").getAsString()).getName(title).getYear("").getSeason(0).getEpisode(0).getTime(0).build());
                out.add(new VodGridItem.VideoBuilder().id(id).module("vod").tag("themoviedb.org").sortOrder(pos++).index(1)
                        .studio(o == null || o.isJsonNull() ? "" : o.getAsString()).cardImageUrl("https://image.tmdb.org/t/p/w185" + p.getAsString())
                        .description(tv ? "tvshow" : "movie").title(title).videoUrl(j.toString()).level(1).isPlayable(!tv).watchItem(w).category(url).build());
            }
        } catch (Throwable e) { Hooks.log(e); }
        return out;
    }

    static String read(File f) {
        try (InputStream i = new FileInputStream(f)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return o.toString("UTF-8");
        } catch (Throwable e) { return null; }
    }
}
