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
 * The controls of every original player (films, episodes, playlists, Telegram, torrents, radio) for fingers.
 * The players themselves stay as they are, with their subtitles, places to go on from and downloads; only their old buttons are gone.
 */
final class Deck extends FrameLayout implements Over.Src {
    static Deck now;
    /** Longest length of what is on; a film without a connection does not turn into a live channel. */
    private long known;
    private boolean begun;
    private final Mend mend = new Mend(new Mend.Of() {
        @Override public SimpleExoPlayer exo() { return Deck.this.exo(); }
        @Override public boolean begun() { return begun; }
        @Override public Video video() { return Deck.this.now(); }
        @Override public Activity act() { return a; }
    });
    /** True: a mistake of the player is taken care of. */
    boolean broke(ExoPlaybackException e) {
        boolean b = mend.broke(e, zappedTo);
        if (mend.note != null) { over.refresh(); over.show(true); }
        return b;
    }
    private boolean zappedTo;
    private void fresh() { mend.end(); begun = false; known = 0; zappedTo = true; }
    private final Activity a;
    private final Fragment f;
    private final Over over;
    private final Sheet sheet;
    private int zapped;
    private M item;
    private Object video;
    private boolean ready, wait;
    private boolean fill, sound;
    private long last = -1, moved, ended;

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
        setClipChildren(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        addView(over = new Over(a, this), new LayoutParams(-1, -1));
        over.whole = true;
        addView(sheet = new Sheet(a), new LayoutParams(-1, -1));
        now = this;
        Hooks.kept = Fix.asked = false;
        Hooks.bars(a, false);
        setOnApplyWindowInsetsListener((v, i) -> { edges(i); return i; });
        View old = f.getView();
        if (old instanceof ViewGroup) {
            ((ViewGroup) old).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            old.getViewTreeObserver().addOnGlobalLayoutListener(this::bare);
        }
        try { ((PlaybackSupportFragmentExt) f).getProgressBarManager().disableProgressBar(); } catch (Throwable ignored) { }
        bare();
        post(tick);
        requestApplyInsets();
        requestFocus();
    }

    @SuppressWarnings("deprecation")
    private void edges(WindowInsets i) {
        Rect r = new Rect(0, 0, 0, 0);
        if (sound) r.set(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
        if (android.os.Build.VERSION.SDK_INT >= 28 && i.getDisplayCutout() != null) { DisplayCutout c = i.getDisplayCutout(); r.set(Math.max(r.left, c.getSafeInsetLeft()), Math.max(r.top, c.getSafeInsetTop()), Math.max(r.right, c.getSafeInsetRight()), Math.max(r.bottom, c.getSafeInsetBottom())); }
        if (r.equals(over.safe)) return;
        over.safe.set(r);
        sheet.bottom = r.bottom;
        sheet.edge = Math.max(r.left, r.right);
        over.requestLayout();
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); if (now == this) now = null; Sound.stop(a); mend.end(); removeCallbacks(bye); }
    boolean sounds() { return sound && playing(); }
    boolean seen() { return ready && !sound; }

    /** Puts the old buttons, their shade, the clock and the sound bars away. */
    private void bare() {
        for (String n : new String[]{"playback_controls_dock", "playback_fragment_background", "clock", "blast", "progress", "progressBar", "progress_indicator"}) {
            int i = getResources().getIdentifier(n, "id", a.getPackageName());
            View v = i == 0 ? null : a.findViewById(i);
            if (v != null) v.setAlpha(0);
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

    @Override public boolean playing() { SimpleExoPlayer p = exo(); if (p != null) return p.getPlayWhenReady(); PlaybackBaseControlGlue<?> g = glue(); return g != null && g.isPlaying(); }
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
    private boolean stream() { SimpleExoPlayer p = exo(); return p != null ? p.isCurrentWindowDynamic() || ready && p.getDuration() == C.TIME_UNSET && known == 0 && begun : ready && length() == 0; }
    private boolean audio() { SimpleExoPlayer p = exo(); return p != null ? ready && p.getVideoFormat() == null && p.getAudioFormat() != null : air() != null; }
    private Air air() { View v = f.getView(); if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) if (((ViewGroup) v).getChildAt(i) instanceof Air) return (Air) ((ViewGroup) v).getChildAt(i); return null; }

    @Override public void toggle() {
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
        List<Sheet.Item> x = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Video v = l.getVideoForPosition(i);
            M m = M.of(v, "radio".equals(v.module) ? M.RADIO : M.WIDE);
            final int n = i;
            x.add(new Sheet.Item(m.name, m.name.equals(m.title) ? "" : m.title, i == l.getPosition(), () -> {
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
        sheet.open(title, x);
    }

    /** Several channels or songs, one after the other. */
    @Override public boolean many() {
        Object l = get("mPlaylist");
        Video v = (Video) get("mVideo");
        if (l instanceof Playlist && ((Playlist) l).size() > 1) return true;
        if (v == null) return false;
        return "youtube".equals(v.tag) && YTPlaylist.size() > 1 || "music".equals(v.module) && "jango".equals(v.tag) || "mp3".equalsIgnoreCase(v.tag) || "mp3".equalsIgnoreCase(v.description);
    }
    @Override public void skip(int d) {
        PlaybackBaseControlGlue<?> g = glue();
        if (g == null) return;
        if (many()) fresh();
        try { if (d > 0) g.next(); else g.previous(); } catch (Throwable e) { Hooks.log(e); }
        zapped = 60;
        over.show(true);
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
        if (android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode()) smallAt = now;
        wait = ready && (mend.busy || p != null ? mend.busy || s == Player.STATE_BUFFERING : playing() && now - moved > 900);
        if (ready && !had) { Hooks.log("film after " + Host.tapped() + " ms"); begin(); }
        shape();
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
            if (other) { zapped = 0; item = M.of(x, "radio".equals(x.module) ? M.RADIO : M.WIDE); Air r = air(); if (r != null) r.set(item); over.show(true); say(); }
        }
        if (zapped > 0) zapped--;
        boolean small = android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode();
        if (small != (over.getVisibility() != VISIBLE)) { over.setVisibility(small ? INVISIBLE : VISIBLE); if (small) sheet.close(); }
        if (!hasFocus() && hasWindowFocus()) requestFocus();
        boolean p2 = playing();
        if (p2 != was) { was = p2; over.refresh(); over.stay(); say(); if (!sound && ready) Hooks.auto(a, p2, ratio()); }
        if (wait != waited) { waited = wait; over.refresh(); }
        if (over.shown || wait || !ready || sound) { over.requestLayout(); over.invalidate(); }
    }
    private boolean was, waited;

    // ---- out of sight -----------------------------------------------------

    private long smallAt;
    private boolean went;
    boolean dismissed() { return android.os.Build.VERSION.SDK_INT >= 24 && !a.isInPictureInPictureMode() && SystemClock.uptimeMillis() - smallAt < 1500; }
    private final Runnable bye = () -> ((Activity) getContext()).finish();
    /** Screen off, or another app: the film waits where it is, for a while. */
    void hold() {
        went = playing();
        if (went) toggle();
        save();
        postDelayed(bye, 10 * 60_000);
    }
    void unhold() {
        removeCallbacks(bye);
        if (went && android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode() && !playing()) toggle();
        went = false;
        over.show(true);
        requestApplyInsets();
    }
    /** The place is written down at once; the app may be closed while it waits. */
    private void save() {
        Video v = (Video) get("mVideo");
        long n = length(), t = at();
        if (v == null || v.watchItem == null || v.watchItem.isEmpty() || n <= 0 || t <= 0 || Fix.asked || stream()) return;
        for (java.lang.reflect.Method m : f.getClass().getDeclaredMethods()) if (m.getName().startsWith("lambda$releasePlayer$") && m.getParameterTypes().length == 5 && m.getParameterTypes()[0] == long.class) {
            try { m.setAccessible(true); m.invoke(f, t, t >= n * .9, n, null, 0); } catch (Throwable e) { Hooks.log(e); }
            return;
        }
    }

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
        d.setCanceledOnTouchOutside(false);
        d.setOnDismissListener(x -> { if (a.isFinishing()) return; Fix.asked = false; SimpleExoPlayer q = exo(); if (q != null) q.setPlayWhenReady(true); });
    }

    /** The first picture or the first tone. */
    private void begin() {
        SimpleExoPlayer p = exo();
        if (p != null) try {
            // calls and other players come first; pulling out the headphones stops the sound
            p.setHandleAudioBecomingNoisy(true);
            p.setAudioAttributes(new com.google.android.exoplayer2.audio.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(audio() ? C.CONTENT_TYPE_MUSIC : C.CONTENT_TYPE_MOVIE).build(), true);
            if (audio()) p.setWakeMode(2);
        } catch (Throwable e) { Hooks.log(e); }
        boolean s = audio();
        if (s != sound || Hooks.upright(a) != s) { sound = s; over.sound = s; over.whole = !s; Hooks.stand(a, s); Hooks.bars(a, s); requestApplyInsets(); }
        over.show(true);
        over.refresh();
        say();
        if (!s) Hooks.auto(a, playing(), ratio());
    }
    /** Radio goes on with the phone in the pocket: the system shows it with its own buttons. */
    private void say() {
        if (!sound) return;
        try { Sound.show(a, item.title, item.name.equals(item.title) ? item.sub : item.name, U.logo(item.logo), playing(), many()); } catch (Throwable e) { Hooks.log(e); }
    }

    private float ratio() { SimpleExoPlayer p = exo(); Format v = p == null ? null : p.getVideoFormat(); return v == null || v.height <= 0 || v.width <= 0 ? 16 / 9f : (v.rotationDegrees % 180 == 0 ? v.width * v.pixelWidthHeightRatio / v.height : v.height / (v.width * v.pixelWidthHeightRatio)); }
    /** Phones are longer than films: the whole picture, or the whole screen. */
    private void shape() {
        SimpleExoPlayer p = exo();
        if (p == null || p.getVideoFormat() == null || sound || !(f instanceof com.example.idan.box.Support.VideoSupportFragmentExt)) return;
        SurfaceView v = ((com.example.idan.box.Support.VideoSupportFragmentExt) f).getSurfaceView();
        float w = getWidth(), h = getHeight(), x = ratio(), s = w / Math.max(1, h);
        if (v == null || w == 0) return;
        if (Math.abs(x - s) >= .02f) { if (x > s != fill) h = w / x; else w = h * x; }
        ViewGroup.LayoutParams l = v.getLayoutParams();
        int g = l instanceof FrameLayout.LayoutParams ? ((FrameLayout.LayoutParams) l).gravity : Gravity.CENTER;
        if (l.width == Math.round(w) && l.height == Math.round(h) && g == Gravity.CENTER) return;
        l.width = Math.round(w); l.height = Math.round(h);
        if (l instanceof FrameLayout.LayoutParams) ((FrameLayout.LayoutParams) l).gravity = Gravity.CENTER;
        v.setLayoutParams(l);
    }

    // ---- what the controls ask --------------------------------------------

    @Override public String title() { return item.title.replace('\n', ' '); }
    @Override public String sub() {
        if (sound) return "";
        StringBuilder b = new StringBuilder(item.show.equals(title()) || item.title.contains(item.show) ? "" : item.show);
        for (String x : item.meta.length > 0 ? item.meta : new String[]{item.sub}) if (x != null && x.length() > 0 && !x.equals(U.t("Live", "שידור חי"))) b.append(b.length() > 0 ? "   " : "").append(x);
        long n = length();
        if (!stream() && n > 0) b.append(b.length() > 0 ? "   " : "").append(U.t("Ends at ", "נגמר ב-")).append(new SimpleDateFormat("HH:mm", Locale.US).format(new Date(System.currentTimeMillis() + n - at())));
        return b.toString();
    }
    @Override public boolean ready() { return ready; }
    @Override public boolean waiting() { return wait; }
    @Override public String error() { return mend.note; }
    @Override public long[] span() { long n = ready ? length() : 0; return n == 0 ? null : new long[]{0, n, Math.min(n, at())}; }
    @Override public void seek(long to) {
        PlaybackBaseControlGlue<?> g = glue();
        if (g == null) return;
        long x = Math.max(0, Math.min(length() - 3000, to));
        g.seekTo(x);
        last = x;
        moved = SystemClock.uptimeMillis();
    }
    @Override public String stamp(long t) { return stream() ? "-" + hms(Math.max(0, length() - t)) : hms(t); }
    @Override public String[] ends() { return new String[]{hms(0), stream() ? U.t("Live", "שידור חי") : hms(length())}; }
    @Override public int live() { return stream() && ready ? length() > 0 && length() - at() > 30000 ? 2 : 1 : 0; }
    @Override public void golive() { SimpleExoPlayer p = exo(); if (p != null) p.seekToDefaultPosition(); }
    @Override public void leave() { a.finish(); }
    @Override public Boolean full() { return null; }
    @Override public void full(boolean on) { }
    @Override public void fill(boolean on) {
        if (exo() != null) { fill = on; shape(); return; }
        if (fill == on) return;
        fill = on;
        Object g = glue();
        try { g.getClass().getMethod("onScaleUp").invoke(g); } catch (Throwable e) { Hooks.log(e); }
    }
    @Override public float[] marks() { return new float[0]; }
    @Override public void shown(boolean on) {
        // subtitles move up above the controls
        int i = getResources().getIdentifier("subtitle", "id", a.getPackageName());
        View sub = i == 0 ? null : a.findViewById(i);
        if (sub != null) sub.animate().translationY(on ? -U.px(96) : 0).setDuration(200).setInterpolator(U.EASE).start();
    }
    @Override public List<Over.B> more() {
        List<Over.B> l = new ArrayList<>();
        if (!ready) return l;
        String cc = U.t("Subtitles", "כתוביות"), au = U.t("Audio", "שמע");
        if (!sound && (!stream() || !tracks(C.TRACK_TYPE_TEXT).isEmpty())) l.add(new Over.B("subs", cc, () -> choose(cc, tracks(C.TRACK_TYPE_TEXT))));
        if (tracks(C.TRACK_TYPE_AUDIO).size() > 1) l.add(new Over.B("radio", au, () -> choose(au, tracks(C.TRACK_TYPE_AUDIO))));
        if (!sound) l.add(new Over.B("fill", fill ? U.t("Whole picture", "תמונה מלאה") : U.t("Fill screen", "מילוי מסך"), () -> fill(!fill)));
        if (!sound && Hooks.canSmall(a)) l.add(new Over.B("small", U.t("Small window", "חלון קטן"), () -> Hooks.small(a, ratio())));
        Playlist pl = list();
        if (pl != null) { String st = "radio".equals(pl.getVideoForPosition(0).module) ? U.t("Stations", "תחנות") : U.t("Channels", "ערוצים"); l.add(new Over.B("list", st, () -> stations(st))); }
        return l;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) { if (up && !e.isCanceled()) { if (sheet.open) sheet.close(); else a.finish(); } return true; }
        if (!ready) return super.dispatchKeyEvent(e);
        switch (k) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_HEADSETHOOK: case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (up && !(k == KeyEvent.KEYCODE_MEDIA_PLAY && playing()) && !(k == KeyEvent.KEYCODE_MEDIA_PAUSE && !playing())) { toggle(); over.show(true); }
                return true;
            case KeyEvent.KEYCODE_MEDIA_NEXT: if (up && many()) skip(1); return true;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: if (up && many()) skip(-1); return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---- sound and subtitles ----------------------------------------------

    private List<Sheet.Item> tracks(int type) {
        List<Sheet.Item> l = new ArrayList<>();
        MediaPlayer v = vlc();
        if (v != null) {
            try {
                MediaPlayer.TrackDescription[] d = type == C.TRACK_TYPE_TEXT ? v.getSpuTracks() : v.getAudioTracks();
                int now = type == C.TRACK_TYPE_TEXT ? v.getSpuTrack() : v.getAudioTrack();
                if (d != null) for (MediaPlayer.TrackDescription x : d) {
                    if (x.id < 0 && type != C.TRACK_TYPE_TEXT) continue;
                    l.add(new Sheet.Item(x.id < 0 ? U.t("Off", "ללא") : x.name, "", x.id == now, () -> { if (type == C.TRACK_TYPE_TEXT) v.setSpuTrack(x.id); else v.setAudioTrack(x.id); }));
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
                Sheet.Item it = new Sheet.Item(n, x.label != null && !empty && lang != null && !x.label.contains(lang) ? lang : "", sel,
                        () -> ts.setParameters(ts.buildUponParameters().setRendererDisabled(rr, false).setSelectionOverride(rr, g, new DefaultTrackSelector.SelectionOverride(ii, jj))));
                if (empty) { l.add(0, it); none = true; } else l.add(it);
            }
            if (type == C.TRACK_TYPE_TEXT && !none) {
                final int rr = r;
                l.add(0, new Sheet.Item(U.t("Off", "ללא"), "", dead || now == null, () -> ts.setParameters(ts.buildUponParameters().clearSelectionOverrides(rr).setRendererDisabled(rr, true))));
                none = true;
            }
        }
        if (type == C.TRACK_TYPE_TEXT && Boolean.TRUE.equals(get("subsReady")) && get("mso") != null)
            l.add(new Sheet.Item(U.t("Translate automatically", "תרגום אוטומטי לעברית"), "", false, this::translate));
        return l;
    }

    @SuppressWarnings("unchecked")
    private void translate() {
        try {
            new ExoPlayerTranslateHelper(a, exo(), (Video) get("mVideo"), (MediaSource[]) get("mso"), (MediaSource) get("VideoMedia"), (TrackSelector) get("mTrackSelector"), (List<SubtitleItem>) get("translatedSource"))
                    .startTranslationTask(SdarotDbHelper.FeedEntry.COLUMN_NAME_ENG, x -> { try { field("translatedSource").set(f, x); } catch (Throwable e) { Hooks.log(e); } });
            Hooks.toast(a, U.t("Looking for subtitles to translate…", "מחפש כתוביות לתרגום…"), 0).show();
        } catch (Throwable e) { Hooks.log(e); }
    }

    private void choose(String t, List<Sheet.Item> l) {
        if (l.isEmpty()) l.add(new Sheet.Item(U.t("Nothing found yet", "עדיין לא נמצאו כתוביות"), U.t("The search goes on while you watch", "החיפוש ממשיך בזמן הצפייה"), false, null));
        sheet.open(t, l);
    }

    private static String hms(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
