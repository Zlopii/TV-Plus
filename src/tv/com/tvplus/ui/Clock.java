// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import java.text.SimpleDateFormat;
import java.util.*;

/** Every time of day that is shown goes through here: 17:26, or 5:26 PM when that is chosen in the settings. */
final class Clock {
    private Clock() { }
    private static Boolean half;
    private static android.content.SharedPreferences store() { return U.app.getSharedPreferences("tvplus_ui", 0); }
    static boolean half() { if (half == null) half = store().getBoolean("clock12", false); return half; }
    static void half(boolean on) { half = on; store().edit().putBoolean("clock12", on).apply(); }

    /** For calculating and for span(): always 24 hours. */
    static String raw(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms)); }
    static String at(long ms) { return text(raw(ms)); }
    static String now() { return at(System.currentTimeMillis()); }

    /** The number alone, and AM or PM alone (empty with 24 hours). */
    static String number(String t) { if (!half()) return t; int h = Integer.parseInt(t.substring(0, 2)); return (h % 12 == 0 ? 12 : h % 12) + t.substring(2, 5); }
    static String part(String t) { return !half() ? "" : Integer.parseInt(t.substring(0, 2)) < 12 ? "AM" : "PM"; }
    private static boolean time(String t) { return t != null && t.matches("\\d\\d:\\d\\d"); }

    static String text(String t) { return !time(t) || !half() ? t : "\u2066" + number(t) + "\u00a0" + part(t) + "\u2069"; }
    /** From when to when; AM or PM is said once if it is the same. */
    static String span(String a, String b) {
        if (!half() || !time(a) || !time(b)) return a + " - " + b;
        return number(a) + (part(a).equals(part(b)) ? "" : "\u00a0" + part(a)) + " - " + number(b) + "\u00a0" + part(b);
    }
}
