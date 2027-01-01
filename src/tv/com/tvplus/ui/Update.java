package com.tvplus.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import org.json.*;

/**
 * The update button beside the settings; Auto does the same once a day by itself. TV-Plus cannot take over the original app's file by itself: the project's robot rebuilds
 * TV-Plus from every new original (see docs/UPDATES.md) and publishes the result. This fetches and installs it, and says so when the
 * original is ahead and the new TV-Plus is not ready yet. Android itself refuses a file that is not signed with the same key.
 */
final class Update {
    private static final String ACTION = "com.tvplus.ui.INSTALL";
    private static Update now;
    private final Activity a;
    private final Handler h = new Handler(Looper.getMainLooper());
    private AlertDialog d;
    private volatile boolean stop;

    private Update(Activity a) { this.a = a; }

    static void open(Activity a) {
        if (now != null && now.d != null && now.d.isShowing()) return;
        now = new Update(a);
        now.check();
    }

    /** A version that Home has found by itself (Auto). */
    static void offer(Activity a, News n) {
        if (now != null && now.d != null && now.d.isShowing()) return;
        now = new Update(a);
        now.found(n);
    }

    static String mine(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Throwable e) { return "0"; } }

    /** 2.0.00 and 2.0.0 are the same; 1.10 is newer than 1.9. */
    static int compare(String x, String y) {
        String[] p = x.replaceAll("[^0-9.]", "").split("\\."), q = y.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(p.length, q.length); i++) {
            int m = i < p.length && !p[i].isEmpty() ? Integer.parseInt(p[i]) : 0, n = i < q.length && !q[i].isEmpty() ? Integer.parseInt(q[i]) : 0;
            if (m != n) return m < n ? -1 : 1;
        }
        return 0;
    }

    // ---- what is shown: always one window, its text and buttons change ----

    private void show(String text, String yes, Runnable go, String no) {
        h.post(() -> {
            if (a.isFinishing() || a.isDestroyed()) return;
            AlertDialog old = d;
            AlertDialog.Builder b = new AlertDialog.Builder(a).setMessage(U.rtl ? "\u200f" + text.replace("\n", "\n\u200f") : text);
            if (yes != null) b.setPositiveButton(yes, (x, i) -> { if (go != null) go.run(); });
            if (no != null) b.setNegativeButton(no, (x, i) -> stop = true);
            b.setOnCancelListener(x -> stop = true);
            d = b.create();
            d.setCanceledOnTouchOutside(false);
            d.show();
            Hooks.ask(d);
            android.widget.Button f = d.getButton(yes != null ? -1 : -2);
            if (f != null) f.requestFocus();
            if (old != null) old.dismiss();
        });
    }
    private void text(String s) { h.post(() -> { android.widget.TextView m = d == null ? null : (android.widget.TextView) d.findViewById(android.R.id.message); if (m != null) m.setText(s); }); }
    private void bad(String s, Runnable again) { if (!stop) show(s, U.t("Try again", "לנסות שוב"), again, U.t("Close", "סגירה")); }

    // ---- looking for a new version ----

    private void check() {
        stop = false;
        show(U.t("Checking for updates…", "בודק אם יש עדכון…"), null, null, U.t("Cancel", "ביטול"));
        new Thread(() -> {
            try {
                if (!Fix.online()) { bad(Fix.offline(), this::check); return; }
                News n = look(a);
                if (stop) return;
                String have = "TV-Plus " + n.mine;
                if (n.newer()) found(n);
                else if (n.own || n.orig != null) show(have + "\n\n" + (n.ahead() ? waiting(n.orig) : n.own ? U.t("You have the newest version.", "יש לך את הגרסה החדשה ביותר.") : U.t("No newer original to update from.", "אין גרסה חדשה של original לעדכן ממנה.")), U.t("OK", "אישור"), null, null);
                else bad(U.t("The version could not be checked right now.", "לא הצלחנו לבדוק את הגרסה כרגע."), this::check);
            } catch (Throwable e) {
                Hooks.log(e);
                bad(U.t("Could not check for updates. Is the internet connected?", "לא הצלחתי לבדוק אם יש עדכון. יש חיבור לאינטרנט?"), this::check);
            }
        }, "update").start();
    }

    private void found(News n) {
        show(U.t("TV-Plus " + n.v + " is ready", "TV-Plus " + n.v + " מוכנה") + "\n" + U.t("You have ", "מותקנת אצלך ") + n.mine + " · \u200e" + (n.size >> 20) + " MB\u200e", U.t("Update", "עדכון"), () -> fetch(n), U.t("Later", "אחר כך"));
    }

    /** What there is at the moment: our own newest release and the original's version number. */
    static final class News {
        String mine, orig, v, link, base = "";
        private String api, token;
        long size;
        /** False: this build has no place of its own to look. */
        boolean own;
        boolean newer() { return link != null && compare(v, mine) > 0; }
        boolean ahead() { return orig != null && compare(orig, base) > 0; }
    }

    static News look(Context a) throws Exception {
        News n = new News();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = a.getAssets().open("tvplus/update.json")) { copy(in, o, null); }
        JSONObject c = new JSONObject(o.toString("UTF-8"));
        String repo = c.optString("repo"), file = c.optString("file");
        n.token = c.optString("token"); n.base = c.optString("base"); n.api = c.optString("api", "https://api.github.com/");
        n.mine = mine(a); n.orig = original(); n.own = !repo.isEmpty();
        if (!n.own) return n;
        HttpURLConnection u = get(n, n.api + "repos/" + repo + "/releases/latest", "application/vnd.github+json");
        if (u.getResponseCode() == 404) { u.disconnect(); return n; }
        if (u.getResponseCode() != 200) throw new IOException("releases " + u.getResponseCode());
        o.reset();
        try (InputStream in = u.getInputStream()) { copy(in, o, null); }
        JSONObject r = new JSONObject(o.toString("UTF-8"));
        n.v = r.optString("tag_name").replaceFirst("^v", "");
        JSONArray l = r.optJSONArray("assets");
        for (int i = 0; l != null && i < l.length(); i++) if (file.equals(l.getJSONObject(i).optString("name"))) { n.link = l.getJSONObject(i).getString("url"); n.size = l.getJSONObject(i).optLong("size"); }
        return n;
    }

    private static String waiting(String v) { return U.t("original " + v + " is out. TV-Plus will offer it here once it has been adapted.", "יצאה original " + v + ". העדכון יופיע כאן אחרי שהוא יותאם ל-TV-Plus."); }

    /** Newest version of the original app, from the news it publishes itself. */
    private static String original() {
        try {
            String s = com.example.idan.box.Utils.getServerversion();
            HttpURLConnection u = (HttpURLConnection) new URL(com.example.idan.box.Utils.getUpdateVersionUrl()).openConnection();
            u.setConnectTimeout(6000); u.setReadTimeout(6000);
            try (InputStream in = u.getInputStream()) { ByteArrayOutputStream o = new ByteArrayOutputStream(); copy(in, o, null); s = o.toString("UTF-8"); } catch (Throwable e) { Hooks.log("version news " + e); }
            // the file is not strict JSON
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(?:dropVersion|telegramVersion)\"\\s*:\\s*\"([0-9.]+)\"").matcher(s == null ? "" : s);
            String best = null;
            while (m.find()) if (best == null || compare(m.group(1), best) > 0) best = m.group(1);
            return best;
        } catch (Throwable e) { Hooks.log(e); return null; }
    }

    private static HttpURLConnection get(News n, String at, String accept) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(at).openConnection();
        u.setConnectTimeout(10000); u.setReadTimeout(20000);
        u.setInstanceFollowRedirects(false);
        u.setRequestProperty("User-Agent", "TV-Plus");
        if (at.startsWith(n.api)) { u.setRequestProperty("Accept", accept); if (!n.token.isEmpty()) u.setRequestProperty("Authorization", "Bearer " + n.token); }
        return u;
    }

    interface Step { void done(long n) throws IOException; }
    private static void copy(InputStream in, OutputStream out, Step s) throws IOException {
        byte[] b = new byte[1 << 16];
        long all = 0;
        for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); all += n; if (s != null) s.done(all); }
    }

    // ---- downloading and installing ----

    /** Back from Android's page with the permission: the update goes on by itself. */
    private void wait(Runnable go, int seconds) {
        h.postDelayed(() -> {
            if (a.isFinishing() || a.isDestroyed() || seconds == 0 || d != null && d.isShowing()) return;
            if (a.hasWindowFocus() && a.getPackageManager().canRequestPackageInstalls()) go.run(); else wait(go, seconds - 1);
        }, 1000);
    }

    private void fetch(News n) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            show(U.t("Android first needs your permission: allow TV-Plus to install apps, then come back.", "קודם צריך אישור של אנדרואיד: לאפשר ל-TV-Plus להתקין אפליקציות, ואז לחזור לכאן."), U.t("Open settings", "פתיחת ההגדרות"), () -> {
                for (Intent i : new Intent[]{new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + a.getPackageName())), new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES"), new Intent("android.settings.SECURITY_SETTINGS"), new Intent("android.settings.SETTINGS")})
                    try { a.startActivity(i); wait(() -> fetch(n), 300); return; } catch (Throwable e) { Hooks.log("no page " + i.getAction()); }
            }, U.t("Cancel", "ביטול"));
            return;
        }
        stop = false;
        show(U.t("Downloading… 0%", "מוריד… 0%"), null, null, U.t("Cancel", "ביטול"));
        new Thread(() -> {
            try {
                final long[] seen = {-1};
                int id = load(a, n, x -> {
                    if (stop) throw new InterruptedIOException();
                    long k = n.size > 0 ? x * 100 / n.size : 0;
                    if (k != seen[0]) { seen[0] = k; text(U.t("Downloading… ", "מוריד… ") + k + "%"); }
                });
                text(Auto.quiet(a) ? U.t("Installing… TV-Plus will close. You can open it again right away.", "מתקין… TV-Plus תיסגר, ואפשר לפתוח אותה שוב מיד.") : U.t("Installing…", "מתקין…"));
                listen();
                commit(a, id, ACTION);
            } catch (Throwable e) {
                if (stop) return;
                Hooks.log(e);
                bad(U.t("The download did not finish.", "ההורדה לא הושלמה."), () -> fetch(n));
            }
        }, "update").start();
    }

    /** Downloads a version into an installation that only has to be confirmed; returns its number. */
    static int load(Context c, News n, Step step) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo s : pi.getMySessions()) try { pi.abandonSession(s.getSessionId()); } catch (Throwable ignored) { }
        HttpURLConnection u = get(n, n.link, "application/octet-stream");
        for (int i = 0; i < 5 && u.getResponseCode() / 100 == 3; i++) { String to = new URL(u.getURL(), u.getHeaderField("Location")).toString(); u.disconnect(); u = get(n, to, "*/*"); }
        if (u.getResponseCode() != 200) throw new IOException("file " + u.getResponseCode());
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(c.getPackageName());
        if (n.size > 0) p.setSize(n.size);
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int id = pi.createSession(p);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            final long[] got = {0};
            try (InputStream in = u.getInputStream(); OutputStream out = s.openWrite("tvplus", 0, n.size > 0 ? n.size : -1)) { copy(in, out, x -> { got[0] = x; step.done(x); }); s.fsync(out); }
            if (n.size > 0 && got[0] != n.size) throw new IOException("short file " + got[0] + " of " + n.size);
        } catch (Throwable e) { try { pi.abandonSession(id); } catch (Throwable ignored) { } throw e; }
        return id;
    }

    static void commit(Context c, int id, String answer) throws IOException {
        try (PackageInstaller.Session s = c.getPackageManager().getPackageInstaller().openSession(id)) {
            s.commit(PendingIntent.getBroadcast(c, id, new Intent(answer).setPackage(c.getPackageName()), Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000 : PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
        }
    }

    private static BroadcastReceiver ear;
    /** Android answers here: first with its own question, then with the result. After a success the app is closed and replaced. */
    private void listen() {
        final Context c = a.getApplicationContext();
        if (ear != null) try { c.unregisterReceiver(ear); } catch (Throwable ignored) { }
        ear = new BroadcastReceiver() {
            @SuppressWarnings("deprecation")
            @Override public void onReceive(Context x, Intent i) {
                int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                Hooks.log("install " + s + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    Intent q = i.getParcelableExtra(Intent.EXTRA_INTENT);
                    if (q != null) try { a.startActivity(q); } catch (Throwable e) { Hooks.log(e); }
                    return;
                }
                if (s == PackageInstaller.STATUS_FAILURE_ABORTED) { if (d != null) d.dismiss(); return; }
                if (s != PackageInstaller.STATUS_SUCCESS) show(s == PackageInstaller.STATUS_FAILURE_STORAGE ? U.t("Not enough free space for the update.", "אין מספיק מקום פנוי לעדכון.") : U.t("Android refused the update.", "אנדרואיד סירב להתקין את העדכון."), U.t("OK", "אישור"), null, null);
            }
        };
        if (Build.VERSION.SDK_INT >= 33) c.registerReceiver(ear, new IntentFilter(ACTION), 4 /* not exported */); else c.registerReceiver(ear, new IntentFilter(ACTION));
    }
}
