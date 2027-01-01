// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import java.util.*;
import java.util.regex.*;

/** Finds a programme of the schedule in an archive: first the show by its name, then the episode by name, number or date. Words only, nothing of Android. */
final class Match {
    private Match() { }

    private static final Pattern EXTRA = Pattern.compile("\\([^)]*\\)|^\\s*(חדש|בכורה|שידור חוזר)\\s*[!:\\-–]\\s*"), PART = Pattern.compile("^(\\d{1,4})\\s*[.:]\\s*(.*)$"), NUMBER = Pattern.compile("פרק\\s+(\\d{1,4})"), SEASON = Pattern.compile("עונה\\s+(\\d{1,4})"),
            D1 = Pattern.compile("(?<!\\d)(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d{2})(?!\\d)"), D2 = Pattern.compile("(20\\d\\d)-(\\d\\d)-(\\d\\d)");
    private static final Set<String> SMALL = new HashSet<>(Arrays.asList("עם", "של", "את", "על", "פרק", "עונה", "הפרק", "המלא", "חלק", "או", "לא", "זה", "התוכנית", "התכנית", "המלאה", "תוכנית"));
    /** Said of every show with sounds or signs for those who cannot hear or see; only taken when there is no other. */
    private static final Pattern AID = Pattern.compile("מונגש|תיאור קולי|שפת הסימנים");

    /** Only letters and digits, one space between the words; "with" is left out on one side as often as not. */
    static String norm(String s) {
        if (s == null) return "";
        return s.replaceAll("['\"`´’‘“”״׳]", "").replaceAll("[^\\p{L}\\p{N}]+", " ").replaceAll("(^| )עם(?= |$)", " ").replaceAll(" +", " ").trim().toLowerCase(Locale.ROOT);
    }
    /** The name without its guests: up to "with", or up to a dash. */
    private static String front(String s) { return s.split("\\s+(עם|with)\\s+|\\s+[-–|]\\s*|\\s*[-–|:]\\s+", 2)[0]; }
    private static int words(String s) { return s.isEmpty() ? 0 : s.split(" ").length; }

    /** What the schedule says about one programme. */
    static final class Air {
        final String name, all, base, rest, front; final int words; final boolean with;
        int season, part;
        Air(String title) {
            name = EXTRA.matcher(title == null ? "" : title).replaceAll(" ").trim();
            all = norm(name);
            String[] p = name.split("\\s+[-–]\\s+|\\s+[-–]|:\\s+", 2);
            String b = p[0].trim(), r = p.length > 1 ? p[1].trim() : "";
            Matcher m = Pattern.compile("^(.*\\D)\\s(\\d{1,2})$").matcher(b);
            if (m.matches()) { season = Integer.parseInt(m.group(2)); b = m.group(1); }
            m = PART.matcher(r);
            if (m.matches()) { part = Integer.parseInt(m.group(1)); r = m.group(2); }
            else if ((m = NUMBER.matcher(r)).find()) { part = Integer.parseInt(m.group(1)); r = m.replaceFirst(" "); }
            base = norm(b);
            rest = norm(r).isEmpty() ? "" : r.trim();
            front = norm(front(name).replaceAll("\\s\\d{1,2}$", ""));
            words = words(base);
            with = name.contains(" עם ");
        }
        /** Said about who presents it, not about what is in it. */
        boolean host() { return rest.isEmpty() || rest.startsWith("עם ") || rest.equals("לקט"); }
    }

    /** The name of a show in an archive, made ready once: a week of programmes is compared with hundreds of them. */
    static final class Show {
        final String all, front, dash; final int less, words, head; final boolean with;
        Show(String title) {
            String t = title == null ? "" : title;
            all = norm(t); front = norm(front(t)); dash = norm(t.split("\\s+[-–|]\\s*")[0]);
            less = AID.matcher(t).find() ? 5 : 0; words = words(all); head = words(front); with = t.contains(" עם ");
        }
    }
    /** How well a show of the archive fits; 0 is not at all. */
    static int show(Air a, Show t) {
        if (t.all.isEmpty() || a.all.isEmpty()) return 0;
        if (t.all.equals(a.all) || a.season > 0 && t.all.equals(a.base + " " + a.season)) return 100 - t.less;
        if (t.all.equals(a.base) || t.all.equals(a.front)) return 95 - t.less;
        if ((t.front.equals(a.base) || t.front.equals(a.front)) && (t.head > 1 || t.with && a.with || t.front.length() > 4 && t.front.equals(t.dash))) return 90 - t.less;
        if (t.words > 1) { if (a.all.startsWith(t.all + " ")) return 80 - t.less; if (a.base.endsWith(" " + t.all)) return 60 - t.less; }
        if (a.words > 1) { if (t.all.startsWith(a.base + " ")) return 70 - t.less; if (t.all.endsWith(" " + a.base)) return 50 - t.less; }
        return 0;
    }

    /** What the archive says about one episode. */
    static final class Ep {
        final String title, text; final int season, part; final long day;
        /** @param row the heading it stands under, @param since seconds, or 0 */
        Ep(String show, String title, String more, String row, String season, String part, long since) {
            String w = (title == null ? "" : title) + " " + (more == null ? "" : more);
            this.title = norm(title);
            text = norm(w);
            int s = num(SEASON, row), p = num(NUMBER, title == null ? "" : title);
            if (s == 0) s = num(SEASON, w);
            if (s == 0) s = whole(season);
            if (p == 0 && title != null) { Matcher m = PART.matcher(title.trim()); if (m.matches()) p = Integer.parseInt(m.group(1)); }
            if (p == 0) p = num(NUMBER, w);
            if (p == 0) p = whole(part);
            this.season = s; this.part = p;
            long d = day(title);
            if (d == 0) d = day(more);
            this.day = d > 0 ? d : since > 1_000_000_000L ? since / 86400 : 0;
        }
    }
    private static int num(Pattern p, String s) { Matcher m = p.matcher(s == null ? "" : s); return m.find() ? Integer.parseInt(m.group(1)) : 0; }
    private static int whole(String s) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return 0; } }
    /** The day since 1970 of a date in a text; 0 without one. */
    static long day(String s) {
        if (s == null) return 0;
        int y, m, d;
        Matcher x = D2.matcher(s);
        if (x.find()) { y = Integer.parseInt(x.group(1)); m = Integer.parseInt(x.group(2)); d = Integer.parseInt(x.group(3)); }
        else if ((x = D1.matcher(s)).find()) { d = Integer.parseInt(x.group(1)); m = Integer.parseInt(x.group(2)); y = Integer.parseInt(x.group(3)); if (y < 100) y += 2000; }
        else return 0;
        if (m < 1 || m > 12 || d < 1 || d > 31) return 0;
        Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(y, m - 1, d);
        return Math.floorDiv(c.getTimeInMillis(), 86400000L);
    }

    private static List<String> tokens(String s) { List<String> l = new ArrayList<>(); for (String w : norm(s).split(" ")) if (w.length() > 1 && !SMALL.contains(w)) l.add(w); return l; }
    /** How much of the one is found in the other, 0 to 1. */
    private static float same(List<String> want, String in) {
        if (want.isEmpty()) return 0;
        Set<String> h = new HashSet<>(Arrays.asList(in.split(" ")));
        float n = 0, all = 0;
        for (String w : want) { all += w.length(); if (h.contains(w)) n += w.length(); else if (w.length() > 3) for (String x : h) if (x.length() > 3 && (x.startsWith(w) || w.startsWith(x))) { n += w.length() * .8f; break; } }
        return n / all;
    }

    /** The place of the episode that ran on this day (days since 1970, local), or -1 when none of them is surely the one. */
    static int episode(Air a, long day, List<Ep> l) {
        List<String> want = tokens(a.rest);
        int best = -1, letters = 0;
        for (String w : want) letters += w.length();
        boolean long9 = letters >= 9;
        float top = 0;
        int seasons = 0, seen = -1;
        boolean parts = false;
        for (Ep e : l) { if (e.season != seen) { seasons++; seen = e.season; } parts |= e.part == a.part && a.part > 0; }
        for (int i = 0; i < l.size(); i++) {
            Ep e = l.get(i);
            long ago = e.day > 0 ? day - e.day : 9999;
            // something from after the broadcast cannot have been the broadcast
            if (e.day > 0 && ago < -2) continue;
            float s = 0, n = same(want, e.title), x = same(want, e.text);
            if (x > n && x >= .85f && long9) n = .9f * x;
            boolean season = a.season > 0 ? e.season == a.season : seasons == 1 || e.season <= 1, part = a.part > 0 && e.part == a.part;
            if (n >= .6f) s = 50 * n + (season ? 6 : 0) + (part ? 12 : 0);
            else if (part && season) s = 40;
            // a daily programme: the day decides
            if (e.day > 0 && ago >= -1 && ago <= 1 && a.part == 0) s = Math.max(s, 0) + (ago == 0 ? 36 : 28);
            // a repeat within the week, with nothing said about what is in it
            else if (s == 0 && a.part == 0 && a.host() && e.day > 0 && ago > 1 && ago <= 8) s = 20 - ago;
            if (s == 0) continue;
            s += e.day > 0 ? 4f / (4 + Math.abs(ago)) : 0;
            if (s > top) { top = s; best = i; }
        }
        return best;
    }
}
