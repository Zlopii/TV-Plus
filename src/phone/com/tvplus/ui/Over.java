// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.media.AudioManager;
import android.os.SystemClock;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;

/**
 * What lies over a running picture, made for fingers: tap for the buttons, tap twice at a side for ten seconds back or on,
 * pull along the line or across the picture to look for a place, up and down at the sides for light and sound, pinch to fill the screen.
 */
final class Over extends FrameLayout {
    static final class B { final String icon, text; final Runnable act; final boolean on; B(String i, String t, Runnable a) { this(i, t, a, false); } B(String i, String t, Runnable a, boolean o) { icon = i; text = t; act = a; on = o; } }

    interface Src {
        String title();
        String sub();
        boolean ready();
        boolean playing();
        boolean waiting();
        String error();
        /** Beginning, end and place being watched; null when there is nothing to move through. */
        long[] span();
        void seek(long to);
        String stamp(long at);
        String[] ends();
        /** 0: not a broadcast, 1: at the live edge, 2: behind it. */
        int live();
        void golive();
        void toggle();
        void leave();
        boolean many();
        void skip(int d);
        List<B> more();
        /** Null: always the whole screen. */
        Boolean full();
        void full(boolean on);
        void fill(boolean on);
        /** Beginnings of programmes between 0 and 1. */
        float[] marks();
        void shown(boolean on);
    }

    private static final int NONE = 0, BAR = 1, SCRUB = 2, LIGHT = 3, LOUD = 4, PINCH = 5, PULL = 6, DEAD = 7;
    private final Activity a;
    private final Src src;
    private final Tap back, play, prev, next, rew, fwd, wide, edge;
    private final List<Tap> more = new ArrayList<>();
    private String moreKey = "";
    final Rect safe = new Rect();
    boolean whole, sound;
    private float f;
    boolean shown;
    private ValueAnimator an;
    private float x0, x1, lineY;
    private long goal = -1;
    private final AudioManager am;
    private final ScaleGestureDetector pinch;
    private final TextPaint t = U.paint(18, 3, U.INK), t2 = U.paint(20, 3, U.INK), s = U.paint(13, 1, U.SOFT), k = U.paint(12.5f, 2, U.INK), big = U.paint(28, 3, U.INK);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private Shader low;

    Over(Activity a, Src src) {
        super(a);
        U.way(this);
        this.a = a;
        this.src = src;
        setWillNotDraw(false);
        am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        back = add("chev", U.t("Back", "חזרה"), 24, src::leave);
        rew = add("back", U.t("10 seconds back", "10 שניות אחורה"), 34, () -> { jump(-1); });
        fwd = add("ahead", U.t("10 seconds on", "10 שניות קדימה"), 34, () -> { jump(1); });
        rew.mark = fwd.mark = "10";
        prev = add("prev", U.t("Previous", "הקודם"), 26, () -> { src.skip(-1); stay(); });
        next = add("live", U.t("Next", "הבא"), 26, () -> { src.skip(1); stay(); });
        addView(play = new Tap(a, "play", null, Tap.GLASS, 34, () -> { src.toggle(); postDelayed(this::refresh, 60); stay(); }).say(U.t("Play or pause", "ניגון או השהיה")));
        wide = add("wide", U.t("Full screen", "מסך מלא"), 22, () -> { Boolean b = src.full(); if (b != null) src.full(!b); });
        addView(edge = new Tap(a, null, U.t("Back to live", "חזרה לשידור החי"), Tap.SOFT, 0, () -> { src.golive(); refresh(); stay(); }));
        pinch = new ScaleGestureDetector(a, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private float all = 1;
            @Override public boolean onScaleBegin(ScaleGestureDetector d) { all = 1; return whole; }
            @Override public boolean onScale(ScaleGestureDetector d) { all *= d.getScaleFactor(); return true; }
            @Override public void onScaleEnd(ScaleGestureDetector d) { if (all > 1.1f) { src.fill(true); hud("fill", -1, U.t("Fill screen", "מילוי מסך")); } else if (all < .9f) { src.fill(false); hud("fill", -1, U.t("Whole picture", "תמונה מלאה")); } }
        });
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setAlpha(0);
    }
    private Tap add(String icon, String say, float z, Runnable act) { Tap x = new Tap(a, icon, null, Tap.BARE, z, act).say(say); if (icon.equals("chev")) back(x); addView(x); return x; }
    /** The arrow of "back" points to where the page came from. */
    private static void back(Tap x) { x.setRotation(U.rtl ? 0 : 180); }

    // ---- showing and hiding -----------------------------------------------

    private final Runnable hide = this::rest;
    private void rest() { if (goal < 0 && src.playing() && src.error() == null && !src.waiting()) show(false); else stay(); }
    void stay() { removeCallbacks(hide); if (shown && !sound) postDelayed(hide, 3500); }
    void show(boolean on) {
        if (sound) on = true;
        if (on) refresh();
        stay();
        if (shown == on) return;
        shown = on;
        stay();
        src.shown(on);
        if (an != null) an.cancel();
        an = ValueAnimator.ofFloat(f, on ? 1 : 0);
        an.setDuration(on ? 180 : 240);
        an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); alpha(); invalidate(); });
        an.start();
        requestLayout();
    }
    private void alpha() { for (int i = 0; i < getChildCount(); i++) { View v = getChildAt(i); v.setAlpha(f * (goal >= 0 && (move == BAR || move == SCRUB) ? .0f : 1)); v.setEnabled(f > .3f); } }

    /** Brings buttons in line with the player. */
    void refresh() {
        List<B> l = src.more();
        StringBuilder key = new StringBuilder().append(whole).append(sound);
        for (B b : l) key.append(b.icon).append(b.text).append(b.on);
        if (!key.toString().equals(moreKey)) {
            moreKey = key.toString();
            for (Tap x : more) removeView(x);
            more.clear();
            for (B b : l) { Tap x = new Tap(a, b.icon, whole || sound ? b.text : null, whole || sound ? Tap.SOFT : Tap.BARE, whole || sound ? 18 : 22, () -> { b.act.run(); postDelayed(this::refresh, 60); stay(); }).say(b.text); x.on = b.on && !(whole || sound); x.setAlpha(f); more.add(x); addView(x); }
        }
        play.set(src.playing() ? "pause" : "play", null);
        if (src.full() != null) wide.set(src.full() ? "narrow" : "wide", null);
        setKeepScreenOn(src.playing());
        requestLayout();
        invalidate();
    }

    private void see(View v, boolean on) { int x = on && (shown || f > 0 || sound) ? VISIBLE : INVISIBLE; if (v.getVisibility() != x) v.setVisibility(x); }
    private void put(View v, float cx, float cy, float z) { put(v, cx - z / 2, cy - z / 2, z, z); }
    private void put(View v, float x, float y, float w, float h) {
        v.measure(MeasureSpec.makeMeasureSpec(Math.round(w), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.round(h), MeasureSpec.EXACTLY));
        v.layout(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
    }
    /** From the reading start. */
    private float at(float x, float w) { return U.rtl ? getWidth() - x - w : x; }

    @Override protected void onMeasure(int x, int y) { setMeasuredDimension(MeasureSpec.getSize(x), MeasureSpec.getSize(y)); }
    @Override protected void onLayout(boolean ch, int l, int tt, int rr, int b) {
        float w = getWidth(), h = getHeight(), side = Math.max(safe.left, safe.right) + U.px(whole ? 20 : 6), z = U.px(48);
        long[] sp = src.span();
        boolean far = sp != null, many = src.many(), ready = src.ready();
        see(back, true);
        put(back, at(side, z), safe.top + U.px(whole ? 10 : 4), z, z);
        float cy = sound ? h * .66f : h / 2, p = U.px(sound ? 76 : whole ? 72 : 58), g = U.px(sound ? 76 : whole ? 104 : 78);
        see(play, ready && !src.waiting());
        put(play, w / 2, cy, p);
        see(rew, far && ready); see(fwd, far && ready);
        put(rew, w / 2 - g, cy, U.px(56)); put(fwd, w / 2 + g, cy, U.px(56));
        see(prev, many); see(next, many);
        float m = far ? g + U.px(whole ? 84 : 64) : g;
        put(prev, w / 2 - m, cy, U.px(52)); put(next, w / 2 + m, cy, U.px(52));
        boolean late = src.live() == 2;
        if (whole || sound) {
            float all = 0, gap = U.px(10), hh = U.px(46), corner = src.full() != null ? z + gap : 0;
            int n = 0;
            for (Tap x : more) all += x.wants((int) hh) + gap;
            if (late) all += edge.wants((int) hh) + gap;
            float room = w - 2 * side, y = sound ? cy + U.px(far ? 128 : 78) : h - safe.bottom - U.px(14) - hh, x = sound ? (w - all + gap) / 2 : side;
            // names go when they do not fit
            boolean tight = all - gap + corner > room;
            for (Tap v : more) { float ww = tight ? U.px(64) : v.wants((int) hh); see(v, true); put(v, at(x, ww), y, ww, hh); x += ww + gap; }
            see(edge, late);
            if (late) { float ww = edge.wants((int) hh); put(edge, sound ? at(x, ww) : at(w - side - corner - ww, ww), y, ww, hh); }
            see(wide, src.full() != null);
            put(wide, at(w - side - z, z), y - U.px(1), z, z);
            x0 = sound ? U.px(28) : side + U.px(2); x1 = w - x0;
            lineY = sound ? cy + U.px(72) : more.isEmpty() && !late && src.full() == null ? h - safe.bottom - U.px(30) : y - U.px(22);
        } else {
            float x = side;
            for (int i = more.size() - 1; i >= 0; i--) { see(more.get(i), true); put(more.get(i), at(w - x - z, z), U.px(4), z, z); x += z; }
            see(wide, src.full() != null);
            put(wide, at(w - side - z, z), h - z - U.px(far ? 14 : 2), z, z);
            see(edge, late);
            float ww = edge.wants(U.px(40));
            put(edge, at(U.px(14), ww), h - U.px(68), ww, U.px(40));
            x0 = U.px(14); x1 = w - x0;
            lineY = h - U.px(12);
        }
        // the end of the line lies where the phone expects its BACK gesture
        if (android.os.Build.VERSION.SDK_INT >= 29) setSystemGestureExclusionRects(far && (shown || sound) ? Collections.singletonList(new Rect(0, Math.round(lineY - U.px(24)), Math.round(w), Math.round(lineY + U.px(24)))) : Collections.<Rect>emptyList());
    }

    @Override protected void onSizeChanged(int w, int h, int x, int y) { low = null; refresh(); }

    // ---- fingers ----------------------------------------------------------

    private int move = NONE, side0;
    private float dx, dy, from;
    private long base, lastTap, jumped;
    private float lastX;
    private final int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
    private final Runnable single = () -> show(!shown);

    /** Buttons that are not to be seen take no touches, and a pull may begin on top of one. */
    /** The second tap of a double tap that opened this must not press a button. */
    long deaf;
    @Override public boolean dispatchTouchEvent(MotionEvent e) { return SystemClock.uptimeMillis() < deaf || super.dispatchTouchEvent(e); }
    /** Brightness goes back to what the phone wants. */
    void plain() { WindowManager.LayoutParams p = a.getWindow().getAttributes(); if (p.screenBrightness >= 0) { p.screenBrightness = -1; a.getWindow().setAttributes(p); } }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!shown && !sound) return true;
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { dx = e.getX(); dy = e.getY(); move = NONE; }
        return e.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN || e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getX() - dx, e.getY() - dy) > slop * 1.4f;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!src.ready()) { if (e.getAction() == MotionEvent.ACTION_UP) show(!shown); return true; }
        pinch.onTouchEvent(e);
        float w = getWidth(), h = getHeight(), x = e.getX(), y = e.getY();
        long[] sp = src.span();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dx = x; dy = y;
                move = NONE;
                if (sp != null && (shown || sound) && Math.abs(y - lineY) < U.px(22) && x > x0 - U.px(20) && x < x1 + U.px(20)) { move = BAR; pull(x, sp); getParent().requestDisallowInterceptTouchEvent(true); }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (move != NONE && goal >= 0) { goal = -1; alpha(); }
                move = PINCH;
                break;
            case MotionEvent.ACTION_MOVE:
                float mx = x - dx, my = y - dy;
                if (move == NONE && Math.hypot(mx, my) > slop * 1.4f) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                    if (sound) move = DEAD;
                    // the edges belong to the system
                    else if (whole && (dy < U.px(28) || dy > h - U.px(20))) move = DEAD;
                    else if (Math.abs(mx) > Math.abs(my)) { move = whole && sp != null ? SCRUB : DEAD; if (move == SCRUB) { base = goal >= 0 ? goal : sp[2]; removeCallbacks(land); } }
                    else if (whole) { move = dx < w / 2 ? LIGHT : LOUD; from = move == LIGHT ? light() : am.getStreamVolume(3) / (float) am.getStreamMaxVolume(3); }
                    else move = PULL;
                    dx = x; dy = y; mx = my = 0;
                }
                if (move == BAR) pull(x, sp);
                else if (move == SCRUB && sp != null) { double part = mx / w; goal = clamp(base + (long) (part * Math.min(sp[1] - sp[0], 600_000)), sp); alpha(); invalidate(); }
                else if (move == LIGHT || move == LOUD) {
                    float v = Math.max(0, Math.min(1, from - my / (h * .7f)));
                    if (move == LIGHT) light(Math.max(.01f, v)); else try { am.setStreamVolume(3, Math.round(v * am.getStreamMaxVolume(3)), 0); } catch (Throwable z) { Hooks.log(z); }
                    hud(move == LIGHT ? "bright" : "sound", v, null);
                }
                break;
            case MotionEvent.ACTION_UP: {
                int was = move;
                move = NONE;
                if ((was == BAR || was == SCRUB) && goal >= 0) { land.run(); show(true); }
                else if (was == PULL) { if (y - dy > U.px(60)) src.leave(); else if (dy - y > U.px(50)) src.full(true); }
                else if (was == NONE) tap(x, w, sp);
                alpha();
                break;
            }
            case MotionEvent.ACTION_CANCEL: move = NONE; goal = -1; alpha(); invalidate();
        }
        return true;
    }

    private void tap(float x, float w, long[] sp) {
        long now = SystemClock.uptimeMillis();
        int d = x < w * .36f ? -1 : x > w * .64f ? 1 : 0;
        if (sound) return;
        if (sp == null || d == 0) { removeCallbacks(single); show(!shown); return; }
        // further taps on the same side go on without a new double tap
        if (now - jumped < 700 && d == side0 || now - lastTap < 300 && Math.abs(x - lastX) < U.px(90)) { removeCallbacks(single); jump(d); lastTap = 0; return; }
        lastTap = now; lastX = x;
        removeCallbacks(single);
        postDelayed(single, 300);
    }

    private void pull(float x, long[] sp) {
        if (sp == null) return;
        long g = clamp(sp[0] + (long) ((sp[1] - sp[0]) * Math.max(0, Math.min(1, (x - x0) / (x1 - x0)))), sp);
        goal = g;
        removeCallbacks(land);
        alpha();
        invalidate();
    }
    private long clamp(long g, long[] sp) { return Math.max(sp[0], Math.min(sp[1], g)); }

    private final Runnable land = this::land;
    private void land() { if (goal < 0) return; long g = goal; goal = -1; src.seek(g); alpha(); invalidate(); stay(); }
    private int sum;
    private void jump(int d) {
        long[] sp = src.span();
        if (sp == null) return;
        long now = SystemClock.uptimeMillis();
        // at the live edge there is nothing to jump to
        if (d > 0 && (goal >= 0 ? goal : sp[2]) > sp[1] - 4000) return;
        if (now - jumped > 900 || d != side0) sum = 0;
        side0 = d;
        jumped = now;
        sum += 10;
        goal = clamp((goal >= 0 ? goal : sp[2]) + d * 10_000L, sp);
        removeCallbacks(land);
        postDelayed(land, 380);
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        invalidate();
        stay();
    }

    private float light() {
        float v = a.getWindow().getAttributes().screenBrightness;
        if (v >= 0) return v;
        try { v = android.provider.Settings.System.getInt(a.getContentResolver(), "screen_brightness") / 255f; } catch (Throwable e) { v = .5f; }
        return (float) Math.sqrt(Math.max(0, Math.min(1, v)));
    }
    private void light(float v) { WindowManager.LayoutParams p = a.getWindow().getAttributes(); p.screenBrightness = v; a.getWindow().setAttributes(p); }

    private String hudIcon, hudText;
    private float hudPart;
    private long hudAt;
    private void hud(String icon, float part, String text) { hudIcon = icon; hudPart = part; hudText = text; hudAt = SystemClock.uptimeMillis(); invalidate(); }

    // ---- drawing ----------------------------------------------------------

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        long now = SystemClock.uptimeMillis();
        long[] sp = src.span();
        boolean scrub = goal >= 0 && (move == BAR || move == SCRUB);
        if (!sound) {
            float v = Math.max(f, scrub ? 1 : 0);
            if (v > 0) {
                q.setShader(null); q.setColor(Color.argb((int) (0x70 * v), 0, 0, 0));
                c.drawRect(0, 0, w, h, q);
                q.setColor(0xff000000);
                if (low == null) low = new LinearGradient(0, h * .45f, 0, h, 0, 0xb3000000, Shader.TileMode.CLAMP);
                q.setShader(low); q.setAlpha((int) (255 * v));
                c.drawRect(0, h * .45f, w, h, q);
                q.setShader(null); q.setAlpha(255);
            }
        }
        float side = Math.max(safe.left, safe.right) + U.px(whole ? 20 : 6);
        if (f > 0 && !scrub) {
            int al = (int) (255 * f);
            if (whole) {
                t.setAlpha(al); s.setAlpha(al);
                float a = side + U.px(56), top = safe.top + U.px(10);
                boolean one = src.sub().isEmpty();
                U.line(c, src.title(), t, U.rtl ? U.px(24) : a, U.rtl ? w - a : w - U.px(24), top + U.px(one ? 31 : 22));
                if (!one) U.line(c, src.sub(), s, U.rtl ? U.px(24) : a, U.rtl ? w - a : w - U.px(24), top + U.px(42));
            }
            int lv = src.live();
            if (lv == 1 && !sound && src.error() == null) {
                // red is kept for this one thing
                String x = U.t("LIVE", "חי");
                float z = k.measureText(x) + U.px(14), y = whole ? safe.top + U.px(24) : sp == null ? h - U.px(34) : h - U.px(48), l = whole ? at(w - side - z, z) : at(U.px(14), z);
                q.setColor(U.LIVE); q.setAlpha(al);
                r.set(l, y, l + z, y + U.px(20));
                c.drawRoundRect(r, U.px(4), U.px(4), q);
                k.setColor(U.INK); k.setAlpha(al);
                U.center(c, x, k, r.left, r.right, y + U.px(14.5f));
                q.setAlpha(255);
            }
        }
        if (sp != null && src.ready() && (f > 0 || scrub || goal >= 0)) line(c, sp, goal >= 0 ? 1 : f);
        if (goal >= 0 && !scrub && now - jumped < 1200) { jumpSign(c, w, h, now); postInvalidateOnAnimation(); }
        String err = src.error();
        if (err != null) { t2.setAlpha(255); U.center(c, err, t2, U.px(24), w - U.px(24), h / 2 + U.px(whole ? 74 : 56)); }
        else if (src.waiting() || !src.ready() && !sound) {
            float o = U.px(whole ? 24 : 20), y = sound ? h * .66f : h / 2;
            q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND); q.setStrokeWidth(U.px(4)); q.setColor(U.ACC);
            r.set(w / 2 - o, y - o, w / 2 + o, y + o);
            c.drawArc(r, now / 3 % 360, 250, false, q);
            q.setStyle(Paint.Style.FILL);
            postInvalidateOnAnimation();
        }
        if (now - hudAt < 900) {
            float v = Math.min(1, (900 - (now - hudAt)) / 250f), z = U.px(200), hh = U.px(44), l = (w - z) / 2, y = safe.top + U.px(24);
            q.setColor(U.PANEL); q.setAlpha((int) (240 * v));
            r.set(l, y, l + z, y + hh);
            c.drawRoundRect(r, hh / 2, hh / 2, q);
            int ink = Color.argb((int) (255 * v), 0xf8, 0xf6, 0xf1);
            if (hudText != null) { k.setColor(ink); U.center(c, hudText, k, l, l + z, y + U.px(27)); }
            else {
                U.icon(c, hudIcon, l + U.px(16), y + U.px(11), U.px(22), ink);
                float x = l + U.px(52), e = l + z - U.px(20), m = y + hh / 2;
                q.setColor(0xffffff); q.setAlpha((int) (64 * v));
                r.set(x, m - U.px(2), e, m + U.px(2)); c.drawRoundRect(r, U.px(2), U.px(2), q);
                q.setColor(ink);
                r.set(x, m - U.px(2), x + (e - x) * hudPart, m + U.px(2)); c.drawRoundRect(r, U.px(2), U.px(2), q);
            }
            q.setAlpha(255);
            postInvalidateOnAnimation();
        }
    }

    /** Time runs from left to right in every language. */
    private void line(Canvas c, long[] sp, float v) {
        boolean pull = goal >= 0 && (move == BAR || move == SCRUB);
        long here = goal >= 0 ? goal : sp[2];
        float len = Math.max(1, sp[1] - sp[0]), x = x0 + (x1 - x0) * Math.max(0, Math.min(1, (here - sp[0]) / len)), th = U.px(pull ? 3 : 2);
        int al = (int) (255 * v);
        q.setColor(0xffffff); q.setAlpha((int) (77 * v));
        r.set(x0, lineY - th, x1, lineY + th);
        c.drawRoundRect(r, th, th, q);
        q.setColor(U.ACC); q.setAlpha(al);
        r.set(x0, lineY - th, x, lineY + th);
        c.drawRoundRect(r, th, th, q);
        q.setColor(U.BG); q.setAlpha(al);
        for (float m : src.marks()) if (m > .004f && m < .996f) c.drawRect(x0 + (x1 - x0) * m - U.px(1), lineY - th, x0 + (x1 - x0) * m + U.px(1), lineY + th, q);
        q.setColor(U.INK); q.setAlpha(al);
        c.drawCircle(x, lineY, U.px(pull ? 10 : 7), q);
        q.setAlpha(255);
        String at = src.stamp(here);
        if (pull) {
            float z = big.measureText(at) / 2, m = Math.max(x0 + z, Math.min(x1 - z, x)), y = whole || sound ? lineY - U.px(28) : getHeight() / 2f + U.px(10);
            c.drawText(at, whole || sound ? m - z : (getWidth() - 2 * z) / 2, y, big);
            return;
        }
        String[] e = src.ends();
        float y = sound ? lineY + U.px(24) : lineY - U.px(14);
        k.setColor(U.INK); k.setAlpha(al);
        if (whole || sound) {
            c.drawText(at, x0, y, k);
            k.setColor(U.DIM); k.setAlpha(al);
            c.drawText(e[1], x1 - k.measureText(e[1]), y, k);
        } else if (src.live() != 1) {
            float w = k.measureText(at);
            c.drawText(at, at(getWidth() - U.px(64) - w, w), y - U.px(8), k);
        }
    }

    private void jumpSign(Canvas c, float w, float h, long now) {
        float v = Math.min(1, (1200 - (now - jumped)) / 300f);
        q.setColor(Color.argb((int) (0x2b * v), 255, 255, 255));
        float R = h * .9f, cx = side0 < 0 ? w * .3f - R : w * .7f + R;
        c.save();
        c.clipRect(0, 0, w, h);
        c.drawCircle(cx, h / 2, R, q);
        c.restore();
        q.setAlpha(255);
        String x = sum + U.t(" s", " שנ'");
        k.setColor(U.INK); k.setAlpha((int) (255 * v));
        float l = side0 < 0 ? 0 : w * .7f, z = U.px(32);
        if (!shown) U.icon(c, side0 < 0 ? "back" : "ahead", l + (w * .3f - z) / 2, h / 2 - z - U.px(2), z, Color.argb((int) (255 * v), 0xf8, 0xf6, 0xf1));
        U.center(c, x, k, l, l + w * .3f, h / 2 + U.px(shown ? 44 : 20));
    }
}
