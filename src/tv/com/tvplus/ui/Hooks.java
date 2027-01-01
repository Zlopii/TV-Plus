// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.model.Video;

/** The only doors between the original code and the new screens. A failure here always leaves the original usable. */
public final class Hooks {
    private static boolean home;
    static void log(Throwable e) { Log.w("TVPlusUI", e); }
    static void log(String s) { Log.i("TVPlusUI", s); }
    static String str(int id) { return (cur != null ? cur : U.app).getString(id); }
    static Activity cur;

    /** A list, details or search screen has been created. */
    public static void screen(Fragment f) {
        try {
            FragmentActivity a = f.getActivity();
            if (a == null) return;
            cur = a;
            if (com.example.idan.box.Utils.getCureentActivity() == null) com.example.idan.box.Utils.setCureentActivity(a);
            U.init(a);
            if (!guard(a)) return;
            Host h = Host.of(f);
            if (h == null) return;
            ViewGroup root = a.findViewById(android.R.id.content);
            Stage old = stage(a);
            if (old != null) { old.end(); root.removeView(old); }
            Stage s = new Stage(a, h);
            s.setTag("tvplus-ui");
            root.addView(s, new ViewGroup.LayoutParams(-1, -1));
            if (f.getView() != null) f.getView().setVisibility(View.GONE);
            for (int i = 0; i < root.getChildCount(); i++) if (root.getChildAt(i) != s) root.getChildAt(i).setVisibility(View.GONE);
            if (h.type == Host.HOME) { home = true; Auto.home(a); }
            if (h.type == Host.SEARCH) {
                // its hidden microphone button would take the remote away from the keyboard
                if (f.getView() instanceof ViewGroup) ((ViewGroup) f.getView()).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
            s.begin();
        } catch (Throwable e) {
            log(e);
            try {
                ViewGroup root = f.getActivity().findViewById(android.R.id.content);
                Stage s = stage(f.getActivity());
                if (s != null) root.removeView(s);
                if (f.getView() != null) f.getView().setVisibility(View.VISIBLE);
                if (f instanceof com.example.idan.box.ui.MainFragment) home = false;
            } catch (Throwable x) { log(x); }
        }
    }

    private static Boolean usable;
    /** After two crashes of the new screens within a minute, the next start shows the original ones instead. */
    private static boolean guard(Activity a) {
        if (usable != null) return usable;
        final android.content.SharedPreferences p = a.getApplicationContext().getSharedPreferences("tvplus_ui", 0);
        usable = p.getInt("crashes", 0) < 2;
        if (!usable) p.edit().putInt("crashes", 0).apply();
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                if (Log.getStackTraceString(e).contains("com.tvplus.ui")) {
                    long now = System.currentTimeMillis();
                    int n = now - p.getLong("at", 0) < 60000 ? p.getInt("crashes", 0) + 1 : 1;
                    p.edit().putInt("crashes", n).putLong("at", now).commit();
                }
            } catch (Throwable ignored) { }
            if (old != null) old.uncaughtException(t, e);
        });
        new Handler(Looper.getMainLooper()).postDelayed(() -> p.edit().putInt("crashes", 0).apply(), 60000);
        return usable;
    }

    static Stage stage(Activity a) {
        if (a == null || a.getWindow() == null) return null;
        View v = a.getWindow().getDecorView().findViewWithTag("tvplus-ui");
        return v instanceof Stage ? (Stage) v : null;
    }

    static boolean watching(Activity a) { Stage s = stage(a); return s != null && s.watching(); }

    /** Before a stream goes to the player. True: it was a preview, nothing to play. */
    public static boolean play(Video v) {
        try { return Preview.caught(v); } catch (Throwable e) { log(e); return false; }
    }

    /** Loading sign. True: shown by the new screen, the original one is not needed. */
    public static boolean spinner(FragmentActivity a, int container, boolean on) {
        try {
            if (on && container == 0) return true;
            Stage s = stage(a);
            if (s == null) return false;
            new Handler(Looper.getMainLooper()).post(() -> s.busy(on));
            return true;
        } catch (Throwable e) { log(e); return false; }
    }

    /** Playlists: the original writes the file in the background and reads it at once, so the first opening came up empty. */
    public static boolean write(String text, java.io.File f) {
        if (text == null || !f.getName().contains(".m3u") && !f.getName().equals("myiptv.list")) return false;
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        java.io.File t = new java.io.File(f.getPath() + ".part");
        try (java.io.OutputStream o = new java.io.FileOutputStream(t)) { o.write(text.getBytes("UTF-8")); }
        catch (Throwable e) { log(e); return false; }
        return t.renameTo(f);
    }

    /** The original player has opened. */
    public static void player(Activity a, Fragment f) { try { Cover.put(a, f); } catch (Throwable e) { log(e); } }

    /** The original waits a second after playback; on the main thread that is a frozen screen. */
    public static void nap(long ms) { if (Looper.myLooper() != Looper.getMainLooper()) android.os.SystemClock.sleep(ms); }

    // ---- the list of watched items: one open database instead of a new one for every single episode ----

    private static android.database.sqlite.SQLiteDatabase db;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Runnable shut = () -> { synchronized (Hooks.class) { if (db != null) { db.releaseReference(); db = null; } } };

    public static android.content.Context context(android.content.Context c) { return c != null ? c : com.example.idan.box.Utils.getAppContext(); }

    /** Everyone who gets it also closes it, which only gives back their own hold. */
    public static synchronized android.database.sqlite.SQLiteDatabase db() {
        if (db == null || !db.isOpen()) return null;
        H.removeCallbacks(shut);
        H.postDelayed(shut, 2000);
        db.acquireReference();
        return db;
    }
    public static synchronized void keep(android.database.sqlite.SQLiteDatabase d) {
        if (d == null || db != null && db.isOpen()) return;
        d.acquireReference();
        db = d;
        H.removeCallbacks(shut);
        H.postDelayed(shut, 2000);
    }

    /** Colour of the sound bars; the original draws lots. */
    public static int bars(int i) { return U.ACC; }

    /** Short messages in the look of the app. */
    public static android.widget.Toast toast(android.content.Context c, CharSequence s, int length) {
        try {
            U.init(c);
            android.widget.TextView v = new android.widget.TextView(c);
            if (s != null && (s.toString().startsWith("Server was") || s.toString().startsWith("Nickname already"))) fresh = true;
            v.setText(Fix.plainly(s));
            v.setTextColor(U.INK);
            v.setTypeface(U.T[1]);
            v.setTextSize(0, U.px(28));
            v.setMaxWidth(U.px(1100));
            v.setLineSpacing(U.px(6), 1);
            v.setGravity(android.view.Gravity.CENTER);
            v.setPadding(U.px(44), U.px(26), U.px(44), U.px(28));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(U.HI);
            g.setCornerRadius(U.px(28));
            v.setBackground(g);
            android.widget.Toast t = new android.widget.Toast(c);
            t.setView(v);
            t.setDuration(length);
            t.setGravity(android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL, 0, U.px(90));
            return t;
        } catch (Throwable e) { log(e); return android.widget.Toast.makeText(c, s, length); }
    }
    public static android.widget.Toast toast(android.content.Context c, int s, int length) { return toast(c, c.getText(s), length); }

    /** A list of channels was added: the page under the form is read again. */
    static boolean fresh;

    /** Milliseconds since the app was started. */
    static long age() { return android.os.Build.VERSION.SDK_INT >= 24 ? android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() : 0; }

    /** A film still in the small window makes room for the next choice. */
    static void shutSmall() { Deck d = Deck.now; if (d != null && android.os.Build.VERSION.SDK_INT >= 24 && ((Activity) d.getContext()).isInPictureInPictureMode()) ((Activity) d.getContext()).finish(); }

    static boolean opened;
    /** The home window shows the opening picture until the new screen has faded in. */
    public static void decor(View v, int original) {
        int id = usable == Boolean.FALSE ? 0 : v.getResources().getIdentifier("tvp_open", "drawable", v.getContext().getPackageName());
        if (opened && home) v.setBackground(null); else if (opened || id == 0) v.setBackgroundColor(U.BG); else v.setBackgroundResource(id);
    }

    /** The original glues this file together line by line, copying all of it each time; as a single line it is read at once. */
    public static java.io.Reader one(java.io.Reader r) {
        StringBuilder b = new StringBuilder();
        char[] c = new char[8192];
        try { for (int n; (n = r.read(c)) > 0; ) for (int i = 0; i < n; i++) if (c[i] != '\n' && c[i] != '\r') b.append(c[i]); r.close(); }
        catch (java.io.IOException e) { log(e); }
        return new java.io.StringReader(b.toString());
    }

    /** Two failed lookups came back as the text "nullnull", so the original never reached its own fallback stream. */
    public static String found(String s) {
        if (s == null || !s.contains("http")) return null;
        while (s.startsWith("null")) s = s.substring(4);
        while (s.endsWith("null")) s = s.substring(0, s.length() - 4);
        return s;
    }

    /** The new home screen has no place in the old list to remember. */
    public static boolean home() { return home; }

    /** BACK in a login window also leaves the empty screen under it. */
    public static void dialog(android.app.Dialog d) {
        final Activity a = Fix.of(d.getContext());
        d.setOnCancelListener(x -> { if (a != null) a.finish(); });
    }

    /** The players' own question (go on from the last place?), in the look of the rest. */
    public static void ask(android.app.AlertDialog d) {
        style(d);
        Deck p = Deck.now;
        if (p != null && Fix.of(d.getContext()) == p.getContext()) p.question(d);
    }
    static void style(android.app.AlertDialog d) {
        try {
            U.init(d.getContext());
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(U.PANEL);
            g.setCornerRadius(U.px(28));
            d.setIcon(null);
            d.getWindow().setBackgroundDrawable(g);
            d.getWindow().setLayout(U.px(820), -2);
            android.widget.TextView top = d.findViewById(d.getContext().getResources().getIdentifier("alertTitle", "id", "android"));
            if (top != null) { top.getLayoutParams().width = -1; top.setTextDirection(U.rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR); top.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); top.setGravity(U.rtl ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT); }
            android.widget.TextView m = d.findViewById(android.R.id.message);
            if (m != null) {
                m.setTextSize(0, U.px(34));
                m.setTypeface(U.T[2]);
                m.setTextColor(U.INK);
                m.setGravity(android.view.Gravity.CENTER);
                m.setPadding(U.px(48), U.px(48), U.px(48), U.px(28));
            }
            ViewGroup bar = (ViewGroup) d.getButton(-1).getParent();
            bar.setMinimumHeight(U.px(116) + bar.getPaddingTop() + bar.getPaddingBottom());
            // the frame around the buttons must not take the focus from them
            for (android.view.ViewParent q = bar; q instanceof ViewGroup; q = q.getParent()) { ((ViewGroup) q).setFocusable(false); if (android.os.Build.VERSION.SDK_INT >= 26) ((ViewGroup) q).setDefaultFocusHighlightEnabled(false); }
            for (int i = 0; i < bar.getChildCount(); i++) if (!(bar.getChildAt(i) instanceof android.widget.Button)) bar.getChildAt(i).setVisibility(View.GONE);
            if (bar instanceof android.widget.LinearLayout) ((android.widget.LinearLayout) bar).setGravity(android.view.Gravity.CENTER);
            for (int i : new int[]{-1, -2, -3}) {
                android.widget.Button b = d.getButton(i);
                if (b == null || b.getVisibility() != View.VISIBLE) continue;
                android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable();
                for (int j = 0; j < 2; j++) {
                    android.graphics.drawable.GradientDrawable p = new android.graphics.drawable.GradientDrawable();
                    p.setCornerRadius(U.px(36));
                    p.setColor(j == 0 ? U.INK : 0x33ffffff);
                    s.addState(j == 0 ? new int[]{android.R.attr.state_focused} : new int[0], p);
                }
                b.setBackground(s);
                b.setStateListAnimator(null);
                b.setAllCaps(false);
                b.setTypeface(U.T[2]);
                b.setTextSize(0, U.px(28));
                b.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{U.DARK, U.INK}));
                b.setMinWidth(0);
                b.setMinimumWidth(U.px(200));
                b.setPadding(U.px(40), 0, U.px(40), 0);
                android.widget.LinearLayout.LayoutParams l = new android.widget.LinearLayout.LayoutParams(-2, U.px(72));
                l.setMargins(U.px(10), U.px(12), U.px(10), U.px(32));
                b.setLayoutParams(l);
            }
            Fix.focus(d, new java.util.ArrayList<>());
        } catch (Throwable e) { log(e); }
    }

    /** The original asks a DNS server on the web for everything, which knows no plain IP addresses (many IPTV lists) and may be down. */
    public static okhttp3.Dns dns(okhttp3.Dns d) {
        return host -> {
            if (host.matches("[0-9.]+") || host.indexOf(':') >= 0) return java.util.Collections.singletonList(java.net.InetAddress.getByName(host));
            try { return d.lookup(host); } catch (java.net.UnknownHostException e) { return okhttp3.Dns.SYSTEM.lookup(host); }
        };
    }

    /** The original asks whether BACK should offer to exit. */
    public static boolean header(boolean original) { return home || original; }

    /** A page that goes away takes its player along. */
    public static void gone(androidx.fragment.app.Fragment f) {
        try {
            java.lang.reflect.Field x = null;
            for (Class<?> c = f.getClass(); x == null && c != null; c = c.getSuperclass()) try { x = c.getDeclaredField("mPlayer"); } catch (NoSuchFieldException e) { }
            x.setAccessible(true);
            if (x.get(f) != null) f.getClass().getMethod("releasePlayer").invoke(f);
        } catch (Throwable e) { log(e); }
    }
}
