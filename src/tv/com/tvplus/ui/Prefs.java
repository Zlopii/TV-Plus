// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.*;
import com.tvplus.gen.R;
import java.util.*;

/**
 * What the settings offer. The options are the original's own, read from its settings page while it lies unseen underneath, so one that
 * a new version brings along appears by itself. They are sorted into a few plain sections; the app's own are under Personalization.
 */
@SuppressWarnings("deprecation")
final class Prefs {
    static final int GO = 0, SWITCH = 1, PICK = 2, MANY = 3, TEXT = 4;

    static final class I {
        int kind;
        String title = "", sub = "", value = "", icon;
        boolean on, off;
        /** One of the sections of Home. */
        boolean home;
        Preference p;
        Runnable act;
    }
    static final class S {
        final String key, title, icon, about;
        final List<I> items = new ArrayList<>();
        S(String k, String t, String i, String a) { key = k; title = t; icon = i; about = a; }
    }
    /** One choice out of a list. */
    static final class C { String text, value; boolean on; }

    // ---- the sections of Home ---------------------------------------------

    /** What Home had to offer when it was built last: key, name, icon. */
    static final List<String[]> HOME = new ArrayList<>();
    private static SharedPreferences store() { return U.app.getSharedPreferences("tvplus_ui", 0); }
    private static Set<String> gone;
    static synchronized boolean hidden(String k) {
        if (gone == null) gone = new HashSet<>(store().getStringSet("hidden", Collections.emptySet()));
        return gone.contains(k);
    }
    static synchronized void hide(String k, boolean on) {
        if (hidden(k) == on) return;
        if (on) gone.add(k); else gone.remove(k);
        store().edit().putStringSet("hidden", new HashSet<>(gone)).apply();
    }

    // ---- reading ----------------------------------------------------------

    /** The original's page, once it is there. */
    static PreferenceFragment page(Activity a) {
        try {
            android.app.Fragment f = a.getFragmentManager().findFragmentById(R.id.settingsFragment);
            if (f == null || f.getView() == null) return null;
            android.app.FragmentManager m = f.getChildFragmentManager();
            m.executePendingTransactions();
            return look(m, f.getView());
        } catch (Throwable e) { Hooks.log(e); return null; }
    }
    /** The list stands in some place inside the page; which one changes with the version. */
    private static PreferenceFragment look(android.app.FragmentManager m, android.view.View v) {
        android.app.Fragment f = v.getId() == android.view.View.NO_ID ? null : m.findFragmentById(v.getId());
        if (f instanceof PreferenceFragment && ((PreferenceFragment) f).getPreferenceScreen() != null) return (PreferenceFragment) f;
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { PreferenceFragment p = look(m, ((android.view.ViewGroup) v).getChildAt(i)); if (p != null) return p; }
        return null;
    }

    static List<S> read(Activity a, PreferenceFragment f) {
        Map<String, S> all = new LinkedHashMap<>();
        S mine = new S("mine", U.t("Personalization", "התאמה אישית"), "heart", U.t("Clock, logos, and what appears on Home", "שעון, לוגואים, ומה יופיע במסך הבית"));
        for (String[] c : HOME) {
            I i = new I();
            i.kind = SWITCH;
            i.home = true;
            i.title = c[1];
            i.icon = c[2];
            i.on = !hidden(c[0]);
            i.act = () -> hide(c[0], !hidden(c[0]));
            mine.items.add(i);
        }
        I clock = new I();
        clock.kind = SWITCH;
        clock.title = U.t("12-hour clock", "שעון 12 שעות");
        clock.icon = "clock";
        clock.on = Clock.half();
        clock.sub = U.t("All times in the app: ", "כל השעות באפליקציה: ") + "\u200e" + (clock.on ? "5:26 PM" : "17:26") + "\u200e";
        clock.act = () -> Clock.half(!Clock.half());
        mine.items.add(0, clock);
        I color = new I();
        color.kind = SWITCH;
        color.title = U.t("Logos in colour", "לוגואים בצבע");
        color.icon = "palette";
        color.on = !U.plain();
        color.sub = U.t("Channels and radio stations in their own colours", "ערוצים ותחנות רדיו בצבעים שלהם");
        color.act = () -> U.plain(!U.plain());
        mine.items.add(1, color);
        all.put("acc", new S("acc", U.t("Accounts and sources", "חשבונות ומקורות"), "plus", ""));
        all.put("play", new S("play", U.t("Watching and search", "צפייה וחיפוש"), "play", ""));
        all.put("mine", mine);
        all.put("kids", new S("kids", U.t("Parental control", "בקרת הורים"), "kids", ""));
        all.put("save", new S("save", U.t("Backup", "גיבוי ושחזור"), "back", ""));
        S info = new S("info", U.t("Updates and help", "עדכונים ועזרה"), "help", "");
        I up = new I();
        up.title = U.t("Check for updates", "בדיקת עדכונים");
        up.sub = "TV-Plus " + Update.mine(a);
        up.icon = "down";
        up.act = () -> Update.open(a);
        info.items.add(up);
        if (f != null) try { walk(a, f.getPreferenceScreen(), null, all); } catch (Throwable e) { Hooks.log(e); }
        List<S> out = new ArrayList<>();
        for (S s : all.values()) if (!s.items.isEmpty()) out.add(s);
        S log = all.get("info");
        if (log != null) { out.remove(log); info.items.addAll(log.items); }
        out.add(info);
        return out;
    }

    private static void walk(Activity a, PreferenceGroup g, String group, Map<String, S> all) {
        for (int n = 0; n < g.getPreferenceCount(); n++) {
            Preference p = g.getPreference(n);
            // it would send a report to the maker of the original
            if (!p.isVisible() || String.valueOf(p.getKey()).toLowerCase(Locale.US).contains("sendlog")) continue;
            if (p instanceof PreferenceGroup) { walk(a, (PreferenceGroup) p, p.getTitle() == null ? group : p.getTitle().toString(), all); continue; }
            I i = item(p);
            if (i == null) continue;
            String k = String.valueOf(p.getKey()).toLowerCase(Locale.US), s = section(k);
            // the row of installed apps is one of the sections of Home
            if (k.equals("external_app")) { i.icon = "apps"; i.home = true; i.title = text(a.getString(R.string.EXTERNAL_APPLICATIONS_CATEGORY)); }
            // the original only offers to leave, even to somebody who is not signed in
            if (k.equals("telemedia_disconnect") && !"YES".equals(a.getSharedPreferences("TELEMEDIA_LOGIN", 0).getString("ACTIVATE", "NO"))) {
                i.title = U.t("Connect Telegram", "חיבור Telegram");
                i.sub = "";
                i.act = () -> a.startActivity(new android.content.Intent(a, com.example.idan.box.Tasks.Vod.Telegram.TelegramLoginActivity.class));
            }
            if (s == null) { s = "+" + group; if (!all.containsKey(s)) all.put(s, new S(s, group == null ? U.t("More", "עוד") : text(group), "set", "")); }
            if (s.equals("info") && !all.containsKey("info")) all.put("info", new S("info", "", null, ""));
            all.get(s).items.add(i);
        }
    }

    /** Where an option belongs; null for one that is not known yet: it gets a section with the name the original gave it. */
    private static String section(String k) {
        if (k.equals("external_app")) return "mine";
        if (k.startsWith("tor") || k.startsWith("rd_") || k.contains("trakt") || k.contains("telemedia") || k.contains("iptv") || k.contains("sdarot")) return "acc";
        if (k.contains("player") || k.contains("tmdb") || k.contains("search") || k.contains("subtitle")) return "play";
        if (k.contains("adult")) return "kids";
        if (k.contains("backup") || k.contains("restore") || k.equals("note_preference")) return "save";
        return null;
    }

    private static String text(CharSequence s) { return s == null ? "" : M.clean(s.toString()).replace(" ,", ", ").replace(",  ", ", ").trim(); }

    private static I item(Preference p) {
        I i = new I();
        i.p = p;
        i.title = text(p.getTitle());
        i.sub = text(p.getSummary());
        i.off = !p.isEnabled();
        if (p instanceof TwoStatePreference) { i.kind = SWITCH; i.on = ((TwoStatePreference) p).isChecked(); }
        else if (p instanceof DialogPreference) {
            i.kind = p instanceof MultiSelectListPreference ? MANY : p instanceof ListPreference ? PICK : GO;
            // the original writes the chosen value over the title
            String name = text(((DialogPreference) p).getDialogTitle()), t = i.title;
            if (!name.isEmpty() && !name.equals(t)) { i.title = name; i.value = t.contains(" : ") ? t.substring(t.lastIndexOf(" : ") + 3) : t; }
            else if (i.kind == PICK) i.value = text(((ListPreference) p).getEntry());
            else if (i.kind == MANY) { StringBuilder b = new StringBuilder(); for (C c : choices(i)) if (c.on) b.append(b.length() > 0 ? ", " : "").append(c.text); i.value = b.toString(); }
        }
        if (!p.isSelectable()) { i.kind = TEXT; if (i.sub.isEmpty()) i.sub = i.title; }
        return i.title.isEmpty() && i.sub.isEmpty() ? null : i;
    }

    // ---- changing ---------------------------------------------------------

    /** What a press on the option does in the original. */
    static void press(I i) {
        if (i.off) return;
        if (i.act != null) { i.act.run(); return; }
        if (i.p != null) i.p.performClick();
    }

    static List<C> choices(I i) {
        List<C> l = new ArrayList<>();
        CharSequence[] e, v;
        Set<String> on = new HashSet<>();
        if (i.p instanceof ListPreference) { ListPreference p = (ListPreference) i.p; e = p.getEntries(); v = p.getEntryValues(); if (p.getValue() != null) on.add(p.getValue()); }
        else if (i.p instanceof MultiSelectListPreference) { MultiSelectListPreference p = (MultiSelectListPreference) i.p; e = p.getEntries(); v = p.getEntryValues(); on.addAll(p.getValues()); }
        else return l;
        for (int n = 0; e != null && v != null && n < Math.min(e.length, v.length); n++) {
            C c = new C();
            c.text = text(e[n]);
            c.value = v[n].toString();
            c.on = on.contains(c.value);
            l.add(c);
        }
        return l;
    }

    static void choose(PreferenceFragment f, I i, C c) {
        // here the original gets ready to hear about the change
        f.onPreferenceTreeClick(i.p);
        if (i.p instanceof ListPreference) { if (i.p.callChangeListener(c.value)) ((ListPreference) i.p).setValue(c.value); }
        else {
            MultiSelectListPreference p = (MultiSelectListPreference) i.p;
            Set<String> s = new HashSet<>(p.getValues());
            if (!s.remove(c.value)) s.add(c.value);
            if (p.callChangeListener(s)) p.setValues(s);
        }
    }
}
