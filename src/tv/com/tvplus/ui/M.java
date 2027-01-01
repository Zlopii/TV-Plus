// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import com.tvplus.gen.R;
import com.example.idan.box.Utils;
import com.example.idan.box.model.*;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.*;

/** What a card and the top area show for one of the original app's items. */
final class M {
    static final int LIVE = 0, RADIO = 1, SOURCE = 2, POSTER = 3, WIDE = 4, APP = 5, SET = 6, ALL = 7, BTN = 8, LOGO = 9;

    int kind;
    Object item;
    String key, title = "", sub = "", desc = "", image, backdrop, number, logo, icon, name = "", channel;
    String[] meta = {};
    float progress = -1;
    boolean fav, watched, live;
    /** The programme an episode belongs to. */
    String show = "";

    static M of(Object o, int kind) {
        M m = new M();
        m.item = o;
        m.kind = kind;
        try {
            if (o instanceof Video) m.video((Video) o);
            else if (o instanceof VodGridItem) m.vod((VodGridItem) o);
            else if (o instanceof SettingItem) {
                SettingItem i = (SettingItem) o;
                m.kind = SET;
                m.key = "s" + i.id;
                m.title = m.name = i.id == 2 ? U.t("Update", "עדכון") : i.title.trim();
                m.icon = i.id == 1 ? "set" : i.id == 2 ? "down" : "help";
            } else if (o instanceof Rows.Note) {
                m.key = "n";
                m.title = m.name = ((Rows.Note) o).text;
            } else if (o instanceof com.example.idan.box.tv.widget.Action) {
                com.example.idan.box.tv.widget.Action i = (com.example.idan.box.tv.widget.Action) o;
                m.key = "b" + i.getId();
                m.title = m.name = String.valueOf(i.getLabel1()).replaceAll("^[^\\p{L}\\p{N}]+", "").trim();
                m.icon = i.getId() == 1 ? "play" : i.getId() == 2 ? "clip" : i.getId() == 4 ? "check" : "fav";
            } else if (o instanceof ApplicationItem) {
                ApplicationItem i = (ApplicationItem) o;
                m.kind = APP;
                m.key = "a" + i.module;
                m.title = m.name = i.title;
            } else if (o instanceof WorldLiveTvGridItem) {
                WorldLiveTvGridItem i = (WorldLiveTvGridItem) o;
                m.key = "w" + i.id + i.title;
                m.title = m.name = i.title;
                m.image = i.cardImageUrl;
            }
        } catch (Throwable e) { Hooks.log(e); }
        if (m.key == null) m.key = String.valueOf(System.identityHashCode(o));
        if (m.title == null) m.title = "";
        return m;
    }

    static boolean isLive(Video v) {
        Context c = U.app;
        return "videoEx".equals(v.module) || ("video".equals(v.module) && c != null && v.id > 0);
    }

    static String key(Video v) {
        return ("videoEx".equals(v.module) ? "x" + Integer.toHexString((v.videoUrl + "").hashCode()) : "radio".equals(v.module) ? "r" + v.tag : "c" + v.id);
    }

    /** The number a channel is known by. Since base version 2 the id only counts the list; the number is in the tag ("09", "12x"). */
    private static long channel(Video v) {
        String t = v.id < 1000000 || v.tag == null ? "" : v.tag.replaceAll("[^0-9]", "");
        return t.isEmpty() || t.length() > 6 ? v.id : Long.parseLong(t);
    }

    private void video(Video v) {
        key = key(v);
        boolean radio = "radio".equals(v.module);
        live = !radio && isLive(v);
        if (live) channel = key;
        name = channelName(v);
        title = name;
        logo = radio ? U.radioLogo(v.tag) : "videoEx".equals(v.module) ? null : U.channelLogo(channel(v));
        number = live && !"videoEx".equals(v.module) ? String.valueOf(channel(v)) : null;
        fav = Utils.isInFAV(v);
        if (!live && !radio && v.watchItem != null && !v.watchItem.isEmpty() && v.watchItem.get(0) instanceof WatchItem) {
            String s = ((WatchItem) v.watchItem.get(0)).TMDB_ID;
            if (s != null && !s.matches("[\\d\\s]*")) show = clean(s);
        }
        // with a guide the app puts "programme / from -- to" into the title and the next one into the description
        String[] now = guide(v.title), next = guide(v.description);
        // between two programmes, or before the first one it knows, the app names the one that comes next
        if (now != null && live && part(now[1], now[2]) >= 1) now = null;
        if (now != null) {
            title = now[0];
            desc = clean(v.studio).replaceAll("^מידע חסר.*", "");
            sub = U.span(now[1], now[2]);
            progress = part(now[1], now[2]);
            meta = next == null ? new String[]{sub} : new String[]{sub, U.t("Next: ", "הבא: ") + next[0]};
        } else {
            desc = same(v.studio, name) || live && v.studio.matches("[A-Z0-9_]*") ? "" : clean(v.studio);   // not the code name of where it comes from
            sub = radio ? "" : U.t("Live", "שידור חי");
            meta = new String[]{radio ? U.t("Radio", "רדיו") : U.t("Live", "שידור חי")};
        }
        if (radio) { image = null; icon = "radio"; }
    }

    private static String[] guide(String x) {
        if (x == null) return null;
        x = x.replaceAll("[\u200e\u200f]", "");
        int n = x.lastIndexOf('\n'), d = x.indexOf(" -- ", Math.max(0, n));
        if (n <= 0 || d < 0) return null;
        String a = x.substring(n + 1, d).trim(), b = x.substring(d + 4).trim();
        if (a.length() < 5 || b.length() < 5) return null;
        a = a.substring(0, 5);
        b = b.substring(0, 5);
        // the guide often has start and end the wrong way round
        if ((min(b) - min(a) + 1440) % 1440 > 720) { String z = a; a = b; b = z; }
        return new String[]{clean(x.substring(0, n)), a, b};
    }
    private static float part(String a, String b) {
        int s = min(a), e = min(b);
        Calendar c = Calendar.getInstance();
        int t = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (e <= s) e += 1440;
        if (t < s) t += 1440;
        return t > e || e == s ? 1 : (t - s) / (float) (e - s);
    }
    private static int min(String x) { try { return Integer.parseInt(x.substring(0, 2)) * 60 + Integer.parseInt(x.substring(3, 5)); } catch (Exception e) { return 0; } }

    private static boolean same(String a, String b) { return a == null || a.trim().equals(b); }

    /** The app overwrites a channel's title with the programme, so the real name is kept here. */
    private static final HashMap<String, String> NAMES = new HashMap<>();
    static void learn(List<Video> l) {
        if (l != null) for (Video v : l) if (v.title != null && !v.title.contains("\n")) NAMES.put(key(v), v.title.trim());
    }
    static String channelName(Video v) {
        // a film carries the number of its library, and is not that library
        String n = isLive(v) || "radio".equals(v.module) || "music".equals(v.module) ? NAMES.get(key(v)) : null;
        if (n != null) return n;
        String x = clean(v.title);
        int i = x.indexOf('\n');
        return i > 0 ? x.substring(0, i) : x;
    }

    private void vod(VodGridItem v) {
        title = name = clean(v.title);
        desc = clean(v.studio);
        // some archives give no names
        if (title.isEmpty()) {
            String u = v.videoUrl == null || v.videoUrl.startsWith("{") ? "" : v.videoUrl.replaceAll("[?#].*", "").replaceAll("/+$", "");
            title = !desc.isEmpty() ? desc : !clean(v.description).isEmpty() ? clean(v.description) : android.net.Uri.decode(u.substring(u.lastIndexOf('/') + 1)).replaceAll("\\.\\w{2,4}$", "").replaceAll("[-_]+", " ");
            int nl = title.indexOf('\n');
            if (nl > 0) title = title.substring(0, nl);
            name = title;
        }
        if (desc.equals(title)) desc = "";
        image = v.cardImageUrl;
        key = "v" + v.id + "|" + v.level + "|" + title + "|" + (v.videoUrl == null ? 0 : v.videoUrl.hashCode());
        fav = false;
        watched = "yes".equals(v.isWatched);
        live = false;
        if (v.watchItem != null && v.watchItem.size() > 0) {
            WatchItem w = v.watchItem.get(0);
            if (w.duration > 0 && w.time > 0 && !w.watch) progress = Math.min(1, w.time / (float) w.duration);
        }
        ArrayList<String> x = new ArrayList<>();
        if (v.videoUrl != null && v.videoUrl.startsWith("{")) try {
            JsonObject j = JsonParser.parseString(v.videoUrl).getAsJsonObject();
            String b = str(j, "backdrop_path");
            if (b != null) backdrop = "https://image.tmdb.org/t/p/w1280" + b;
            String y = str(j, "release_date");
            if (y == null) y = str(j, "first_air_date");
            if (y != null && y.length() >= 4) x.add(y.substring(0, 4));
            String r = str(j, "vote_average");
            if (r != null && Float.parseFloat(r) > 0) x.add("★ " + String.format(Locale.US, "%.1f", Float.parseFloat(r)));
            String ep = str(j, "episode_number"), st = str(j, "still_path");
            if (ep != null) {
                sub = U.t("Episode ", "פרק ") + ep;
                String s = str(j, "season_number"), d = str(j, "air_date"), rt = str(j, "runtime");
                x.add(0, s == null ? sub : U.t("Season ", "עונה ") + s + ", " + sub);
                if (d != null && d.length() == 10) x.add(1, d.substring(8) + "." + d.substring(5, 7) + "." + d.substring(0, 4));
                if (rt != null) x.add(rt + U.t(" min", " דק'"));
                if (st != null) { image = "https://image.tmdb.org/t/p/w500" + st; backdrop = "https://image.tmdb.org/t/p/w1280" + st; }
                // without a name of its own an episode was called the same twice
                if (sub.equals(title)) sub = d != null && d.length() == 10 ? d.substring(8) + "." + d.substring(5, 7) + "." + d.substring(0, 4) : "";
                String ov = str(j, "overview");
                if (ov != null) desc = ov;
            }
            String o = str(j, "original_title");
            if (o == null) o = str(j, "original_name");
            if (o != null && !o.equals(title)) x.add(o);
        } catch (Throwable ignored) { }
        if (x.isEmpty() && v.year != null && v.year.length() == 4) x.add(v.year);
        meta = x.toArray(new String[0]);
        // a film copied by the original has lost its level; its address is a description, a library's is not
        if (kind == SOURCE || kind == ALL || v.level <= 0 && !(v.videoUrl != null && v.videoUrl.startsWith("{"))) {
            boolean late = v.id == 9010;   // channel 16 came later and has a number of its own here
            boolean vod = v.module != null && (late || v.id == 5 || (v.id >= 9 && v.id <= 27)) && !"music".equals(v.module) && v.category != null && v.category.equals(string(R.string.CHANNELS_VOD_CATEGORY));
            long ch = late ? 16 : v.id;
            if (vod) {
                logo = U.channelLogo(ch);
                title = name = title.replaceAll("\\s+VOD$", "");   // the row says so already
            }
            else if ("music".equals(v.module)) logo = U.radioLogo(v.tag);
            if (v.id == 37 || v.id == 38 || v.id == 371 || v.id == 372 || v.id == 381 || v.id == 382) {
                title = name = title.replace("Moviedb", "").trim();
                if (v.id == 37) title = name = U.t("All films", "כל הסרטים");
                if (v.id == 38) title = name = U.t("All series", "כל הסדרות");
                desc = v.id < 380 && v.id != 38 ? U.t("By genre, with posters and descriptions", "לפי קטגוריות, עם פוסטרים ותקצירים") : U.t("By genre, with seasons and episodes", "לפי קטגוריות, עם עונות ופרקים");
                image = null;
            }
            if (vod) channel = "c" + ch;
            if (kind == SOURCE && v.id == 198) logo = "iptvorg";
            if (kind == SOURCE && v.id == 284) { logo = "famelack"; title = name = "Famelack"; }
            if (v.id == 400 || v.id == 410) icon = "tg";
            if (v.id == 411) icon = "search";
            if (v.id == 28) icon = "plus";
        }
        if ("iptvplus".equals(image)) { image = null; icon = "plus"; }
    }

    String image0() { return image == null ? "" : image; }

    static String string(int id) { return Hooks.str(id); }

    private static String str(JsonObject j, String k) {
        JsonElement e = j.get(k);
        return e == null || e.isJsonNull() || e.getAsString().isEmpty() ? null : e.getAsString();
    }

    static String clean(String x) {
        if (x == null) return "";
        x = x.trim().replaceAll("^~\\s*|\\s*~$", "");
        if (x.indexOf('<') >= 0 && x.indexOf('>') > 0) x = android.text.Html.fromHtml(x).toString().trim();
        return x;
    }

}
