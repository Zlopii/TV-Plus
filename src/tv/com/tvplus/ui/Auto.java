// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.app.Activity;
import android.app.job.JobScheduler;
import android.content.*;
import android.os.*;
import java.lang.ref.WeakReference;

/**
 * Once a day Home asks the repository of TV-Plus whether there is a new version, and if there is, offers it. Nothing is downloaded or
 * installed before someone says so; after "later" the question comes back the next day.
 */
final class Auto {
    private Auto() { }
    private static final long HOUR = 3600_000L;
    /** A little less than a day: someone who switches on at the same time every evening is not to be skipped every other time. */
    private static final long DAY = 20 * HOUR;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static boolean asking;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tvplus_update", 0); }

    /** Since Android 12 an app may replace itself without Android asking a second time, if the user has let it install apps. */
    static boolean quiet(Context c) { return Build.VERSION.SDK_INT >= 31 && c.getPackageManager().canRequestPackageInstalls(); }

    /** Home has opened. */
    static void home(Activity a) {
        // up to 2.3.0 a job of the system did this, and installed by itself
        try { ((JobScheduler) a.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(745201); } catch (Throwable e) { Hooks.log(e); }
        WeakReference<Activity> w = new WeakReference<>(a);
        H.postDelayed(new Runnable() {
            @Override public void run() {
                Activity x = w.get();
                if (x == null || x.isFinishing() || x.isDestroyed()) return;
                boolean free = free(x);
                if (free) ask(x);
                // not while something is playing; and a box may stay on for weeks
                H.postDelayed(this, free ? HOUR : 60_000);
            }
        }, 6000);
    }
    private static boolean free(Activity a) { return a.hasWindowFocus() && !Hooks.watching(a); }

    private static void ask(Activity a) {
        SharedPreferences p = prefs(a);
        long ago = System.currentTimeMillis() - p.getLong("asked", 0);
        if (asking || ago >= 0 && ago < DAY || !Fix.online()) return;
        asking = true;
        new Thread(() -> {
            try {
                Update.News n = Update.look(a);
                Hooks.log("update: have " + n.mine + ", newest " + n.v);
                H.post(() -> {
                    if (n.newer() && (!free(a) || a.isFinishing() || a.isDestroyed())) return;   // the next look is soon enough
                    p.edit().putLong("asked", System.currentTimeMillis()).apply();
                    if (n.newer()) Update.offer(a, n);
                });
            } catch (Throwable e) { Hooks.log("update: " + e); }   // no answer: again in an hour, or when Home opens the next time
            H.post(() -> asking = false);
        }, "update-look").start();
    }
}
