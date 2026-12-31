package com.tvplus.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import com.example.idan.box.model.Video;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.SimpleExoPlayer;
import java.lang.reflect.Field;

/** Lies over the original player until its first picture is there: the art of the chosen item instead of a black screen. */
final class Cover extends View {
    private static final class Pick { Bitmap b; M m; long at; }
    /** The last choices: whoever taps twice gets the name of what really starts. */
    private static final java.util.LinkedList<Pick> PICKS = new java.util.LinkedList<>();
    private final Bitmap pic;
    private final String name;
    private final M what;
    private boolean sound;
    private final long born = SystemClock.uptimeMillis();
    private final TextPaint t = U.paint(22, 3, U.INK);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), shade = new Paint();
    private final RectF r = new RectF();
    private final Matrix mx = new Matrix();
    private Object fragment;
    private Field field;
    private boolean leaving;

    /** What was on screen when something was chosen. */
    static void remember(Bitmap b, M m) {
        Pick p = new Pick();
        p.b = b; p.m = m; p.at = SystemClock.elapsedRealtime();
        PICKS.addFirst(p);
        while (PICKS.size() > 3) PICKS.removeLast();
        Hooks.shutSmall();
    }
    private static Pick pick(Video v) {
        Pick last = PICKS.isEmpty() || SystemClock.elapsedRealtime() - PICKS.getFirst().at > 90000 ? null : PICKS.getFirst();
        if (v != null) for (Pick p : PICKS) if (SystemClock.elapsedRealtime() - p.at < 90000 && M.of(v, p.m.kind).title.equals(p.m.title)) return p;
        return last;
    }

    static void put(Activity a, Object f) {
        U.init(a);
        Fix.born(f);
        Cover c = new Cover(a, f);
        try { Deck.put(a, (Fragment) f, c.what); } catch (Throwable e) { Hooks.log(e); }
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(c, new ViewGroup.LayoutParams(-1, -1));
        a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private Cover(Context c, Object f) {
        super(c);
        Video v = ((Activity) c).getIntent().getParcelableExtra(com.example.idan.box.ui.VideoDetailsActivity.VIDEO);
        Pick p = pick(v);
        pic = p == null ? null : p.b;
        what = p != null ? p.m : v == null ? new M() : M.of(v, "radio".equals(v.module) ? M.RADIO : M.WIDE);
        name = what.title;
        fragment = f;
        for (Class<?> k = f.getClass(); k != null && field == null; k = k.getSuperclass()) for (String n : new String[]{"mPlayer", "mMediaPlayer"}) if (field == null) try { field = k.getDeclaredField(n); field.setAccessible(true); } catch (NoSuchFieldException ignored) { }
        setFocusable(false);
        postDelayed(look, 150);
    }

    private final Runnable look = new Runnable() {
        @Override public void run() {
            if (leaving) return;
            boolean ready = field == null;
            try {
                Object o = field == null ? null : field.get(fragment);
                if (o instanceof SimpleExoPlayer) {
                    SimpleExoPlayer p = (SimpleExoPlayer) o;
                    if (p != heard) { heard = p; p.addListener(new Gone((Activity) getContext(), name)); }
                    ready = p.getPlaybackState() == Player.STATE_READY && (p.getVideoFormat() == null || p.getVideoDecoderCounters() != null && p.getVideoDecoderCounters().renderedOutputBufferCount > 0);
                    sound = ready && p.getVideoFormat() == null && p.getAudioFormat() != null;
                    // an error message of the player must stay readable
                    if (p.getPlaybackError() != null) ready = true;
                } else if (o instanceof org.videolan.libvlc.MediaPlayer) ready = ((org.videolan.libvlc.MediaPlayer) o).getTime() > 0;
            } catch (Throwable e) { ready = true; }
            if (ready || SystemClock.uptimeMillis() - born > 25000) leave(); else postDelayed(this, 80);
        }
    };

    private Object heard;
    /** The original player gives up on a dead address and closes without a word. */
    private static final class Gone extends Ears {
        private final Activity a; private final String name;
        Gone(Activity x, String n) { a = x; name = n; }
        @Override public void onPlayerError(com.google.android.exoplayer2.ExoPlaybackException e) {
            Throwable why = e;
            while (why.getCause() != null) why = why.getCause();
            Hooks.log("playback error " + why);
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if ((a.isFinishing() || a.isDestroyed()) && SystemClock.elapsedRealtime() - said > 5000) {
                    said = SystemClock.elapsedRealtime();
                    Hooks.toast(U.app, (U.rtl ? "\u200f" : "") + name + U.t(" is not available right now", " לא זמין כרגע"), 1).show();
                }
            }, 800);
        }
    }
    private static long said;

    private void leave() {
        leaving = true;
        try { if (sound && ((Fragment) fragment).getView() instanceof ViewGroup) Air.put((Activity) getContext(), (Fragment) fragment, what); } catch (Throwable e) { Hooks.log(e); }
        animate().alpha(0).setDuration(300).withEndAction(() -> { if (getParent() != null) ((ViewGroup) getParent()).removeView(this); }).start();
    }

    @Override protected void onWindowVisibilityChanged(int v) { super.onWindowVisibilityChanged(v); }

    @Override protected void onSizeChanged(int w, int h, int x, int y) {
        shade.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x590e1011, 0x730e1011, 0xf20e1011}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawColor(U.BG);
        if (pic != null && !pic.isRecycled()) {
            float s = Math.max(w / pic.getWidth(), h / pic.getHeight());
            mx.setScale(s, s);
            mx.postTranslate((w - pic.getWidth() * s) / 2, (h - pic.getHeight() * s) * .2f);
            q.setAlpha(255);
            c.drawBitmap(pic, mx, q);
            c.drawRect(0, 0, w, h, shade);
        }
        float a = U.px(28), y = h - U.px(84);
        U.line(c, name, t, a, w - a, y);
        // a quick start needs no waiting sign
        if (SystemClock.uptimeMillis() - born > 500) {
            q.setStyle(Paint.Style.STROKE);
            q.setStrokeWidth(U.px(3.5f));
            q.setStrokeCap(Paint.Cap.ROUND);
            q.setColor(U.ACC);
            float o = U.px(13), cx = U.rtl ? w - a - o : a + o, cy = y + U.px(32);
            r.set(cx - o, cy - o, cx + o, cy + o);
            c.drawArc(r, SystemClock.uptimeMillis() / 3 % 360, 250, false, q);
            q.setStyle(Paint.Style.FILL);
        }
        postInvalidateOnAnimation();
    }
}
