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
    static final Pattern AID = Pattern.compile("מונגש|תיאור קולי|שפת הסימנים");

    /** Only letters and digits, one space between the words; "with" is left out on one side as often as not. */
    static String norm(String s) {
        if (s == null) return "";
        return s.replaceAll("['\"`´’‘“”״׳]", "").replace("+", " פלוס ").replaceAll("[^\\p{L}\\p{N}]+", " ").replaceAll("(^| )עם(?= |$)", " ").replaceAll(" +", " ").trim().toLowerCase(Locale.ROOT);
    }
    /** The name without its guests: up to "with", or up to a dash. */
    private static String front(String s) { return s.split("\\s+(עם|with)\\s+|\\s+[-–|]\\s*|\\s*[-–|:]\\s+", 2)[0]; }
    private static int words(String s) { return s.isEmpty() ? 0 : s.split(" ").length; }

    /** What the schedule says about one programme. */
    static final class Air {
        final String raw, name, all, base, rest, front; final int words; final boolean with;
        int season, part;
        Air(String title) {
            raw = title == null ? "" : title;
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
        /** bare: without the year or the season at its end */
        final String all, front, dash, bare; final int less, words, head; final boolean with;
        Show(String title) {
            String t = title == null ? "" : title;
            all = norm(t); front = norm(front(t)); dash = norm(t.split("\\s+[-–|]\\s*")[0]); bare = all.replaceAll("( עונה)? \\d{1,4}$", "");
            less = AID.matcher(t).find() ? 5 : 0; words = words(all); head = words(front); with = t.contains(" עם ");
        }
    }
    static final int LOOSE = 80;
    /** How well a show of the archive fits; 0 is not at all. */
    static int show(Air a, Show t) {
        if (t.all.isEmpty() || a.all.isEmpty()) return 0;
        if (t.all.equals(a.all) || a.season > 0 && t.all.equals(a.base + " " + a.season)) return 100 - t.less;
        if (t.all.equals(a.base) || t.all.equals(a.front)) return 95 - t.less;
        if ((t.front.equals(a.base) || t.front.equals(a.front)) && (t.head > 1 || t.with && a.with || t.front.length() > 4 && t.front.equals(t.dash))) return 90 - t.less;
        if (t.bare.equals(a.base)) return 90 - t.less;
        // a longer or a shorter name may be another show: taken only when the episode leaves no doubt
        if (t.words > 1 && a.all.startsWith(t.all + " ")) return LOOSE - t.less;
        if (a.words > 1 && t.all.startsWith(a.base + " ")) return LOOSE - 10 - t.less;
        return 0;
    }

    /** What the archive says about one episode. */
    static final class Ep {
        final String title, text; final int season, part;
        /** The number is written in its name, and not just counted by the archive. */
        final boolean counted;
        /** The date written beside it, in days since 1970, and when it was put there, in seconds; 0 when unknown. */
        final long day, since;
        /** Words of its title that say what is in this one and not in the others. */
        final List<String> own;
        /** @param row the heading it stands under, @param since seconds, or 0 */
        Ep(String show, String title, String more, String row, String season, String part, long since) {
            String w = (title == null ? "" : title) + " " + (more == null ? "" : more);
            this.title = norm(title);
            text = norm(w);
            int s = num(SEASON, row), p = num(NUMBER, title);
            if (s == 0) s = num(SEASON, w);
            if (s == 0) s = whole(season);
            if (p == 0 && title != null) { Matcher m = PART.matcher(title.trim()); if (m.matches()) p = Integer.parseInt(m.group(1)); }
            if (p == 0) p = num(NUMBER, w);
            counted = p > 0;
            if (p == 0) p = whole(part);
            this.season = s; this.part = p;
            long d = day(title);
            day = d != 0 ? d : day(more);
            this.since = since > 1_000_000_000L ? since : 0;
            own = tokens(title);
            own.removeAll(tokens(show));
            for (Iterator<String> i = own.iterator(); i.hasNext(); ) if (i.next().matches("\\d+")) i.remove();
        }
    }
    /** One broadcast: when it ran (seconds), when the same programme ran next, and whether it ran more than once that day. */
    static final class On {
        final long from, to, next, day; final boolean twice, again, night; final String text;
        /** @param again it had been on before, so its day says nothing, @param text what the schedule says about it, @param zone seconds the clock here is ahead */
        On(long from, long to, long next, boolean twice, boolean again, String text, long zone) { this.from = from; this.to = to; this.next = next; this.twice = twice; this.again = again; this.text = norm(text); day = day(from, zone); night = Math.floorMod(from + zone, 86400L) < 5 * 3600; }
        /** What runs before five in the morning belongs to the evening before. */
        static long day(long from, long zone) { return Math.floorDiv(from + zone - 5 * 3600, 86400L); }
    }
    /** One line of the schedule, among those of the same show. */
    static final class Cast {
        final long from, to; final String rest, text; final boolean again;
        /** @param text what the schedule says about it; reruns are marked there, or in the name */
        Cast(Air a, String text, long from, long to) { this.from = from; this.to = to; rest = a.rest; this.text = text == null ? "" : text; again = AGAIN.matcher(a.raw).find() || RERUN.matcher(this.text).find(); }
    }
    /** @param same all broadcasts of this show that are known */
    static On on(Cast c, List<Cast> same, long zone) {
        Cast o = c;
        // the morning rerun of a show without a name of its own is the evening before
        if (c.again && c.rest.isEmpty()) {
            Cast p = null;
            for (Cast x : same) if (!x.again && x.from < c.from && c.from - x.from < 30 * 3600 && (p == null || x.from > p.from)) p = x;
            if (p != null && about(c.text).equals(about(p.text))) o = p;
        }
        long next = Long.MAX_VALUE;
        boolean twice = false;
        for (Cast x : same) {
            if (x.from == o.from || x.again) continue;
            if (x.from > o.from) next = Math.min(next, x.from);
            twice |= On.day(x.from, zone) == On.day(o.from, zone);
        }
        return new On(o.from, o.to, next, twice, o.again, o.text, zone);
    }
    /** What it is about, without the notes behind it on subtitles, live and rerun. */
    private static String about(String s) { return norm(s.split("\\s(?=כ['׳]\\s)|ש\\.\\s?ח|שידור (חי|חוזר)")[0]); }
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

    /** The name of a show that carries the date of one of its episodes, without it. */
    static String undated(String s) {
        if (day(s) == 0) return s;
        String t = D2.matcher(D1.matcher(s).replaceAll(" ")).replaceAll(" ").replaceAll("ה?תו?כנית המלאה", " ").replaceAll("\\s+", " ").replaceAll("^[\\s|\\-–:]+|[\\s|\\-–:]+$", "");
        return t.isEmpty() ? s : t;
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

    private static final Pattern NEWS = Pattern.compile("חדשות|מהדור|מבזק|היום שהיה|העולם היום|העולם הבוקר|אקטואליה"), AGAIN = Pattern.compile("\\(ש\\.?\\s?ח\\.?\\)|שידור חוזר"), RERUN = Pattern.compile("(?<![\\p{L}.])ש\\.\\s?ח(?!\\p{L})|שידור חוזר");
    /** New ones every few days: what was said last week is no stand-in for today. */
    private static boolean topical(List<Ep> l) {
        List<Long> d = new ArrayList<>();
        for (Ep e : l) { long x = e.day > 0 ? e.day : e.since / 86400; if (x > 0) d.add(x); }
        if (d.size() < 6) return false;
        Collections.sort(d);
        List<Long> g = new ArrayList<>();
        for (int i = Math.max(1, d.size() - 30); i < d.size(); i++) g.add(d.get(i) - d.get(i - 1));
        Collections.sort(g);
        return g.get(g.size() / 2) <= 4;
    }

    /**
     * The place of the episode that was broadcast, or -1 when there is any doubt: the wrong one is worse than none.
     * @param fit how well the name of the show fits
     */
    static int episode(Air a, On t, int fit, List<Ep> l) {
        List<String> want = tokens(a.rest);
        int letters = 0, last = -1;
        for (String w : want) letters += w.length();
        Set<Integer> seasons = new HashSet<>();
        for (Ep e : l) seasons.add(e.season);
        boolean loose = fit <= LOOSE, news = NEWS.matcher(a.name).find(), daily = topical(l);
        List<Integer> can = new ArrayList<>(), by = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Ep e = l.get(i);
            if (a.part > 0 && e.part > 0 && a.part != e.part) continue;
            if (a.season > 0 && e.season > 0 && e.season < 100 && a.season != e.season) continue;
            // something from after the broadcast cannot have been the broadcast
            if (e.day > t.day + 1) continue;
            // one with a date belongs to that day, unless it is a numbered one, which may run again any time
            if (e.day == 0 || e.day == t.day && !t.again || e.part > 0 && (a.part > 0 || e.counted || !daily && !loose)) can.add(i);
            if (t.again) continue;
            // after midnight one archive writes the evening's date and another the new one: something else has to tell
            if (t.night && e.day > 0) { if ((e.day == t.day || e.day == t.day + 1) && (told(e, t) || e.since >= t.from - 1800 && e.since < t.to + 12 * 3600)) by.add(i); continue; }
            if (t.twice && e.since == 0) continue;
            if (e.day > 0 ? e.day == t.day : e.since > 0 && e.since >= t.from - 1800 && e.since < Math.min(t.to + 6 * 3600, t.next)) by.add(i);
        }
        // by its day: one episode, one broadcast; a name that only resembles this one is another show, unless it counts its episodes like a series
        if (by.size() == 1 && (!loose || l.get(by.get(0)).counted)) return by.get(0);
        if (!by.isEmpty()) { int i = title(want, letters, loose, by, l); if (i >= 0) return i; }
        // news are of their day or they are nothing
        if (news) return -1;
        // by its number; when both sides also give it a name, the names must have something in common
        if (a.part > 0 && !loose) {
            int n = 0;
            for (int i : can) {
                Ep e = l.get(i);
                if (e.part != a.part || a.season > 0 && e.season != a.season && seasons.size() > 1) continue;
                float n1 = same(want, e.text);
                if (letters >= 4 && !e.own.isEmpty() && n1 < .3f || daily && n1 < .6f) continue;
                n++; last = i;
            }
            if (n == 1) return last;
        }
        return a.host() ? -1 : title(want, letters, loose || daily, can, l);
    }
    /** The schedule speaks of what this episode is called after, a guest mostly. */
    private static boolean told(Ep e, On t) {
        int n = 0;
        for (String w : e.own) n += w.length();
        return n >= 4 && same(e.own, t.text) >= .8f;
    }
    /** By what it is called, if only one is called that. */
    private static int title(List<String> want, int letters, boolean loose, List<Integer> in, List<Ep> l) {
        if (letters < (loose ? 9 : 5)) return -1;
        float top = 0, next = 0;
        int best = -1;
        for (int i : in) {
            float n = same(want, l.get(i).title);
            if (n < .5f && letters >= 12) n = same(want, l.get(i).text) * .9f;
            if (n > top) { next = top; top = n; best = i; } else if (n > next) next = n;
        }
        return top >= (loose ? .9f : .8f) && top - next > .15f ? best : -1;
    }
}
