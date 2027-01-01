// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import androidx.fragment.app.FragmentActivity;
import com.example.idan.box.Classes.WebapiSingleton;
import com.example.idan.box.Tasks.LiveTv.MAKO_Channels;
import com.example.idan.box.Tasks.LiveTv.playChannelStreams;
import com.example.idan.box.Utils;
import com.example.idan.box.model.Video;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.common.util.Util;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.*;
import okhttp3.OkHttpClient;

/**
 * The streams of the home screen.
 * "main" is the channel being looked at: muted behind the menus, and the very same player with sound once the menus are gone.
 * "side" quietly takes the pictures for the other channel cards, one after the other.
 * A channel's address is found by the app's own code and caught on its way to the player (see Hooks.play).
 */
final class Preview {
    interface Out {
        void frame(String key);
        void live(String key, boolean on);
        void waiting(boolean on);
        void failed(String key);
        void ratio(float a);
    }

    private static final String MARK = "tvpv:";
    private static final long FRESH = 10 * 60_000;
    /** Older than this a picture says nothing about a channel any more. Until then it stands in for the new one that is on its way. */
    private static final long OLD = 3 * 24 * 3600_000L;
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(20 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final HashMap<String, Long> FAILED = new HashMap<>();
    private static Preview on;
    private static OkHttpClient http;
    private static long userAt;

    private final FragmentActivity a;
    private final Out out;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final AudioManager am;
    final Slot main, side;
    private List<Video> all = new ArrayList<>();
    private Video focus;
    private boolean stopped = true, full, soon;
    private ValueAnimator vol;

    Preview(FragmentActivity a, SurfaceView sv, TextureView tv, Out out) {
        this.a = a;
        this.out = out;
        am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        main = new Slot(sv);
        side = new Slot(tv);
    }

    // ---- pictures ---------------------------------------------------------

    static void forget() { MEM.evictAll(); }

    private static File file(String k) { return new File(U.app.getCacheDir(), "live/" + k + ".jpg"); }

    static Bitmap frame(String k) {
        if (k == null) return null;
        Bitmap b = MEM.get(k);
        if (b == null) {
            File f = file(k);
            if (f.exists() && System.currentTimeMillis() - f.lastModified() < OLD) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                b = BitmapFactory.decodeFile(f.getPath(), o);
                if (b != null) MEM.put(k, b);
            }
        }
        return b;
    }

    /** All pictures of the last days come into memory while the opening screen is up; reading one takes longer than drawing it. */
    private static boolean warm;
    static void warm(Context c) {
        if (warm) return;
        warm = true;
        if (U.app == null) U.app = c;
        Thread t = new Thread(() -> {
            try {
                File[] l = new File(U.app.getCacheDir(), "live").listFiles();
                if (l == null) return;
                Arrays.sort(l, (p, q) -> Long.compare(q.lastModified(), p.lastModified()));
                for (int i = 0; i < Math.min(40, l.length); i++) if (l[i].getName().endsWith(".jpg")) frame(l[i].getName().replace(".jpg", ""));
            } catch (Throwable e) { Hooks.log(e); }
        }, "frames");
        t.start();
    }

    private static boolean black(Bitmap b) {
        long n = 0;
        int c = 0;
        for (int y = 15; y < b.getHeight(); y += 30) for (int x = 15; x < b.getWidth(); x += 30) {
            int p = b.getPixel(x, y);
            n += Color.red(p) + Color.green(p) + Color.blue(p);
            c++;
        }
        return n / c < 24;
    }

    private static void save(String k, Bitmap b) {
        android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(() -> {
            File f = file(k), t = new File(f.getPath() + ".tmp");
            f.getParentFile().mkdirs();
            try (FileOutputStream o = new FileOutputStream(t)) { b.compress(Bitmap.CompressFormat.JPEG, 82, o); }
            catch (Throwable e) { Hooks.log(e); return; }
            t.renameTo(f);
        });
    }

    // ---- what the screen asks for -----------------------------------------

    /** Called for every stream the app is about to play. True when it was ours. */
    static boolean caught(Video v) {
        Preview p = on;
        if (v != null && v.packageId != null && v.packageId.startsWith(MARK)) {
            String k = v.packageId.substring(MARK.length());
            if (p != null) p.h.post(() -> (k.startsWith("m") ? p.main : p.side).resolved(k, v));
            return true;
        }
        if (v == null || v.videoUrl == null || v.videoUrl.isEmpty() || v.videoUrl.equals("null")) {
            Slot s = p == null ? null : p.main.resolving ? p.main : p.side.resolving ? p.side : null;
            if (s != null && SystemClock.elapsedRealtime() - userAt > 15000) { p.h.post(s.giveUp); return true; }
        }
        return false;
    }

    static void userClick() { userAt = SystemClock.elapsedRealtime(); if (on != null) on.pause(); }

    /** Pictures for the cards wait until nobody is pressing keys. */
    void touched() { if (!full && !stopped) next(1500); }

    void channels(List<Video> l) { all = l; if (!stopped && side.cur == null) next(1500); }

    void start() { if (!stopped) return; stopped = false; on = this; next(1500); }

    /** A click that opened nothing must not leave the pictures frozen. */
    void resumeSoon(View v) { h.postDelayed(() -> { if (v.hasWindowFocus() && stopped) start(); }, 20000); }

    void pause() { if (full) return; halt(); }
    void halt() { stopped = true; soon = false; h.removeCallbacksAndMessages(null); side.close(); main.close(); if (full) focusAudio(false); full = false; }
    void end() { halt(); if (on == this) on = null; }

    /** The focused channel plays in the background after a short rest; null when focus is elsewhere. */
    void focus(Video v) {
        if (full || (v != null && focus != null && M.key(v).equals(M.key(focus)) && (main.cur != null || soon))) return;
        focus = v;
        if (stopped) return;
        h.removeCallbacks(goLive);
        soon = false;
        if (main.cur != null && (v == null || !M.key(v).equals(main.key))) main.close();
        if (v != null) { soon = true; h.postDelayed(goLive, 450); }
    }

    private final Runnable goLive = new Runnable() {
        @Override public void run() {
            soon = false;
            if (!stopped && !full && focus != null && !Fix.online()) { soon = true; h.postDelayed(this, 3000); return; }
            if (stopped || full || focus == null || paid() || failed(M.key(focus)) || M.key(focus).equals(main.key)) return;
            if (side.resolving) { soon = true; h.postDelayed(this, 250); return; }
            main.open(focus);
        }
    };

    /** On mobile data nothing moves by itself: only the cards get a still picture, now and then. */
    private boolean paid() { if (!U.PHONE) return false; try { return ((android.net.ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE)).isActiveNetworkMetered(); } catch (Throwable e) { return false; } }

    /** Where a channel was left: its key, the clock time (0: live) and whether it was paused. */
    static final class Place { String key; long at; boolean paused; }
    Place place() {
        if (!full || main.player == null || !main.first) return null;
        long[] s = span();
        Place p = new Place();
        p.key = main.key;
        p.paused = !main.player.getPlayWhenReady();
        p.at = s != null && s[1] - s[2] > 20000 ? s[2] : 0;
        return p;
    }
    /** After the screen was off: the same place, and still paused if it was. */
    void play(Video v, Place p) {
        play(v);
        if (p == null || !p.key.equals(M.key(v))) return;
        want = p.at;
        rest = p.paused;
    }

    /** The menus are leaving: same stream, now with sound. */
    void play(Video v) {
        userAt = 0;
        rest = false;
        h.removeCallbacks(again);
        waited = 0;
        stopped = false;
        on = this;
        full = true;
        focus = v;
        h.removeCallbacks(goLive);
        soon = false;
        h.removeCallbacks(step);
        side.close();
        focusAudio(true);
        FAILED.remove(M.key(v));
        if (M.key(v).equals(main.key) && main.cur != null) {
            if (main.first) out.live(main.key, true); else out.waiting(true);
            sound(1);
            return;
        }
        main.tries = 0;
        began = SystemClock.elapsedRealtime();
        want = 0;
        out.waiting(true);
        main.open(v);
    }

    /** The menus are back over the running picture. */
    void unplay() {
        if (!full) return;
        full = false;
        h.removeCallbacks(again);
        focusAudio(false);
        sound(0);
        if (main.player != null) {
            // Home shows what is on now
            long[] s = span();
            if (s != null && s[1] - s[2] > 20000 || !main.player.getPlayWhenReady()) main.player.seekToDefaultPosition();
            main.player.setPlayWhenReady(true);
        }
        next(2500);
    }

    boolean playing() { return main.player != null && main.player.getPlayWhenReady(); }
    void toggle() {
        if (main.player == null) { if (full && focus != null && !main.resolving) play(focus); return; }
        boolean go = !main.player.getPlayWhenReady();
        // goes on where it was left, unless the station has dropped that part by now
        if (go && (span() == null || main.player.getCurrentPosition() < 5000)) main.player.seekToDefaultPosition();
        main.player.setPlayWhenReady(go);
    }

    // ---- going back in time -----------------------------------------------

    private static final long LEAST = 3 * 60_000;
    private final Timeline.Window win = new Timeline.Window();
    private long want, wanted, began;
    private boolean rest;
    private int waited;
    /** A channel that is gone is asked for again and again, quietly, as long as it is looked at. */
    private final Runnable again = new Runnable() {
        @Override public void run() {
            if (!full || stopped || focus == null || main.cur != null) return;
            if (!Fix.online()) { h.postDelayed(this, 2500); return; }
            main.tries = 6;
            main.open(focus);
        }
    };

    /** What the station still offers, as clock times: its beginning, the live edge and the place being watched. Null when there is nothing to go back to. */
    long[] span() { return span(main); }
    private long[] span(Slot s) {
        ExoPlayer p = s.player;
        if (p == null) return null;
        Timeline t = p.getCurrentTimeline();
        if (t.isEmpty()) return null;
        t.getWindow(p.getCurrentWindowIndex(), win);
        long d = win.getDurationMs(), live = win.getDefaultPositionMs(), now = System.currentTimeMillis();
        if (!win.isSeekable || !win.isDynamic || d == C.TIME_UNSET || d < LEAST) return null;
        long a = win.windowStartTimeMs;
        // some stations put a wrong clock into the stream
        if (a == C.TIME_UNSET || Math.abs(a + d - now) > 5 * 60_000) a = now - d;
        return new long[]{a, a + live, a + Math.max(0, Math.min(live, p.getCurrentPosition()))};
    }

    /** To a clock time; anything close to now means live. */
    void seek(long wall) {
        long[] s = span();
        if (s == null) return;
        if (wall >= s[1] - 8000) main.player.seekToDefaultPosition();
        // the oldest seconds are about to be dropped
        else main.player.seekTo(Math.max(12000, wall - s[0]));
    }
    void live() { if (main.player != null) { main.player.seekToDefaultPosition(); main.player.setPlayWhenReady(true); } }

    private void sound(float to) {
        if (vol != null) vol.cancel();
        ExoPlayer p = main.player;
        if (p == null) return;
        // pulling out the headphones stops the sound
        p.setHandleAudioBecomingNoisy(to > 0);
        vol = ValueAnimator.ofFloat(p.getVolume(), to);
        vol.setDuration(to > 0 ? 450 : 250);
        vol.addUpdateListener(x -> { if (main.player == p) p.setVolume((float) x.getAnimatedValue()); });
        vol.start();
    }

    private final AudioManager.OnAudioFocusChangeListener ear = c -> heard(c);
    private void heard(int c) { h.post(() -> {
        if (!full || main.player == null) return;
        if (c == AudioManager.AUDIOFOCUS_LOSS) main.player.setPlayWhenReady(false);
        else sound(c == AudioManager.AUDIOFOCUS_GAIN ? 1 : c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ? .2f : 0);
    }); }
    private void focusAudio(boolean take) {
        try {
            if (take) am.requestAudioFocus(ear, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            else am.abandonAudioFocus(ear);
        } catch (Throwable e) { Hooks.log(e); }
    }

    /** The connection is back: what failed meanwhile gets another chance. */
    void back() { FAILED.clear(); if (stopped || full) return; next(300); if (focus != null && main.cur == null) { soon = true; h.removeCallbacks(goLive); h.postDelayed(goLive, 300); } }

    // ---- pictures for the cards, one by one -------------------------------

    private static boolean failed(String k) { Long t = FAILED.get(k); return t != null && SystemClock.elapsedRealtime() - t < 5 * 60_000; }

    private void next(long delay) { h.removeCallbacks(step); h.postDelayed(step, delay); }

    private final Runnable step = new Runnable() {
        @Override public void run() {
            if (stopped || full || side.cur != null) return;
            if (main.resolving || soon) { h.postDelayed(this, 700); return; }
            if (!Fix.online()) { h.postDelayed(this, 5000); return; }
            Video old = null;
            for (Video v : all) {
                String k = M.key(v);
                if (failed(k)) continue;
                File f = file(k);
                if (!f.exists()) { side.open(v); return; }
                if (old == null && System.currentTimeMillis() - f.lastModified() > (paid() ? 6 : 1) * FRESH) old = v;
            }
            if (old != null) side.open(old); else h.postDelayed(this, 60_000);
        }
    };

    // ---- one stream -------------------------------------------------------

    final class Slot extends Ears {
        private final View view;
        ExoPlayer player;
        DefaultTrackSelector ts;
        Video cur;
        String key;
        boolean resolving, first;
        int tries, dark;
        long asked, found;

        Slot(View v) { view = v; }

        void open(Video v) {
            drop();
            cur = v;
            key = M.key(v);
            first = false;
            dark = 0;
            asked = SystemClock.elapsedRealtime();
            resolving = true;
            h.removeCallbacks(giveUp);
            h.postDelayed(giveUp, 14000);
            try {
                Video c = Utils.MapVideo(v, v.videoUrl);
                Field f = Video.class.getDeclaredField("packageId");
                f.setAccessible(true);
                f.set(c, MARK + (this == main ? "m" : "s") + key);
                // container 0: the original loading fragment stays out of the way
                if ("video".equals(c.module) && "MAKO".equals(v.packageId)) {
                    // the original knows by this name that the channel needs a ticket, so it has to keep it
                    f.set(c, v.packageId);
                    String k = (this == main ? "m" : "s") + key;
                    playChannelStreams.getChannelVideo(a, c, "C" + c.tag, false, x -> h.post(() -> { if (x != null) resolved(k, x); else if (k.substring(1).equals(key) && resolving) giveUp.run(); }));
                } else if ("videoEx".equals(c.module) && "MAKO".equals(c.category))
                    new MAKO_Channels(a, 0, x -> { if (x == null) h.post(giveUp); else Utils.playVideoItem(a, 0, x); }).execute(c);
                else Utils.playVideoItem(a, 0, c);
            } catch (Throwable e) { Hooks.log(e); h.post(giveUp); }
        }

        void resolved(String k, Video v) {
            if (stopped || cur == null || !k.substring(1).equals(key) || !resolving) return;
            resolving = false;
            found = SystemClock.elapsedRealtime();
            try {
                Uri u = Uri.parse(v.videoUrl);
                String ua = WebapiSingleton.userAgent == null ? Utils.getUserAgent() : WebapiSingleton.userAgent;
                if (http == null) http = new OkHttpClient();
                OkHttpDataSource.Factory d = new OkHttpDataSource.Factory(http).setUserAgent(ua);
                Map<String, String> p = new HashMap<>();
                if (v.videoHeader != null) for (String s : v.videoHeader) {
                    String[] x = s.split("=", 2);
                    if (x.length == 2) p.put(x[0].trim(), x[1].trim());
                }
                if (v.cookies != null) p.put("Cookie", v.cookies);
                d.setDefaultRequestProperties(p);
                int t = Util.inferContentType(u);
                MediaItem i = MediaItem.fromUri(u);
                MediaSource m = t == 0 ? new DashMediaSource.Factory(d).createMediaSource(i)
                        : t == 2 || v.videoUrl.toLowerCase(Locale.US).contains("m3u") ? new HlsMediaSource.Factory(d).setAllowChunklessPreparation(true).createMediaSource(i)
                        : new ProgressiveMediaSource.Factory(d).createMediaSource(i);
                ts = new DefaultTrackSelector(a);
                if (this == side) {
                    ts.setParameters(ts.buildUponParameters().setMaxVideoSize(640, 360).setMaxVideoBitrate(900_000).setRendererDisabled(1, true));
                    player = new ExoPlayer.Builder(a).setTrackSelector(ts).build();
                    player.setVideoTextureView((TextureView) view);
                } else {
                    DefaultRenderersFactory r = new DefaultRenderersFactory(a).setEnableDecoderFallback(true).setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
                    player = new ExoPlayer.Builder(a, r).setTrackSelector(ts)
                            .setLoadControl(new DefaultLoadControl.Builder().setBufferDurationsMs(15000, 50000, 1000, 2500).build()).build();
                    view.setVisibility(View.VISIBLE);
                    player.setVideoSurfaceView((SurfaceView) view);
                    player.addListener(new Player.Listener() { @Override public void onCues(List<androidx.media3.common.text.Cue> c) { if (cues != null) cues.accept(c); } });
                }
                player.setVolume(this == main && full && !rest ? 1 : 0);
                player.addListener(this);
                player.setMediaSource(m);
                player.prepare();
                player.setPlayWhenReady(true);
            } catch (Throwable e) { Hooks.log(e); giveUp.run(); }
        }

        final Runnable giveUp = () -> {
            if (cur == null) return;
            String k = key;
            Video v = cur;
            Hooks.log("no picture: " + k);
            // some stations refuse the first requests and answer a moment later
            if (this == main && full && Fix.online() && ++tries < 7 && SystemClock.elapsedRealtime() - began < 24000) {
                close();
                out.waiting(true);
                h.postDelayed(() -> { if (full && !stopped && focus == v && main.cur == null) main.open(v); }, 700);
                return;
            }
            // without a connection it is not the channel's fault
            if (Fix.online()) FAILED.put(k, SystemClock.elapsedRealtime());
            close();
            if (this != main) next(300);
            else if (full) { out.failed(k); h.removeCallbacks(again); h.postDelayed(again, Fix.online() ? Math.min(30000, 4000 << Math.min(3, waited++)) : 2500); }
        };

        @Override public void onRenderedFirstFrame() {
            if (cur == null) return;
            h.removeCallbacks(giveUp);
            boolean was = first;
            first = true;
            if (!was) { long[] s = span(this); Hooks.log("picture " + key + " after " + (SystemClock.elapsedRealtime() - asked) + " ms (address " + (found - asked) + "), " + (s == null ? player.getDuration() / 1000 + " s, live only" : (s[1] - s[0]) / 60000 + " min, clock " + (win.windowStartTimeMs == C.TIME_UNSET ? "none" : (win.windowStartTimeMs + win.getDurationMs() - System.currentTimeMillis()) / 1000 + " s"))); }
            if (this == main && want > 0) { long x = want; want = 0; seek(x); }
            if (this == main && rest) { rest = false; player.setPlayWhenReady(false); }
            if (this == main) { tries = 0; waited = 0; FAILED.remove(key); out.waiting(false); if (!was) out.live(key, true); if (full) sound(1); }
            else h.postDelayed(grab, 600);
        }

        @Override void size(int w, int hh, float x) {
            if (hh == 0) return;
            float q = w * x / hh;
            if (this == main) { out.ratio(q); return; }
            // cards are 16:9 and never stretched
            float s = q / (16 / 9f), vw = view.getWidth(), vh = view.getHeight();
            android.graphics.Matrix m = new android.graphics.Matrix();
            if (s < 1) m.setScale(1, 1 / s, vw / 2, vh / 2); else m.setScale(s, 1, vw / 2, vh / 2);
            ((TextureView) view).setTransform(m);
        }

        @Override public void onPlayerStateChanged(boolean go, int s) {
            if (this != main) return;
            h.removeCallbacks(stuck);
            if (first && full) out.waiting(go && s == Player.STATE_BUFFERING);
            if (first && go && (s == Player.STATE_BUFFERING || s == Player.STATE_ENDED)) h.postDelayed(stuck, 12000);
        }
        private final Runnable stuck = () -> { if (cur != null && first) onPlayerError(null); };

        @Override public void onPlayerError(PlaybackException e) {
            Hooks.log(key + " " + e);
            if (cur == null) return;
            if (this == main && first && tries < 3) {
                // a live stream that breaks off usually answers again at once
                Video v = cur;
                int n = ++tries;
                long[] s = span();
                // back to the same place, but not again and again into a broken spot
                want = 0;
                if (full && s != null && s[1] - s[2] > 20000 && SystemClock.elapsedRealtime() - wanted > 30000) { want = s[2]; wanted = SystemClock.elapsedRealtime(); }
                close();
                if (full) out.waiting(true);
                cur = v;
                key = M.key(v);
                h.postDelayed(() -> { if (!stopped && cur == v && player == null) { open(v); tries = n; } }, 400 * n);
            } else giveUp.run();
        }

        private final Runnable grab = new Runnable() {
            @Override public void run() {
                if (cur == null || player == null) return;
                Bitmap b = null;
                try { b = ((TextureView) view).getBitmap(480, 270); } catch (Throwable e) { Hooks.log(e); }
                if (b == null || (black(b) && dark < 3)) { if (b == null && dark > 3) giveUp.run(); else h.postDelayed(this, 1200); dark++; return; }
                Bitmap s = b.copy(Bitmap.Config.RGB_565, false);
                b.recycle();
                MEM.put(key, s);
                save(key, s);
                String k = key;
                close();
                out.frame(k);
                next(400);
            }
        };

        /** Lets go of the running player only. */
        private void drop() {
            h.removeCallbacks(grab);
            h.removeCallbacks(stuck);
            if (player == null) return;
            ExoPlayer p = player;
            player = null;
            ts = null;
            if (this == main && first) out.live(key, false);
            try { p.removeListener(this); p.release(); } catch (Throwable e) { Hooks.log(e); }
        }

        void close() {
            h.removeCallbacks(giveUp);
            drop();
            cur = null;
            key = null;
            resolving = first = false;
            if (this != main) return;
            if (cues != null) cues.accept(Collections.emptyList());
            // an empty video layer still costs the box a full screen of work per frame
            h.postDelayed(gone, 400);
        }
        private final Runnable gone = new Runnable() { @Override public void run() { if (player == null && !full) view.setVisibility(View.INVISIBLE); } };
    }

    androidx.core.util.Consumer<List<androidx.media3.common.text.Cue>> cues;
}
