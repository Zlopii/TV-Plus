package com.tvplus.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.fragment.app.Fragment;
import androidx.leanback.media.PlaybackBaseControlGlue;
import com.example.idan.box.Classes.WebapiSingleton;
import com.example.idan.box.SqlLiteHelpers.SdarotDbHelper;
import com.example.idan.box.Support.PlaybackSupportFragmentExt;
import com.example.idan.box.Tasks.Subtitles.SubtitleItem;
import com.example.idan.box.model.*;
import com.example.idan.box.player.ExoPlayerTranslateHelper;
import com.google.android.exoplayer2.*;
import com.google.android.exoplayer2.source.*;
import com.google.android.exoplayer2.trackselection.*;
import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.*;
import org.videolan.libvlc.MediaPlayer;

/**
 * The controls of every original player (films, episodes, playlists, Telegram, torrents, radio), in the look of the live player.
 * The players themselves stay as they are, with their subtitles, places to go on from and downloads; only their old buttons are gone.
 */
final class Deck extends FrameLayout {
    static Deck now;
    /** Longest length of what is on; a film without a connection does not turn into a live channel. */
    private long known;
    private boolean begun, zappedTo, fill;
    private final Mend mend = new Mend(new Mend.Of() {
        @Override public SimpleExoPlayer exo() { return Deck.this.exo(); }
        @Override public boolean begun() { return begun; }
        @Override public Video video() { return Deck.this.now(); }
        @Override public Activity act() { return a; }
    });
    /** True: a mistake of the player is taken care of. */
    boolean broke(ExoPlaybackException e) {
        boolean b = mend.broke(e, zappedTo);
        if (mend.note != null && mode == OFF && ready) mode(INFO);
        invalidate();
        return b;
    }
    private void fresh() { mend.end(); begun = false; known = 0; zappedTo = true; }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); if (now == this) now = null; mend.end(); }

    /** "Go on where you were?": the film waits for the answer, and BACK leaves without touching the old place. */
    void question(android.app.AlertDialog d) {
        Fix.asked = true;
        Fix.asking = (Video) get("mVideo");
        SimpleExoPlayer p = exo();
        if (p != null) p.setPlayWhenReady(false);
        d.setOnKeyListener((x, k, e) -> {
            if (k != KeyEvent.KEYCODE_BACK) return false;
            if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) a.finish();
            return true;
        });
        d.setOnDismissListener(x -> { if (a.isFinishing()) return; Fix.asked = false; SimpleExoPlayer q = exo(); if (q != null) q.setPlayWhenReady(true); });
    }

    private float ratio() { SimpleExoPlayer p = exo(); Format v = p == null ? null : p.getVideoFormat(); return v == null || v.height <= 0 || v.width <= 0 ? 16 / 9f : (v.rotationDegrees % 180 == 0 ? v.width * v.pixelWidthHeightRatio / v.height : v.height / (v.width * v.pixelWidthHeightRatio)); }
    /** The whole picture, or the whole screen; the original stretched everything to the shape of the television. */
    private void shape() {
        SimpleExoPlayer p = exo();
        if (p == null || p.getVideoFormat() == null || !(f instanceof com.example.idan.box.Support.VideoSupportFragmentExt)) return;
        SurfaceView v = ((com.example.idan.box.Support.VideoSupportFragmentExt) f).getSurfaceView();
        float w = getWidth(), h = getHeight(), x = ratio(), s = w / Math.max(1, h);
        if (v == null || w == 0) return;
        if (Math.abs(x - s) >= .03f) { if (x > s != fill) h = w / x; else w = h * x; }
        ViewGroup.LayoutParams l = v.getLayoutParams();
        int g = l instanceof FrameLayout.LayoutParams ? ((FrameLayout.LayoutParams) l).gravity : Gravity.CENTER;
        if (l.width == Math.round(w) && l.height == Math.round(h) && g == Gravity.CENTER) return;
        l.width = Math.round(w); l.height = Math.round(h);
        if (l instanceof FrameLayout.LayoutParams) ((FrameLayout.LayoutParams) l).gravity = Gravity.CENTER;
        v.setLayoutParams(l);
    }

    private static final int OFF = 0, INFO = 1, FULL = 2, PANEL = 3;
    private final Activity a;
    private final Fragment f;
    private final Low low;
    private final Live.Panel panel;
    private int mode = OFF, zapped;
    private M item;
    private Object video;
    private boolean ready, wait;
    private long goal = -1, last = -1, moved, ended;

    static void put(Activity a, Fragment f, M m) {
        U.init(a);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(new Deck(a, f, m), new ViewGroup.LayoutParams(-1, -1));
    }

    private Deck(Activity a, Fragment f, M m) {
        super(a);
        this.a = a;
        this.f = f;
        item = m;
        video = now();
        now = this;
        Fix.asked = false;
        setClipChildren(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        addView(low = new Low(a), new LayoutParams(-1, -1));
        low.setAlpha(0);
        low.setTranslationY(U.px(110));
        addView(panel = new Live.Panel(a), new LayoutParams(-1, -1));
        panel.setAlpha(0);
        View old = f.getView();
        if (old instanceof ViewGroup) {
            ((ViewGroup) old).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            old.getViewTreeObserver().addOnGlobalLayoutListener(this::bare);
        }
        try { ((PlaybackSupportFragmentExt) f).getProgressBarManager().disableProgressBar(); } catch (Throwable ignored) { }
        bare();
        post(tick);
    }

    /** Puts the old buttons, their shade, the clock and the sound bars away. */
    private void bare() {
        for (String n : new String[]{"playback_controls_dock", "playback_fragment_background", "clock", "blast", "progress", "progressBar", "progress_indicator"}) {
            int i = getResources().getIdentifier(n, "id", a.getPackageName());
            View v = i == 0 ? null : a.findViewById(i);
            if (v != null && v.getVisibility() == VISIBLE) v.setVisibility(n.equals("playback_controls_dock") ? GONE : INVISIBLE);
        }
    }

    // ---- the player underneath --------------------------------------------

    private final HashMap<String, Field> fields = new HashMap<>();
    private Field field(String n) {
        if (fields.containsKey(n)) return fields.get(n);
        Field x = null;
        for (Class<?> k = f.getClass(); k != null && x == null; k = k.getSuperclass()) try { x = k.getDeclaredField(n); x.setAccessible(true); } catch (NoSuchFieldException ignored) { }
        fields.put(n, x);
        return x;
    }
    private Object get(String n) { try { Field x = field(n); return x == null ? null : x.get(f); } catch (Throwable e) { return null; } }

    private PlaybackBaseControlGlue<?> glue() { return (PlaybackBaseControlGlue<?>) get("mPlayerGlue"); }
    private SimpleExoPlayer exo() { Object o = get("mPlayer"); return o instanceof SimpleExoPlayer ? (SimpleExoPlayer) o : null; }
    private MediaPlayer vlc() { Object o = get("mMediaPlayer"); return o instanceof MediaPlayer ? (MediaPlayer) o : null; }

    private boolean playing() { SimpleExoPlayer p = exo(); if (p != null) return p.getPlayWhenReady(); PlaybackBaseControlGlue<?> g = glue(); return g != null && g.isPlaying(); }
    /** While a film waits for the net its player says 0. */
    private long held;
    private long at() {
        PlaybackBaseControlGlue<?> g = glue();
        long p = g == null ? 0 : Math.max(0, g.getCurrentPosition());
        if (mend.note == null && !mend.busy) held = p;
        return p == 0 && (mend.note != null || mend.busy) ? held : p;
    }
    /** Length of what can be moved through, or 0. */
    private long length() {
        SimpleExoPlayer p = exo();
        if (p != null) {
            long d = p.getDuration();
            // after an error the length is only known from before
            if (d == C.TIME_UNSET && known > 0) return known;
            return d == C.TIME_UNSET || d <= 0 || !p.isCurrentWindowSeekable() || p.isCurrentWindowDynamic() && d < 180_000 ? 0 : d;
        }
        PlaybackBaseControlGlue<?> g = glue();
        return g == null ? 0 : Math.max(0, g.getDuration());
    }
    private boolean live() { SimpleExoPlayer p = exo(); return p != null ? p.isCurrentWindowDynamic() || ready && p.getDuration() == C.TIME_UNSET && known == 0 && begun : ready && length() == 0; }
    private boolean audio() { SimpleExoPlayer p = exo(); return p != null ? ready && p.getVideoFormat() == null && p.getAudioFormat() != null : air() != null; }
    private Air air() { View v = f.getView(); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (((ViewGroup) v).getChildAt(i) instanceof Air) return (Air) ((ViewGroup) v).getChildAt(i); return null; }

    private void toggle() {
        PlaybackBaseControlGlue<?> g = glue();
        if (g == null || mend.push()) return;
        if (playing()) g.pause(); else g.play();
    }

    /** What is on now: the original does not note a change of station itself. */
    private Video now() {
        Video v = (Video) get("mVideo");
        Playlist l = list();
        return l == null || l.getPosition() < 0 || l.getPosition() >= l.size() ? v : l.getVideoForPosition(l.getPosition());
    }
    private Playlist list() {
        Object l = get("mPlaylist");
        Video v = (Video) get("mVideo");
        return l instanceof Playlist && ((Playlist) l).size() > 1 && v != null && !"youtube".equals(v.tag) && !"music".equals(v.module) ? (Playlist) l : null;
    }
    private void stations(String title) {
        Playlist l = list();
        if (l == null) return;
        List<Live.Panel.Item> x = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Video v = l.getVideoForPosition(i);
            M m = M.of(v, "radio".equals(v.module) ? M.RADIO : M.WIDE);
            final int n = i;
            x.add(new Live.Panel.Item(m.name, m.name.equals(m.title) ? "" : m.title, i == l.getPosition(), () -> {
                try {
                    for (Class<?> k = f.getClass(); k != null; k = k.getSuperclass()) for (java.lang.reflect.Method q : k.getDeclaredMethods()) if (q.getName().equals("playNext") && q.getParameterTypes().length == 1 && q.getParameterTypes()[0] == Video.class) {
                        q.setAccessible(true);
                        l.setCurrentPosition(n);
                        zapped = 60;
                        fresh();
                        q.invoke(f, v);
                        return;
                    }
                } catch (Throwable e) { Hooks.log(e); }
            }));
        }
        panel.set(title, x);
        mode(PANEL);
    }

    /** Several channels or songs, one after the other. */
    private boolean many() {
        Object l = get("mPlaylist");
        Video v = (Video) get("mVideo");
        if (l instanceof Playlist && ((Playlist) l).size() > 1) return true;
        if (v == null) return false;
        return "youtube".equals(v.tag) && YTPlaylist.size() > 1 || "music".equals(v.module) && "jango".equals(v.tag) || "mp3".equalsIgnoreCase(v.tag) || "mp3".equalsIgnoreCase(v.description);
    }
    private void skip(int d) {
        PlaybackBaseControlGlue<?> g = glue();
        if (g == null) return;
        goal = -1;
        if (many()) fresh();
        try { if (d > 0) g.next(); else g.previous(); } catch (Throwable e) { Hooks.log(e); }
        zapped = 60;
        if (mode == OFF) mode(INFO); else stay();
    }

    // ---- watching the player ----------------------------------------------

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (a.isFinishing() || a.isDestroyed()) return;
            try { look(); } catch (Throwable e) { Hooks.log(e); }
            postDelayed(this, 250);
        }
    };

    private void look() {
        long now = SystemClock.uptimeMillis();
        SimpleExoPlayer p = exo();
        // the film waits for the answer
        if (Fix.asked && p != null && p.getPlayWhenReady()) p.setPlayWhenReady(false);
        long t = at();
        if (t != last) { last = t; moved = now; }
        boolean had = ready;
        int s = p == null ? 0 : p.getPlaybackState();
        ready = ready || (p != null ? s == Player.STATE_READY : t > 0);
        MediaPlayer vp = vlc();
        // VLC says nothing when an address is dead
        if (!ready && vp != null && vp.getPlayerState() >= 5) { if (ended == 0) ended = now; else if (now - ended > 2000) { Hooks.toast(U.app, (U.rtl ? "\u200f" : "") + item.title + U.t(" is not available right now", " לא זמין כרגע"), 1).show(); a.finish(); return; } }
        else if (vp != null && ready && vp.getPlayerState() == 6) { if (ended == 0) ended = now; else if (now - ended > 3000 && !many()) { a.finish(); return; } }
        if (p != null) {
            if (s == Player.STATE_READY) { begun = true; known = Math.max(known, p.getDuration() == C.TIME_UNSET || p.isCurrentWindowDynamic() ? 0 : p.getDuration()); }
            if (s == Player.STATE_READY || s == Player.STATE_BUFFERING) Fix.seen(p, p.getCurrentPosition(), known);
            mend.look(s == Player.STATE_READY);
        }
        shape();
        wait = mend.busy || ready && (p != null ? s == Player.STATE_BUFFERING : playing() && now - moved > 900);
        if (ready && !had) Hooks.log("film after " + Host.tapped() + " ms");
        if (ready && !had && !audio()) mode(INFO);
        PlaybackSupportFragmentExt o = (PlaybackSupportFragmentExt) f;
        // while these count as visible the original neither leaves at the end nor on BACK
        if (o.isControlsOverlayVisible()) o.hideControlsOverlay(false);
        bare();
        if (s == Player.STATE_ENDED) { if (ended == 0) ended = now; else if (now - ended > 3000 && !many()) a.finish(); } else if (vp == null) ended = 0;
        Object v = now();
        if (v != video && v instanceof Video) {
            video = v;
            Video x = (Video) v;
            boolean other = zapped > 0 || item.title.isEmpty();
            if (other) { zapped = 0; item = M.of(x, "radio".equals(x.module) ? M.RADIO : M.WIDE); Air r = air(); if (r != null) r.set(item); if (mode == OFF) mode(INFO); else if (mode == FULL) low.build(false); }
        }
        if (zapped > 0) zapped--;
        if (android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode()) { if (mode != OFF) mode(OFF); }
        else if (!hasFocus() && hasWindowFocus()) requestFocus();
        if (mode != OFF || wait || low.spin) low.invalidate();
    }

    // ---- what is shown ----------------------------------------------------

    private final Runnable hide = () -> { if (mode != PANEL && goal < 0) { if (mend.note == null && playing() || audio()) mode(OFF); else stay(); } };
    private void stay() { removeCallbacks(hide); if (mode != OFF) postDelayed(hide, mode == INFO ? 4500 : 8000); }

    private void mode(int m) {
        if (m == FULL && mode != PANEL && mode != FULL) low.build(true); else if (m == FULL) low.build(false);
        mode = m;
        boolean show = m == INFO || m == FULL;
        low.animate().cancel();
        low.animate().alpha(show ? 1 : 0).translationY(m == FULL ? 0 : m == INFO ? U.px(110) : U.px(150)).setDuration(show ? 280 : 220).setInterpolator(U.EASE).start();
        low.invalidate();
        panel.show(m == PANEL);
        // subtitles move up above the controls
        int i = getResources().getIdentifier("subtitle", "id", a.getPackageName());
        View sub = i == 0 ? null : a.findViewById(i);
        if (sub != null) sub.animate().translationY(m == FULL ? -U.px(330) : m == INFO ? -U.px(220) : 0).setDuration(240).setInterpolator(U.EASE).start();
        if (m == INFO || m == FULL) setContentDescription(item.title);
        stay();
    }

    private final Runnable land = this::land;
    private void land() {
        removeCallbacks(land);
        PlaybackBaseControlGlue<?> g = glue();
        if (goal < 0 || g == null) return;
        long to = goal;
        goal = -1;
        g.seekTo(to);
        last = to;
        moved = SystemClock.uptimeMillis();
        low.invalidate();
        stay();
    }
    private boolean move(int d, int held) {
        long n = length();
        if (n == 0) return false;
        long step = held < 6 ? 10_000 : Math.min(Math.max(10_000, n / 60), held < 20 ? 30_000 : held < 45 ? 60_000 : 120_000);
        goal = Math.max(0, Math.min(n - 3000, (goal >= 0 ? goal : at()) + d * step));
        removeCallbacks(land);
        postDelayed(land, 450);
        if (mode == OFF) mode(INFO); else stay();
        low.invalidate();
        return true;
    }

    // ---- keys -------------------------------------------------------------

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, once = down && e.getRepeatCount() == 0;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_BUTTON_A;
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_BUTTON_B) {
            if (!down && !e.isCanceled()) {
                if (goal >= 0) { goal = -1; removeCallbacks(land); low.invalidate(); }
                else if (mode == PANEL) mode(FULL);
                else if (mode == FULL) mode(OFF);
                else a.finish();
            }
            return true;
        }
        if (!ready) return true;
        switch (k) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: case KeyEvent.KEYCODE_MEDIA_STOP: case KeyEvent.KEYCODE_SPACE:
                if (once && !(k == KeyEvent.KEYCODE_MEDIA_PLAY && playing()) && !(k == KeyEvent.KEYCODE_MEDIA_PAUSE && !playing())) { toggle(); if (mode == OFF) mode(INFO); else stay(); low.build(false); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_REWIND: case KeyEvent.KEYCODE_BUTTON_L2: if (down) move(-1, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: case KeyEvent.KEYCODE_BUTTON_R2: if (down) move(1, e.getRepeatCount()); return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: case KeyEvent.KEYCODE_BUTTON_R1: if (once) { if (many()) skip(1); else move(1, 0); } return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: case KeyEvent.KEYCODE_BUTTON_L1: if (once) { if (many()) skip(-1); else move(-1, 0); } return true;
        }
        if (!down) return true;
        if (mode == PANEL) { panel.key(k, ok && once); return true; }
        boolean left = k == KeyEvent.KEYCODE_DPAD_LEFT, right = k == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (mode == FULL) {
            stay();
            if (left || right) low.go(left == U.rtl ? 1 : -1);
            else if (ok) { if (once || low.moves()) low.act(e.getRepeatCount()); }
            else if (once && k == KeyEvent.KEYCODE_DPAD_UP) mode(length() > 0 ? INFO : OFF);
            else if (once && k == KeyEvent.KEYCODE_DPAD_DOWN) mode(OFF);
            return true;
        }
        if ((left || right) && move(left ? -1 : 1, e.getRepeatCount())) return true;
        if (!once) return true;
        if (ok && goal >= 0) land();
        else if (many() && (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN)) skip(k == KeyEvent.KEYCODE_DPAD_UP ? 1 : -1);
        else if (ok || left || right || k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN || k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_INFO) mode(FULL);
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_UP && ready) mode(mode == FULL ? OFF : FULL); return true; }

    // ---- sound and subtitles ----------------------------------------------

    private List<Live.Panel.Item> tracks(int type) {
        List<Live.Panel.Item> l = new ArrayList<>();
        MediaPlayer v = vlc();
        if (v != null) {
            try {
                MediaPlayer.TrackDescription[] d = type == C.TRACK_TYPE_TEXT ? v.getSpuTracks() : v.getAudioTracks();
                int now = type == C.TRACK_TYPE_TEXT ? v.getSpuTrack() : v.getAudioTrack();
                if (d != null) for (MediaPlayer.TrackDescription x : d) {
                    if (x.id < 0 && type != C.TRACK_TYPE_TEXT) continue;
                    l.add(new Live.Panel.Item(x.id < 0 ? U.t("Off", "ללא") : x.name, "", x.id == now, () -> { if (type == C.TRACK_TYPE_TEXT) v.setSpuTrack(x.id); else v.setAudioTrack(x.id); }));
                }
            } catch (Throwable e) { Hooks.log(e); }
            return l;
        }
        SimpleExoPlayer p = exo();
        Object o = get("mTrackSelector");
        if (p == null || !(o instanceof DefaultTrackSelector)) return l;
        DefaultTrackSelector ts = (DefaultTrackSelector) o;
        MappingTrackSelector.MappedTrackInfo m = ts.getCurrentMappedTrackInfo();
        if (m == null) return l;
        boolean none = false;
        for (int r = 0; r < m.getRendererCount(); r++) {
            if (m.getRendererType(r) != type) continue;
            TrackGroupArray g = m.getTrackGroups(r);
            if (g.length == 0) continue;
            boolean dead = ts.getParameters().getRendererDisabled(r);
            TrackSelection now = p.getCurrentTrackSelections().get(r);
            for (int i = 0; i < g.length; i++) for (int j = 0; j < (type == C.TRACK_TYPE_TEXT ? g.get(i).length : 1); j++) {
                Format x = g.get(i).getFormat(j);
                boolean sel = !dead && now != null && now.getTrackGroup() == g.get(i) && now.getSelectedFormat() == x || !dead && now != null && type != C.TRACK_TYPE_TEXT && now.getTrackGroup() == g.get(i);
                final int rr = r, ii = i, jj = j;
                // the original adds an empty track that stands for "none"
                boolean empty = x.label != null && x.label.contains("ללא כתוביות");
                String lang = x.language == null || x.language.equals("und") ? null : new Locale(x.language).getDisplayLanguage(U.he ? new Locale("iw") : Locale.ENGLISH);
                String n = empty ? U.t("Off", "ללא") : x.label != null ? x.label : lang != null ? lang : U.t("Track ", "רצועה ") + (l.size() + 1);
                Live.Panel.Item it = new Live.Panel.Item(n, x.label != null && !empty && lang != null && !x.label.contains(lang) ? lang : "", sel,
                        () -> ts.setParameters(ts.buildUponParameters().setRendererDisabled(rr, false).setSelectionOverride(rr, g, new DefaultTrackSelector.SelectionOverride(ii, jj))));
                if (empty) { l.add(0, it); none = true; } else l.add(it);
            }
            if (type == C.TRACK_TYPE_TEXT && !none) {
                final int rr = r;
                l.add(0, new Live.Panel.Item(U.t("Off", "ללא"), "", dead || now == null, () -> ts.setParameters(ts.buildUponParameters().clearSelectionOverrides(rr).setRendererDisabled(rr, true))));
                none = true;
            }
        }
        if (type == C.TRACK_TYPE_TEXT && Boolean.TRUE.equals(get("subsReady")) && get("mso") != null)
            l.add(new Live.Panel.Item(U.t("Translate automatically", "תרגום אוטומטי לעברית"), "", false, this::translate));
        return l;
    }

    @SuppressWarnings("unchecked")
    private void translate() {
        try {
            new ExoPlayerTranslateHelper(a, exo(), (Video) get("mVideo"), (MediaSource[]) get("mso"), (MediaSource) get("VideoMedia"), (TrackSelector) get("mTrackSelector"), (List<SubtitleItem>) get("translatedSource"))
                    .startTranslationTask(SdarotDbHelper.FeedEntry.COLUMN_NAME_ENG, x -> { try { field("translatedSource").set(f, x); } catch (Throwable e) { Hooks.log(e); } });
            Hooks.toast(a, U.t("Looking for subtitles to translate…", "מחפש כתוביות לתרגום…"), 0).show();
        } catch (Throwable e) { Hooks.log(e); }
        post(() -> mode(OFF));
    }

    private void choose(String t, List<Live.Panel.Item> l) {
        if (l.isEmpty()) l.add(new Live.Panel.Item(U.t("Nothing found yet", "עדיין לא נמצאו כתוביות"), U.t("The search goes on while you watch", "החיפוש ממשיך בזמן הצפייה"), false, null));
        panel.set(t, l);
        mode(PANEL);
    }

    private void small() {
        try {
            mode(OFF);
            WebapiSingleton.isInPicInPic = true;
            a.enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder().build());
        } catch (Throwable e) { WebapiSingleton.isInPicInPic = false; Hooks.log(e); }
    }

    private static String hms(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---- drawing ----------------------------------------------------------

    private static final class B { final String icon, text; final Runnable act; final int by; B(String i, String t, int d, Runnable a) { icon = i; text = t; by = d; act = a; } }

    private final class Low extends View {
        private final TextPaint t = U.paint(58, 3, U.INK), s = U.paint(26, 1, U.SOFT), k = U.paint(22, 2, U.INK), p = U.paint(26, 2, U.INK), ten = U.paint(15, 3, U.INK), ck = U.paint(30, 2, U.INK);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint();
        private final RectF r = new RectF();
        private final List<B> bs = new ArrayList<>();
        private int sel;
        boolean spin;
        private long slow;
        Low(Context c) { super(c); ck.setShadowLayer(U.px(8), 0, U.px(1), 0xb3000000); }
        @Override public boolean hasOverlappingRendering() { return false; }

        void build(boolean fresh) {
            bs.clear();
            List<B> l = new ArrayList<>();
            boolean far = length() > 0, many = many();
            if (many) l.add(new B("prev", null, 0, () -> skip(-1)));
            if (far) l.add(new B("back", null, -1, null));
            B play = new B(playing() ? "pause" : "play", null, 0, () -> { toggle(); postDelayed(() -> build(false), 60); });
            l.add(play);
            if (far) l.add(new B("ahead", null, 1, null));
            if (many) l.add(new B("live", null, 0, () -> skip(1)));
            // earlier is always on the left
            if (U.rtl) Collections.reverse(l);
            bs.addAll(l);
            boolean sound = audio(), stream = live();
            String cc = U.t("Subtitles", "כתוביות"), au = U.t("Audio", "שמע");
            if (!sound && (!stream || !tracks(C.TRACK_TYPE_TEXT).isEmpty())) bs.add(new B("subs", cc, 0, () -> choose(cc, tracks(C.TRACK_TYPE_TEXT))));
            if (tracks(C.TRACK_TYPE_AUDIO).size() > 1) bs.add(new B("radio", au, 0, () -> choose(au, tracks(C.TRACK_TYPE_AUDIO))));
            if (!sound) bs.add(new B("fill", exo() == null ? U.t("Picture size", "גודל תמונה") : fill ? U.t("Whole picture", "תמונה מלאה") : U.t("Fill screen", "מילוי מסך"), 0, () -> { if (exo() != null) { fill = !fill; shape(); low.build(false); return; } Object g = glue(); try { g.getClass().getMethod("onScaleUp").invoke(g); } catch (Throwable e) { Hooks.log(e); } }));
            if (!sound && android.os.Build.VERSION.SDK_INT >= 26 && a.getPackageManager().hasSystemFeature("android.software.picture_in_picture")) bs.add(new B("small", U.t("Small window", "חלון קטן"), 0, Deck.this::small));
            Playlist pl = list();
            if (pl != null) { String st = "radio".equals(pl.getVideoForPosition(0).module) ? U.t("Stations", "תחנות") : U.t("Channels", "ערוצים"); bs.add(new B("list", st, 0, () -> stations(st))); }
            if (fresh) sel = bs.indexOf(play);
            sel = Math.min(sel, bs.size() - 1);
            invalidate();
        }
        void go(int d) { if (sel + d >= 0 && sel + d < bs.size()) { sel += d; invalidate(); } }
        boolean moves() { return sel < bs.size() && bs.get(sel).by != 0; }
        void act(int held) { if (sel >= bs.size()) return; B b = bs.get(sel); if (b.by != 0) move(b.by, held); else b.act.run(); }

        @Override protected void onSizeChanged(int w, int h, int x, int y) {
            shade.setShader(new LinearGradient(0, U.px(520), 0, U.px(900), new int[]{0x000e1011, 0x8c0e1011, 0xe60e1011, 0xf50e1011}, new float[]{0, .34f, .62f, 1}, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), l = U.px(96), e = w - l;
            boolean sound = audio(), stream = live();
            if (!sound) {
                c.drawRect(0, U.px(520), w, h + U.px(4), shade);
                U.line(c, item.title, t, l, e, U.px(754));
            }
            long n = length(), here = goal >= 0 ? goal : at();
            StringBuilder b = new StringBuilder(sound || item.show.equals(item.title) || item.title.contains(item.show) ? "" : item.show);
            if (!sound) for (String x : item.meta.length > 0 ? item.meta : new String[]{item.sub}) if (x != null && x.length() > 0 && !x.equals(U.t("Live", "שידור חי"))) b.append(b.length() > 0 ? "     " : "").append(x);
            if (!sound && !stream && n > 0) b.append(b.length() > 0 ? "     " : "").append(U.t("Ends at ", "נגמר ב-")).append(new SimpleDateFormat("HH:mm", Locale.US).format(new Date(System.currentTimeMillis() + n - here)));
            float gap = 0;
            if (stream && !sound) {
                String lv = U.t("LIVE", "חי");
                float bw = k.measureText(lv) + U.px(24), bx = U.rtl ? e - bw : l;
                q.setColor(U.LIVE);
                r.set(bx, U.px(776), bx + bw, U.px(810));
                c.drawRoundRect(r, U.px(6), U.px(6), q);
                k.setColor(U.INK);
                c.drawText(lv, bx + U.px(12), U.px(801), k);
                gap = bw + U.px(18);
            }
            U.line(c, b, s, U.rtl ? l : l + gap, U.rtl ? e - gap : e, U.px(802));
            if (n > 0) {
                float yy = U.px(832), x1 = l + (e - l) * Math.min(1, here / (float) n);
                q.setColor(0x40ffffff);
                r.set(l, yy, e, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
                SimpleExoPlayer x = exo();
                if (x != null && goal < 0) { q.setColor(0x4dffffff); r.set(l, yy, l + (e - l) * Math.min(1, Math.max(here, x.getBufferedPosition()) / (float) n), yy + U.px(6)); c.drawRoundRect(r, U.px(3), U.px(3), q); }
                q.setColor(U.ACC);
                r.set(l, yy, x1, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
                q.setColor(U.INK);
                c.drawCircle(x1, yy + U.px(3), U.px(goal >= 0 ? 15 : 10), q);
                String at = stream ? "-" + hms(Math.max(0, n - here)) : hms(here), end = stream ? U.t("Live", "שידור חי") : "-" + hms(Math.max(0, n - here));
                float half = k.measureText(at) / 2, mid = Math.max(l + half, Math.min(e - half, x1)), z = k.measureText(end);
                k.setColor(U.INK);
                c.drawText(at, mid - half, U.px(874), k);
                k.setColor(U.DIM);
                if (mid + half < e - z - U.px(20)) c.drawText(end, e - z, U.px(874), k);
            }
            if (mode != INFO) row(c, w);
            if (mode == FULL || mode == INFO) {
                // the clock sits still while the rest moves
                String now = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
                c.drawText(now, U.rtl ? l : e - ck.measureText(now), U.px(80) - getTranslationY(), ck);
            }
        }

        private void row(Canvas c, float w) {
            float x = U.px(96), y = U.px(908), z = U.px(72);
            if (audio()) {
                // under the station's logo
                float all = 0;
                for (int i = 0; i < bs.size(); i++) all += (bs.get(i).text == null ? z : p.measureText(bs.get(i).text) + U.px(108)) + (i > 0 ? U.px(bs.get(i - 1).text == null ? 14 : 16) : 0) + (i > 0 && bs.get(i).text != null && bs.get(i - 1).text == null ? U.px(22) : 0);
                x = (w - all) / 2;
                y = U.px(780);
            }
            for (int i = 0; i < bs.size(); i++) {
                B b = bs.get(i);
                boolean on = i == sel;
                float ww = b.text == null ? z : p.measureText(b.text) + U.px(108), a = U.rtl ? w - x - ww : x;
                q.setColor(on ? U.INK : 0x33ffffff);
                r.set(a, y, a + ww, y + z);
                c.drawRoundRect(r, z / 2, z / 2, q);
                int ink = on ? U.DARK : U.INK;
                if (b.text == null) {
                    float g = U.px(b.by != 0 ? 44 : 34);
                    U.icon(c, b.icon, a + (z - g) / 2, y + (z - g) / 2, g, ink);
                    if (b.by != 0) { ten.setColor(ink); U.center(c, "10", ten, a, a + z, y + z / 2 + U.px(6.5f)); }
                } else {
                    p.setColor(ink);
                    U.icon(c, b.icon, U.rtl ? a + ww - U.px(58) : a + U.px(28), y + (z - U.px(30)) / 2, U.px(30), ink);
                    c.drawText(b.text, U.rtl ? a + U.px(30) : a + U.px(74), y + z / 2 + U.px(9), p);
                }
                x += ww + U.px(b.text == null ? 14 : 16);
                if (b.text == null && i + 1 < bs.size() && bs.get(i + 1).text != null) x += U.px(22);
            }
        }
    }

    /** Waiting sign in the middle, also without the controls. */
    @Override protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        long now = SystemClock.uptimeMillis();
        if (mend.note != null) {
            float y = getHeight() / 2f + U.px(110), z = said.measureText(mend.note) / 2 + U.px(36);
            ring.setStyle(Paint.Style.FILL); ring.setColor(0xe61a1d1f);
            c.drawRoundRect(getWidth() / 2f - z, y - U.px(46), getWidth() / 2f + z, y + U.px(26), U.px(36), U.px(36), ring);
            U.center(c, mend.note, said, 0, getWidth(), y);
        }
        if (!wait) { low.slow = 0; low.spin = false; return; }
        if (low.slow == 0) low.slow = now;
        low.spin = true;
        if (now - low.slow > 400) {
            Paint q = ring;
            float o = U.px(34), x = getWidth() / 2f, y = getHeight() / 2f;
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeCap(Paint.Cap.ROUND);
            q.setStrokeWidth(U.px(7));
            q.setColor(U.ACC);
            c.drawArc(x - o, y - o, x + o, y + o, now / 3 % 360, 250, false, q);
        }
        postInvalidateOnAnimation();
    }
    private final TextPaint said = U.paint(30, 2, U.INK);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
}
