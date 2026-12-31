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
 * The update button beside the settings. TV-Plus cannot take over the original app's file by itself: the project's robot rebuilds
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
    private String repo = "", token = "", file = "", base = "", api = "";

    private Update(Activity a) { this.a = a; }

    static void open(Activity a) {
        if (now != null && now.d != null && now.d.isShowing()) return;
        now = new Update(a);
        now.check();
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
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                try (InputStream in = a.getAssets().open("tvplus/update.json")) { copy(in, o, null); }
                JSONObject c = new JSONObject(o.toString("UTF-8"));
                repo = c.optString("repo"); token = c.optString("token"); file = c.optString("file"); base = c.optString("base"); api = c.optString("api", "https://api.github.com/");
                String mine = mine(a), orig = original();
                boolean ahead = orig != null && compare(orig, base) > 0;
                String have = U.t("TV-Plus ", "TV-Plus ") + mine;
                if (repo.isEmpty()) {
                    if (stop) return;
                    if (orig == null) { bad(U.t("The version could not be checked right now.", "לא הצלחנו לבדוק את הגרסה כרגע."), this::check); return; }
                    show(ahead ? have + "\n\n" + waiting(orig) : have + "\n\n" + U.t("No newer original to update from.", "אין גרסה חדשה של original לעדכן ממנה."), U.t("OK", "אישור"), null, null);
                    return;
                }
                HttpURLConnection u = get(api + "repos/" + repo + "/releases/latest", "application/vnd.github+json");
                if (u.getResponseCode() == 404) { u.disconnect(); if (!stop) show(have + "\n\n" + (ahead ? waiting(orig) : U.t("You have the newest version.", "יש לך את הגרסה החדשה ביותר.")), U.t("OK", "אישור"), null, null); return; }
                if (u.getResponseCode() != 200) throw new IOException("releases " + u.getResponseCode());
                o.reset();
                try (InputStream in = u.getInputStream()) { copy(in, o, null); }
                JSONObject r = new JSONObject(o.toString("UTF-8"));
                String v = r.optString("tag_name").replaceFirst("^v", ""), link = null;
                long size = 0;
                JSONArray l = r.optJSONArray("assets");
                for (int i = 0; l != null && i < l.length(); i++) if (file.equals(l.getJSONObject(i).optString("name"))) { link = l.getJSONObject(i).getString("url"); size = l.getJSONObject(i).optLong("size"); }
                if (stop) return;
                if (link == null || compare(v, mine) <= 0) { show(have + "\n\n" + (ahead ? waiting(orig) : U.t("You have the newest version.", "יש לך את הגרסה החדשה ביותר.")), U.t("OK", "אישור"), null, null); return; }
                final String at = link; final long n = size;
                show(U.t("TV-Plus " + v + " is ready", "TV-Plus " + v + " מוכנה") + "\n" + U.t("You have ", "מותקנת אצלך ") + mine + " · \u200e" + (n >> 20) + " MB\u200e", U.t("Update", "עדכון"), () -> fetch(at, n, v), U.t("Later", "אחר כך"));
            } catch (Throwable e) {
                Hooks.log(e);
                bad(U.t("Could not check for updates. Is the internet connected?", "לא הצלחתי לבדוק אם יש עדכון. יש חיבור לאינטרנט?"), this::check);
            }
        }, "update").start();
    }

    private static String waiting(String v) { return U.t("original " + v + " is out. TV-Plus will offer it here once it has been adapted.", "יצאה original " + v + ". העדכון יופיע כאן אחרי שהוא יותאם ל-TV-Plus."); }

    /** Newest version of the original app, from the news it publishes itself. */
    private String original() {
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

    private HttpURLConnection get(String at, String accept) throws IOException {
        HttpURLConnection u = (HttpURLConnection) new URL(at).openConnection();
        u.setConnectTimeout(10000); u.setReadTimeout(20000);
        u.setInstanceFollowRedirects(false);
        u.setRequestProperty("User-Agent", "TV-Plus");
        if (at.startsWith(api)) { u.setRequestProperty("Accept", accept); if (!token.isEmpty()) u.setRequestProperty("Authorization", "Bearer " + token); }
        return u;
    }

    private interface Step { void done(long n) throws IOException; }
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

    private void fetch(String link, long size, String v) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            show(U.t("Android first needs your permission: allow TV-Plus to install apps, then come back.", "קודם צריך אישור של אנדרואיד: לאפשר ל-TV-Plus להתקין אפליקציות, ואז לחזור לכאן."), U.t("Open settings", "פתיחת ההגדרות"), () -> {
                for (Intent i : new Intent[]{new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + a.getPackageName())), new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES"), new Intent("android.settings.SECURITY_SETTINGS"), new Intent("android.settings.SETTINGS")})
                    try { a.startActivity(i); wait(() -> fetch(link, size, v), 300); return; } catch (Throwable e) { Hooks.log("no page " + i.getAction()); }
            }, U.t("Cancel", "ביטול"));
            return;
        }
        stop = false;
        show(U.t("Downloading… 0%", "מוריד… 0%"), null, null, U.t("Cancel", "ביטול"));
        new Thread(() -> {
            PackageInstaller pi = a.getPackageManager().getPackageInstaller();
            int id = -1;
            try {
                for (PackageInstaller.SessionInfo s : pi.getMySessions()) try { pi.abandonSession(s.getSessionId()); } catch (Throwable ignored) { }
                HttpURLConnection u = get(link, "application/octet-stream");
                for (int i = 0; i < 5 && u.getResponseCode() / 100 == 3; i++) { String to = new URL(u.getURL(), u.getHeaderField("Location")).toString(); u.disconnect(); u = get(to, "*/*"); }
                if (u.getResponseCode() != 200) throw new IOException("file " + u.getResponseCode());
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(a.getPackageName());
                if (size > 0) p.setSize(size);
                id = pi.createSession(p);
                try (PackageInstaller.Session s = pi.openSession(id)) {
                    final long[] seen = {-1, 0};
                    try (InputStream in = u.getInputStream(); OutputStream out = s.openWrite("tvplus", 0, size > 0 ? size : -1)) {
                        copy(in, out, n -> {
                            if (stop) throw new InterruptedIOException();
                            seen[1] = n;
                            long k = size > 0 ? n * 100 / size : 0;
                            if (k != seen[0]) { seen[0] = k; text(U.t("Downloading… ", "מוריד… ") + k + "%"); }
                        });
                        s.fsync(out);
                    }
                    if (size > 0 && seen[1] != size) throw new IOException("short file " + seen[1] + " of " + size);
                    text(U.t("Installing…", "מתקין…"));
                    listen();
                    PendingIntent done = PendingIntent.getBroadcast(a, id, new Intent(ACTION).setPackage(a.getPackageName()), Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000 : PendingIntent.FLAG_UPDATE_CURRENT);
                    s.commit(done.getIntentSender());
                }
            } catch (Throwable e) {
                if (id >= 0) try { pi.abandonSession(id); } catch (Throwable ignored) { }
                if (stop) return;
                Hooks.log(e);
                bad(U.t("The download did not finish.", "ההורדה לא הושלמה."), () -> fetch(link, size, v));
            }
        }, "update").start();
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
