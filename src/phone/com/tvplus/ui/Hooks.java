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
            bars(a, true);
            a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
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
            Flow.pages(a);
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

    /** A list of channels was added: the page under the form is read again. */
    static boolean fresh;

    /** Milliseconds since the app was started. */
    static long age() { return android.os.Build.VERSION.SDK_INT >= 24 ? android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime() : 0; }


    /** Short messages in the look of the app. */
    public static android.widget.Toast toast(android.content.Context c, CharSequence s, int length) {
        try {
            U.init(c);
            android.widget.TextView v = new android.widget.TextView(c);
            if (s != null && (s.toString().startsWith("Server was") || s.toString().startsWith("Nickname already"))) fresh = true;
            v.setText(word(Fix.plainly(s)));
            v.setTextColor(U.INK);
            v.setTypeface(U.T[1]);
            v.setTextSize(0, U.px(14.5f));
            v.setMaxWidth(U.px(320));
            v.setLineSpacing(U.px(3), 1);
            v.setGravity(android.view.Gravity.CENTER);
            v.setPadding(U.px(20), U.px(12), U.px(20), U.px(13));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(U.HI);
            g.setCornerRadius(U.px(22));
            v.setBackground(g);
            android.widget.Toast t = new android.widget.Toast(c);
            t.setView(v);
            t.setDuration(length);
            t.setGravity(android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL, 0, U.px(96));
            return t;
        } catch (Throwable e) { log(e); return android.widget.Toast.makeText(c, s, length); }
    }
    public static android.widget.Toast toast(android.content.Context c, int s, int length) { return toast(c, c.getText(s), length); }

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
            U.way(d.getWindow().getDecorView());
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(U.PANEL);
            g.setCornerRadius(U.px(22));
            d.setIcon(null);
            android.widget.TextView top = d.findViewById(d.getContext().getResources().getIdentifier("alertTitle", "id", "android"));
            if (top != null) { top.getLayoutParams().width = -1; top.setTextDirection(U.rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR); top.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); top.setGravity(android.view.Gravity.START); }
            d.getWindow().setBackgroundDrawable(g);
            d.getWindow().setLayout(U.px(328), -2);
            android.widget.TextView m = d.findViewById(android.R.id.message);
            if (m != null) {
                m.setTextSize(0, U.px(17));
                m.setTypeface(U.T[2]);
                m.setTextColor(U.INK);
                m.setGravity(android.view.Gravity.CENTER);
                m.setPadding(U.px(24), U.px(26), U.px(24), U.px(16));
            }
            ViewGroup bar = (ViewGroup) d.getButton(-1).getParent();
            bar.setMinimumHeight(U.px(76) + bar.getPaddingTop() + bar.getPaddingBottom());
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
                    p.setCornerRadius(U.px(24));
                    p.setColor(j == 0 || i == -1 ? U.INK : 0x33ffffff);
                    s.addState(j == 0 ? new int[]{android.R.attr.state_focused} : new int[0], p);
                }
                b.setBackground(s);
                b.setStateListAnimator(null);
                b.setAllCaps(false);
                b.setTypeface(U.T[2]);
                b.setTextSize(0, U.px(15));
                b.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{U.DARK, i == -1 ? U.DARK : U.INK}));
                b.setMinWidth(0);
                b.setMinimumWidth(U.px(120));
                b.setPadding(U.px(18), 0, U.px(18), 0);
                android.widget.LinearLayout.LayoutParams l = new android.widget.LinearLayout.LayoutParams(-2, U.px(48));
                l.setMargins(U.px(6), U.px(6), U.px(6), U.px(22));
                b.setLayoutParams(l);
            }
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

    /** How a page is opened: with the movement of Flow where there is one, otherwise as the original does it. */
    public static android.os.Bundle way(androidx.core.app.ActivityOptionsCompat o) { return o == null || Flow.on() ? null : o.toBundle(); }

    // ---- login forms ------------------------------------------------------

    private static final String[][] WORDS = {
            {"Server was added to list...", "הרשימה נוספה"}, {"Server was update in list...", "הרשימה עודכנה"}, {"Nickname already exist ...  ", "כבר יש רשימה בשם הזה"}, {"This source already define ...  ", "הכתובת הזאת כבר נמצאת ברשימה"},
            {"Enter iptv name and address :", "שם לבחירתך וכתובת של רשימת ערוצים (M3U)"}, {"Ok", "הוספה"}, {"Cancel", "ביטול"}, {"name", "שם"}, {"https://", "כתובת, למשל https://…"}, {"QR סריקת", "סריקת QR"},
            {"הזן את הקוד אשר התקבל בטלגרם :", "הקוד שהגיע אליך בטלגרם"}, {"שלח קוד שוב", "קוד חדש"}, {"הזן את הסיסמה לאימות דו-שלבי :", "הסיסמה שלך לאימות דו-שלבי"}};
    /** The original is partly English in the middle of Hebrew. */
    private static CharSequence word(CharSequence s) { if (U.he && s != null && s.toString().matches(".*הטלפון.*972.*")) return "מספר הטלפון שלך בטלגרם"; if (s != null) s = s.toString().replaceAll(" \\(\\d+ ספרות\\)", ""); if (U.he && s != null) for (String[] w : WORDS) if (w[0].contentEquals(s)) return w[1]; return Fix.word(s); }

    /** The original's login windows for phones: proper fields, the right keyboard, and a way back. */
    public static android.app.AlertDialog form(android.app.AlertDialog.Builder b) {
        final android.app.AlertDialog d = b.show();
        final Activity a = Fix.of(b.getContext());
        // BACK leaves the empty screen under the window too
        d.setOnCancelListener(x -> { if (a != null) a.finish(); });
        form(d);
        return d;
    }
    /** One of these windows that is already open. */
    public static void form(android.app.AlertDialog d) {
        try {
            U.init(d.getContext());
            U.way(d.getWindow().getDecorView());
            d.setCanceledOnTouchOutside(false);
            ask(d);
            android.widget.TextView m = d.findViewById(android.R.id.message);
            final java.util.regex.Matcher count = java.util.regex.Pattern.compile("\\((\\d+) ספרות").matcher(m == null ? "" : m.getText());
            final int long1 = count.find() ? Integer.parseInt(count.group(1)) : 0;
            if (m != null) { m.setText(word(m.getText())); m.setTypeface(U.T[0]); m.setTextSize(0, U.px(14.5f)); m.setTextColor(U.SOFT); m.setGravity(android.view.Gravity.START); m.setPadding(U.px(24), U.px(6), U.px(24), U.px(8)); }
            int n = 0;
            for (int i : new int[]{-1, -2, -3}) { android.widget.Button x = d.getButton(i); if (x != null && x.getVisibility() == View.VISIBLE) { x.setText(word(x.getText())); n++; } }
            if (n > 2) for (int i : new int[]{-1, -2, -3}) { android.widget.Button x = d.getButton(i); x.setMinimumWidth(U.px(82)); x.setPadding(U.px(10), 0, U.px(10), 0); ((ViewGroup.MarginLayoutParams) x.getLayoutParams()).setMargins(U.px(4), U.px(6), U.px(4), U.px(22)); }
            final java.util.List<android.widget.EditText> all = new java.util.ArrayList<>();
            fields(d.getWindow().getDecorView(), all);
            if (all.isEmpty()) return;
            final android.widget.Button ok = d.getButton(-1);
            final boolean list = all.size() == 2, tel = !list && all.get(0).getInputType() == 0 || !list && m != null && m.getText().toString().contains(U.he ? "מספר" : "972");
            final int digits = list || tel ? 0 : (all.get(0).getInputType() & 15) == 1 ? -1 : 1;
            Runnable check = () -> {
                String x = all.get(all.size() - 1).getText().toString().trim();
                boolean good = list ? all.get(0).length() > 0 && x.length() > 6 && x.indexOf('.') > 0 && x.indexOf(' ') < 0 : tel ? x.replaceAll("[^0-9]", "").length() >= 10 : digits > 0 ? long1 > 0 ? x.length() == long1 : x.length() >= 4 && x.length() <= 8 : x.length() > 1;
                ok.setEnabled(good);
                ok.setAlpha(good ? 1 : .4f);
            };
            for (int i = 0; i < all.size(); i++) {
                final android.widget.EditText e = all.get(i);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setColor(U.HI);
                g.setCornerRadius(U.px(12));
                e.setBackground(g);
                e.setTypeface(U.T[1]);
                e.setTextSize(0, U.px(16));
                e.setTextColor(U.INK);
                e.setHintTextColor(U.DIM);
                e.setPadding(U.px(14), U.px(13), U.px(14), U.px(13));
                e.setHint(word(e.getHint()));
                boolean last = i == all.size() - 1;
                if (list && last) { e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); e.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL); }
                else if (list) e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
                else if (tel) { e.setInputType(android.text.InputType.TYPE_CLASS_PHONE); e.setTextDirection(View.TEXT_DIRECTION_LTR); e.setText("+972 "); e.setSelection(5); }
                else if (digits > 0) { e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); e.setGravity(android.view.Gravity.CENTER); e.setLetterSpacing(.4f); }
                else { e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setTypeface(U.T[1]); }
                e.setSingleLine(true);
                if (!list && digits == -1) e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
                e.setImeOptions(last ? android.view.inputmethod.EditorInfo.IME_ACTION_DONE : android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);
                Fix.next(e, last ? ok : all.get(i + 1));
                ViewGroup.MarginLayoutParams l = (ViewGroup.MarginLayoutParams) e.getLayoutParams();
                l.width = -1;
                l.setMargins(U.px(20), U.px(6), U.px(20), U.px(last ? 10 : 4));
                e.setLayoutParams(l);
                e.addTextChangedListener(new android.text.TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence x, int s, int n, int k) { }
                    @Override public void onTextChanged(CharSequence x, int s, int n, int k) { }
                    @Override public void afterTextChanged(android.text.Editable x) {
                        // 052… behind the country code
                        if (tel && x.toString().startsWith("+972 0")) { x.delete(5, 6); return; }
                        check.run();
                    }
                });
            }
            if (list && all.get(1).length() > 0) ok.setText(U.t("Save", "שמירה"));
            // an address without its beginning is completed
            if (list) ok.setOnTouchListener((v, e) -> { android.widget.EditText u = all.get(1); String x = u.getText().toString().trim(); if (e.getAction() == 0 && ok.isEnabled()) u.setText(x.matches("(?i)https?://.*") ? x : "http://" + x); return false; });
            check.run();
            all.get(0).requestFocus();
            d.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            // the keyboard only comes once the window has the focus
            for (int ms : new int[]{250, 700}) all.get(0).postDelayed(() -> { if (!d.isShowing()) return; if (d.getCurrentFocus() == null) all.get(0).requestFocus(); android.view.inputmethod.InputMethodManager k = (android.view.inputmethod.InputMethodManager) U.app.getSystemService(android.content.Context.INPUT_METHOD_SERVICE); k.showSoftInput(d.getCurrentFocus() != null ? d.getCurrentFocus() : all.get(0), 0); }, ms);
        } catch (Throwable e) { log(e); }
    }
    private static void fields(View v, java.util.List<android.widget.EditText> l) {
        if (v instanceof android.widget.EditText) l.add((android.widget.EditText) v);
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) fields(((ViewGroup) v).getChildAt(i), l);
    }

    // ---- what only a phone needs ------------------------------------------

    /** Clock and battery stay on pages and go while a picture fills the screen. */
    @SuppressWarnings("deprecation")
    static void bars(Activity a, boolean on) {
        android.view.Window w = a.getWindow();
        w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(android.os.Build.VERSION.SDK_INT >= 26 ? 0 : 0x66000000);
        if (android.os.Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); }
        if (android.os.Build.VERSION.SDK_INT >= 28) { android.view.WindowManager.LayoutParams p = w.getAttributes(); p.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; w.setAttributes(p); }
        w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!on) f |= View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        w.getDecorView().setSystemUiVisibility(f);
    }

    private static boolean radio(Activity a) {
        try {
            Video v = a.getIntent().getParcelableExtra(com.example.idan.box.ui.VideoDetailsActivity.VIDEO);
            return v != null && ("radio".equals(v.module) || "mp3".equalsIgnoreCase(v.tag) || "music".equals(v.module) && !"youtube".equals(v.tag));
        } catch (Throwable e) { return false; }
    }
    private static boolean player(Activity a) { String n = a.getClass().getName(); return n.contains(".Players.") || n.endsWith("YoutubeTrailer") || n.endsWith("DownloaderServer") || n.contains(".Webview."); }
    private static final java.util.WeakHashMap<Activity, Boolean> UP = new java.util.WeakHashMap<>();
    static boolean upright(Activity a) { Boolean b = UP.get(a); return b != null && b; }
    static void stand(Activity a, boolean up) {
        UP.put(a, up);
        a.setRequestedOrientation(up ? U.big(a) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }
    /** The original asks for a lying screen everywhere; here only pictures that fill it do. */
    public static void turn(Activity a, int original) { try { turn(a); } catch (Throwable e) { log(e); } }
    static void turn(Activity a) { stand(a, !player(a) || radio(a)); }

    static boolean canSmall(Activity a) { return android.os.Build.VERSION.SDK_INT >= 26 && a.getPackageManager().hasSystemFeature("android.software.picture_in_picture"); }
    private static android.app.PictureInPictureParams.Builder form(float x) {
        x = Math.max(.45f, Math.min(2.35f, x));
        android.app.PictureInPictureParams.Builder b = new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(Math.round(x * 1000), 1000));
        // one button in the small window: pause or go on
        String act = U.app.getPackageName() + ".TOGGLE";
        if (!listens) {
            listens = true;
            android.content.BroadcastReceiver r = new android.content.BroadcastReceiver() { @Override public void onReceive(android.content.Context c, android.content.Intent i) { try { pressed(); } catch (Throwable e) { log(e); } } };
            if (android.os.Build.VERSION.SDK_INT >= 33) U.app.registerReceiver(r, new android.content.IntentFilter(act), 4); else U.app.registerReceiver(r, new android.content.IntentFilter(act));
        }
        boolean plays = Live.now != null ? Live.now.playing() : Deck.now != null && Deck.now.playing();
        String t = plays ? U.t("Pause", "השהיה") : U.t("Play", "ניגון");
        return b.setActions(java.util.Collections.singletonList(new android.app.RemoteAction(android.graphics.drawable.Icon.createWithResource("android", plays ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play), t, t,
                android.app.PendingIntent.getBroadcast(U.app, 9, new android.content.Intent(act).setPackage(U.app.getPackageName()), android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE))));
    }
    private static boolean listens;
    private static void pressed() { if (Live.now != null) Live.now.toggle(); else if (Deck.now != null) Deck.now.toggle(); }
    /** A film still in the small window makes room for the next choice. */
    static void shutSmall() { Deck d = Deck.now; if (d != null && android.os.Build.VERSION.SDK_INT >= 24 && ((Activity) d.getContext()).isInPictureInPictureMode()) ((Activity) d.getContext()).finish(); }
    static void small(Activity a, float x) {
        try { com.example.idan.box.Classes.WebapiSingleton.isInPicInPic = true; if (!a.enterPictureInPictureMode(form(x).build())) com.example.idan.box.Classes.WebapiSingleton.isInPicInPic = false; }
        catch (Throwable e) { com.example.idan.box.Classes.WebapiSingleton.isInPicInPic = false; log(e); }
    }
    private static float last = 16 / 9f;
    private static boolean auto;
    /** Going to the home screen of the phone while something runs leaves it in a small window. */
    static void auto(Activity a, boolean on, float x) {
        last = x;
        auto = on;
        try { if (canSmall(a)) { android.app.PictureInPictureParams.Builder b = form(x); if (android.os.Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(on); a.setPictureInPictureParams(b.build()); } } catch (Throwable e) { log(e); }
    }
    public static void left(Activity a) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 31 || !canSmall(a)) return;
            Deck d = Deck.now;
            if (watching(a) && Live.now != null && Live.now.playing() || d != null && d.getContext() == a && d.seen() && d.playing()) small(a, last);
        } catch (Throwable e) { log(e); }
    }

    /** The original stops everything when the app leaves the screen. Radio plays on, and a film on its way into the small window does not stop. */
    public static boolean keep(Object o, int what) {
        try {
            final Activity a = o instanceof Activity ? (Activity) o : ((Fragment) o).getActivity();
            Deck d = Deck.now;
            if (a == null || a.isFinishing() || d == null || d.getContext() != a) return false;
            if (what == 0) {
                if (d.sounds()) { kept = true; return true; }
                if (auto && d.seen() && android.os.Build.VERSION.SDK_INT >= 31 && d.playing()) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> { if (!a.isInPictureInPictureMode() && !a.hasWindowFocus() && !a.isFinishing() && d.playing()) d.toggle(); }, 900);
                    return true;
                }
                return false;
            }
            if (what == 1) {
                // the small window was closed with its cross: that is the end of the film
                if (kept || !d.seen() || d.dismissed()) return kept;
                d.hold();
                return kept = true;
            }
            // back on the screen: the running player is taken as it is
            boolean k = kept;
            kept = false;
            if (k) d.unhold();
            return k;
        } catch (Throwable e) { log(e); return false; }
    }
    static boolean kept;

    /** A player that was kept while the app was out of sight ends with its page. */
    public static void gone(Fragment f) {
        try {
            java.lang.reflect.Field x = null;
            for (Class<?> c = f.getClass(); x == null && c != null; c = c.getSuperclass()) try { x = c.getDeclaredField("mPlayer"); } catch (NoSuchFieldException e) { }
            x.setAccessible(true);
            if (x.get(f) == null) return;
            kept = false;
            f.getClass().getMethod("releasePlayer").invoke(f);
        } catch (Throwable e) { log(e); }
    }
}
