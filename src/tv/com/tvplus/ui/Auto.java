package com.tvplus.ui;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageInstaller;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * New versions without anyone asking for them. Once a day Android wakes this up, also when the app is closed: it fetches the newest
 * TV-Plus and installs it while nobody uses the app. Android 12 and newer do that without a question once the user has allowed TV-Plus
 * to install apps. Everywhere else, and when Android has kept the job from running, Home asks once a day instead.
 */
public final class Auto extends JobService {
    private static final int ID = 745201;
    private static final long HOUR = 3600000, DAY = 24 * HOUR;
    private static final String DONE = "com.tvplus.ui.QUIET";
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final Set<Activity> seen = Collections.newSetFromMap(new WeakHashMap<>());
    private static long left;
    private static boolean set, asking;
    private volatile boolean stop;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("tvplus_update", 0); }

    /** Since Android 12 an app may replace itself, if the user has let it install apps. */
    static boolean quiet(Context c) { return Build.VERSION.SDK_INT >= 31 && c.getPackageManager().canRequestPackageInstalls(); }

    // ---- is someone using the app? ----

    /** Home has opened. */
    static void home(Activity a) {
        try {
            seen.add(a);
            if (!set) {
                set = true;
                a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    @Override public void onActivityStarted(Activity x) { seen.add(x); }
                    @Override public void onActivityStopped(Activity x) { seen.remove(x); left = SystemClock.elapsedRealtime(); }
                    @Override public void onActivityDestroyed(Activity x) { seen.remove(x); }
                    @Override public void onActivityCreated(Activity x, Bundle b) { }
                    @Override public void onActivityResumed(Activity x) { }
                    @Override public void onActivityPaused(Activity x) { }
                    @Override public void onActivitySaveInstanceState(Activity x, Bundle b) { }
                });
                plan(a.getApplicationContext());
            }
            java.lang.ref.WeakReference<Activity> w = new java.lang.ref.WeakReference<>(a);
            H.postDelayed(new Runnable() {
                @Override public void run() {
                    Activity x = w.get();
                    if (x == null || x.isFinishing() || x.isDestroyed()) return;
                    boolean free = x.hasWindowFocus() && !Hooks.watching(x);
                    if (free) ask(x);
                    H.postDelayed(this, free ? HOUR : 60000);
                }
            }, 8000);
        } catch (Throwable e) { Hooks.log(e); }
    }

    /** Also for a while after leaving: a film may be running in another player that gets it from this app. */
    private static boolean busy() {
        if (!seen.isEmpty() || left > 0 && SystemClock.elapsedRealtime() - left < 3 * HOUR) return true;
        try { return Deck.now != null && Deck.now.playing(); } catch (Throwable e) { return false; }
    }

    private static void plan(Context c) {
        JobScheduler s = (JobScheduler) c.getSystemService(JOB_SCHEDULER_SERVICE);
        if (s.getPendingJob(ID) != null) return;
        s.schedule(new JobInfo.Builder(ID, new ComponentName(c, Auto.class)).setPeriodic(DAY).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).setBackoffCriteria(HOUR, JobInfo.BACKOFF_POLICY_LINEAR).build());
    }

    // ---- once a day, in the background ----

    @Override public boolean onStartJob(JobParameters p) {
        if (!quiet(this)) return false;
        new Thread(() -> {
            boolean again = true;
            try { again = work(); } catch (Throwable e) { Hooks.log(e); }
            if (!stop) jobFinished(p, again);
        }, "auto-update").start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { stop = true; return true; }

    private boolean inUse() { boolean[] b = {true}; CountDownLatch l = new CountDownLatch(1); H.post(() -> { b[0] = busy(); l.countDown(); }); try { l.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { return true; } return b[0]; }

    /** True: try again later. */
    private boolean work() throws Exception {
        if (inUse()) { Hooks.log("auto: in use"); return true; }
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        SharedPreferences p = prefs(this);
        Update.News n = Update.look(this);
        Hooks.log("auto: have " + n.mine + ", newest " + n.v);
        p.edit().putLong("looked", System.currentTimeMillis()).apply();
        if (!n.newer()) return false;
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        int id = p.getInt("id", -1);
        // fetched earlier, but the app was in use then
        if (!n.v.equals(p.getString("v", "")) || id < 0 || pi.getSessionInfo(id) == null) {
            id = Update.load(this, n, x -> { if (stop) throw new java.io.InterruptedIOException(); });
            p.edit().putInt("id", id).putString("v", n.v).apply();
        }
        if (stop || inUse()) return true;
        p.edit().remove("id").remove("v").apply();
        CountDownLatch l = new CountDownLatch(1);
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                Hooks.log("auto: install " + s + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                // Android wants a person for this one (or refused): Home will ask
                if (s != PackageInstaller.STATUS_SUCCESS) { p.edit().putBoolean("ask", true).apply(); if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) try { pi.abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)); } catch (Throwable e) { Hooks.log(e); } }
                l.countDown();
            }
        };
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(r, new IntentFilter(DONE), 4 /* not exported */); else registerReceiver(r, new IntentFilter(DONE));
        try { Update.commit(this, id, DONE); l.await(3, TimeUnit.MINUTES); } finally { unregisterReceiver(r); }
        return false;
    }

    // ---- otherwise: a question on Home, once a day ----

    private static void ask(Activity a) {
        SharedPreferences p = prefs(a);
        long now = System.currentTimeMillis(), asked = p.getLong("asked", 0), looked = p.getLong("looked", 0), first = p.getLong("first", 0);
        if (first == 0) p.edit().putLong("first", first = now).apply();
        if (asking || now - asked < DAY && now >= asked) return;
        // the background job does it; only if that has not worked for two days
        if (quiet(a) && !p.getBoolean("ask", false) && now - Math.max(looked, first) < 2 * DAY) return;
        asking = true;
        new Thread(() -> {
            try {
                Update.News n = Update.look(a);
                H.post(() -> {
                    if (n.newer() && (!a.hasWindowFocus() || Hooks.watching(a) || a.isFinishing())) return;   // the next look is soon enough
                    p.edit().putLong("asked", System.currentTimeMillis()).remove("ask").apply();
                    if (n.newer()) Update.offer(a, n);
                });
            } catch (Throwable e) { Hooks.log("auto: " + e); }
            asking = false;
        }, "auto-look").start();
    }
}
