package com.tvplus.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.example.idan.box.model.Video;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.SimpleExoPlayer;

/** A film, an episode or a station that breaks off: waits for the connection, goes on at the same place, and says what is going on. */
final class Mend {
    interface Of { SimpleExoPlayer exo(); boolean begun(); Video video(); Activity act(); }

    /** What is said in the middle of the screen. */
    String note;
    boolean busy;
    private final Of o;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int tries;
    private long good;

    Mend(Of x) { o = x; }

    /** True: taken care of, the original has nothing to do. List: chosen inside the player from a list of channels, which stays open even if this one is dead. */
    boolean broke(ExoPlaybackException e, boolean list) {
        Video v = o.video();
        if (list && !o.begun() && v != null && Fix.online()) {
            int c = Fix.code(e);
            if ((c < 400 || c >= 500) && tries < 2) later(700L << tries++);
            else { busy = false; note = U.t("This channel is not answering right now", "הערוץ לא מגיב כרגע"); }
            return true;
        }
        // these two kinds of lists have their own repair in the original
        if (v == null || v.id == 282 || v.id == 199 || e.type != ExoPlaybackException.TYPE_SOURCE) return false;
        good = 0;
        if (!Fix.online()) { note = Fix.offline(); later(2000); return true; }
        int c = Fix.code(e);
        if (!o.begun()) {
            // nobody will find it on the second try; Cover says so
            if (c == 404 || c == 410) { o.act().finish(); return true; }
            return false;
        }
        // an address that has run out is asked for anew by the original
        if (tries >= 4 || c == 401 || c == 403) return false;
        later(700L << tries++);
        return true;
    }

    private void later(long ms) { busy = true; h.removeCallbacks(again); h.postDelayed(again, ms); }
    private final Runnable again = new Runnable() {
        @Override public void run() {
            SimpleExoPlayer p = o.exo();
            if (p == null || o.act().isFinishing()) return;
            if (!Fix.online()) { note = Fix.offline(); later(2000); return; }
            note = null;
            busy = false;
            p.retry();
        }
    };

    void look(boolean plays) {
        long now = SystemClock.elapsedRealtime();
        if (!plays) { good = 0; return; }
        note = null;
        if (good == 0) good = now; else if (now - good > 15000) tries = 0;
    }
    void end() { h.removeCallbacks(again); busy = false; note = null; tries = 0; }
    /** Play was pressed on a channel that has given up. */
    boolean push() { if (note == null || busy) return false; tries = 0; note = null; later(0); return true; }
}
