// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import com.example.idan.box.tv.widget.*;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.HorizontalGridView;
import com.example.idan.box.Classes.Dtos.EpgItemDto;
import com.example.idan.box.Utils;
import com.example.idan.box.model.Video;
import androidx.media3.common.*;
import androidx.media3.exoplayer.*;
import androidx.media3.common.TrackGroup;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.*;
import java.util.*;

/** What lies over a channel in full screen: programme, channels, sound and subtitles. Nothing at all while watching. */
final class Live extends FrameLayout {
    interface Owner { void zap(Video v); void back(); void fill(boolean on); void find(); }

    private static final int OFF = 0, INFO = 1, FULL = 2, PANEL = 3;
    private final Owner owner;
    private final Preview pre;
    private final FrameLayout low;
    private final Info info;
    private final HorizontalGridView strip;
    private final Bar bar;
    private final Panel panel;
    private Rows.Cards cards;
    private List<Video> list = new ArrayList<>();
    private int at, mode = OFF;
    private boolean fill;
    boolean on;

    Live(Context c, Owner o, Preview p) {
        super(c);
        owner = o;
        pre = p;
        setClipChildren(false);
        low = new FrameLayout(c) { @Override public boolean hasOverlappingRendering() { return false; } };
        low.setClipChildren(false);
        addView(low, new LayoutParams(-1, -1));
        info = new Info(c);
        low.addView(info, new LayoutParams(-1, -1));
        bar = new Bar(c);
        LayoutParams b = new LayoutParams(-1, U.px(72));
        b.topMargin = U.px(648);
        low.addView(bar, b);
        strip = new HorizontalGridView(c);
        strip.setClipChildren(false);
        strip.setClipToPadding(false);
        strip.setItemAnimator(null);
        strip.setHorizontalSpacing(U.px(24));
        strip.setWindowAlignment(BaseGridView.WINDOW_ALIGN_NO_EDGE);
        strip.setWindowAlignmentOffset(U.px(96));
        strip.setWindowAlignmentOffsetPercent(BaseGridView.WINDOW_ALIGN_OFFSET_PERCENT_DISABLED);
        strip.setItemAlignmentOffset(0);
        strip.setItemAlignmentOffsetPercent(0);
        LayoutParams s = new LayoutParams(-1, U.px(320));
        s.topMargin = U.px(756);
        low.addView(strip, s);
        panel = new Panel(c);
        addView(panel, new LayoutParams(-1, -1));
        panel.setAlpha(0);
        low.setAlpha(0);
        setVisibility(GONE);
    }

    void open(List<Video> channels, Video v) {
        on = true;
        list = channels;
        at = 0;
        for (int i = 0; i < list.size(); i++) if (M.key(list.get(i)).equals(M.key(v))) at = i;
        Rows.R r = new Rows.R("live", "", M.WIDE, "tv", null, null, new ArrayList<>());
        cards = r.cards;
        cards.take(new ArrayList<>(list));
        cards.owner = new Rows.Owner() {
            @Override public void click(Card c, Rows.R x) { }
            @Override public void longClick(Card c, Rows.R x) { }
            @Override public void picked(Rows.R x, int p) { }
        };
        strip.setAdapter(cards);
        strip.setSelectedPosition(at);
        setVisibility(VISIBLE);
        info.error = null;
        info.wait = false;
        info.set(list.get(at));
        goal = -1;
        digits = "";
        mode(INFO);
        List<EpgItemDto> l = epg();
        if (!l.isEmpty()) Hooks.log("guide " + l.size() + " from " + (System.currentTimeMillis() / 1000 - Math.min(l.get(0).start, l.get(0).end)) / 60 + " min ago");
    }

    void close() {
        on = false;
        goal = -1;
        removeCallbacks(land);
        mode(OFF);
        fill = false;
        owner.fill(false);
        postDelayed(() -> { if (!on) { setVisibility(GONE); strip.setAdapter(null); } }, 260);
    }

    Video current() { return list.get(at); }

    void waiting(boolean w) { info.wait = w; info.error = null; info.invalidate(); if (w && mode == OFF && on) mode(INFO); else stay(); }
    void failed() { info.wait = false; info.error = Fix.online() ? U.t("This channel is not answering right now", "הערוץ לא מגיב כרגע") : Fix.offline(); info.invalidate(); mode(INFO); }
    void refresh() { if (on) info.set(current()); }

    private final Runnable hide = this::fadeOut;
    private void fadeOut() { if (on && mode != PANEL && !info.wait && info.error == null) mode(OFF); }
    private void stay() { removeCallbacks(hide); if (mode != OFF) postDelayed(hide, mode == INFO ? 4500 : 8000); }

    private void mode(int m) {
        int old = mode;
        mode = m;
        removeCallbacks(hide);
        boolean show = m == INFO || m == FULL;
        low.animate().cancel();
        low.animate().alpha(show ? 1 : 0).translationY(m == FULL ? 0 : m == INFO ? U.px(348) : U.px(old == FULL ? 60 : 380)).setDuration(show ? 300 : 220).setInterpolator(U.EASE).start();
        strip.setAlpha(m == FULL ? 1 : 0);
        bar.setAlpha(m == FULL ? 1 : 0);
        panel.show(m == PANEL);
        if (m == FULL) { bar.build(); strip.setSelectedPosition(at); strip.requestFocus(); }
        else if (m == PANEL) panel.requestFocus();
        else { setFocusableInTouchMode(true); requestFocus(); }
        stay();
    }

    private String digits = "";
    private final Runnable dial = this::dial;
    private void dial() {
        removeCallbacks(dial);
        String x = digits;
        digits = "";
        info.invalidate();
        if (x.isEmpty() || !on) return;
        for (int i = 0; i < list.size(); i++) if (x.replaceFirst("^0+", "").equals(M.of(list.get(i), M.LIVE).number)) { if (i != at) { go(i); mode(INFO); } return; }
        Hooks.toast(getContext(), U.t("There is no channel " + x, "אין ערוץ " + x), 0).show();
    }

    private void zap(int d) {
        int n = list.size();
        if (n < 2) return;
        go(((at + d) % n + n) % n);
        mode(INFO);
    }
    private void go(int i) {
        at = i;
        goal = -1;
        removeCallbacks(land);
        info.error = null;
        info.set(list.get(i));
        owner.zap(list.get(i));
    }

    // ---- keys -------------------------------------------------------------

    boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, once = down && e.getRepeatCount() == 0;
        boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (k == KeyEvent.KEYCODE_BACK) {
            if (!down && !e.isCanceled()) { if (mode == PANEL) { mode(FULL); bar.requestFocus(); } else if (mode == FULL) mode(OFF); else owner.back(); }
            return true;
        }
        if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (k == KeyEvent.KEYCODE_CHANNEL_UP || k == KeyEvent.KEYCODE_MEDIA_NEXT || k == KeyEvent.KEYCODE_PAGE_UP) { if (once) zap(1); return true; }
        if (k == KeyEvent.KEYCODE_CHANNEL_DOWN || k == KeyEvent.KEYCODE_MEDIA_PREVIOUS || k == KeyEvent.KEYCODE_PAGE_DOWN) { if (once) zap(-1); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE || k == KeyEvent.KEYCODE_MEDIA_STOP) {
            if (once && !(k == KeyEvent.KEYCODE_MEDIA_PLAY && pre.playing()) && !((k == KeyEvent.KEYCODE_MEDIA_PAUSE || k == KeyEvent.KEYCODE_MEDIA_STOP) && !pre.playing())) { pre.toggle(); if (mode == OFF) mode(INFO); else stay(); info.invalidate(); }
            return true;
        }
        if (k == KeyEvent.KEYCODE_MEDIA_REWIND || k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) { if (down) move(k == KeyEvent.KEYCODE_MEDIA_REWIND ? -1 : 1, e.getRepeatCount()); return true; }
        if (mode == PANEL) { if (down) panel.key(k, ok && once); return true; }
        // the number of a channel, one digit after the other
        int n = k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9 ? k - KeyEvent.KEYCODE_0 : k >= KeyEvent.KEYCODE_NUMPAD_0 && k <= KeyEvent.KEYCODE_NUMPAD_9 ? k - KeyEvent.KEYCODE_NUMPAD_0 : -1;
        if (n >= 0) { if (once) { digits = (digits.length() > 2 ? "" : digits) + n; removeCallbacks(dial); postDelayed(dial, 1400); if (mode == OFF) mode(INFO); else stay(); info.invalidate(); } return true; }
        if (ok && !digits.isEmpty()) { if (once) dial.run(); return true; }
        if (k == KeyEvent.KEYCODE_SEARCH) { if (!down) owner.find(); return true; }
        if (ok && once && info.error != null && mode != FULL) { info.error = null; info.wait = true; info.invalidate(); owner.zap(current()); return true; }
        if (mode != FULL) {
            if (!down) return true;
            if ((k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) && move(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1, e.getRepeatCount())) return true;
            if (ok && once && goal >= 0) { land.run(); return true; }
            if (ok || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_INFO) { if (once) mode(FULL); }
            else if (k == KeyEvent.KEYCODE_DPAD_UP) { if (once) zap(1); }
            else if (k == KeyEvent.KEYCODE_DPAD_DOWN) { if (once) zap(-1); }
            return true;
        }
        stay();
        if (strip.hasFocus()) {
            if (ok) { if (once) { int i = strip.getSelectedPosition(); if (i != at && i >= 0) { go(i); mode(INFO); } else mode(OFF); } return true; }
            if (k == KeyEvent.KEYCODE_DPAD_UP) { if (once) bar.requestFocus(); return true; }
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) { if (once) mode(OFF); return true; }
            return strip.dispatchKeyEvent(e) || true;
        }
        if (bar.hasFocus() && down) {
            if (k == KeyEvent.KEYCODE_DPAD_DOWN) strip.requestFocus();
            else if (k == KeyEvent.KEYCODE_DPAD_UP) mode(pre.span() != null ? INFO : OFF);
            else bar.key(k, ok && once);
        }
        return true;
    }

    // ---- time -------------------------------------------------------------

    private long goal = -1;
    private final Runnable land = this::land;
    private void land() { removeCallbacks(land); if (goal < 0) return; long g = goal; goal = -1; pre.seek(g); info.invalidate(); stay(); }

    /** Left is always earlier. Nothing is loaded until the key rests. False when the station keeps nothing. */
    private boolean move(int d, int held) {
        long[] s = pre.span();
        if (s == null) return false;
        long step = held < 6 ? 15_000 : held < 20 ? 30_000 : held < 45 ? 60_000 : 120_000;
        goal = Math.max(s[0], Math.min(s[1], (goal >= 0 ? goal : s[2]) + d * step));
        removeCallbacks(land);
        postDelayed(land, 500);
        if (mode != INFO) mode(INFO); else stay();
        info.invalidate();
        return true;
    }

    private List<EpgItemDto> epg() {
        return Fix.guide(current());
    }
    private static String hm(long ms) { return Clock.at(ms); }
    private static String ago(long ms) {
        long m = Math.round(ms / 60000f);
        if (ms < 60000) return U.t(ms / 1000 + " s behind", ms / 1000 + " שנ' אחרי השידור החי");
        if (m < 60) return U.t(m + " min behind", m + " דק' אחרי השידור החי");
        String x = String.format(Locale.US, "%d:%02d", m / 60, m % 60);
        return U.t(x + " h behind", x + " שע' אחרי השידור החי");
    }

    // ---- choices ----------------------------------------------------------

    /** Sound or subtitle tracks of the running stream. */
    private List<Panel.Item> tracks(int type) {
        List<Panel.Item> l = new ArrayList<>();
        Preview.Slot s = pre.main;
        MappingTrackSelector.MappedTrackInfo m = s.ts == null ? null : s.ts.getCurrentMappedTrackInfo();
        if (m == null) return l;
        for (int r = 0; r < m.getRendererCount(); r++) {
            if (m.getRendererType(r) != type) continue;
            TrackGroupArray g = m.getTrackGroups(r);
            TrackSelection now = s.player == null ? null : s.player.getCurrentTrackSelections().get(r);
            for (int i = 0; i < g.length; i++) {
                TrackGroup t = g.get(i);
                Format f = t.getFormat(0);
                String n = f.label != null ? f.label : f.language != null && !f.language.equals("und") ? new Locale(f.language).getDisplayLanguage() : U.t("Track ", "רצועה ") + (l.size() + 1);
                final int rr = r, ii = i;
                boolean sel = now != null && now.getTrackGroup() == t && !s.ts.getParameters().getRendererDisabled(r);
                l.add(new Panel.Item(n, "", sel, () -> s.ts.setParameters(s.ts.buildUponParameters().setRendererDisabled(rr, false).setSelectionOverride(rr, g, new DefaultTrackSelector.SelectionOverride(ii, 0)))));
            }
            if (type == C.TRACK_TYPE_TEXT && g.length > 0) {
                boolean none = now == null;
                final int rr = r;
                l.add(0, new Panel.Item(U.t("Off", "ללא"), "", none, () -> s.ts.setParameters(s.ts.buildUponParameters().clearSelectionOverrides(rr).setRendererDisabled(rr, true))));
            }
        }
        return l;
    }

    /** What the schedule shows of a channel; asks again when more of it has arrived. */
    private List<Panel.Item> guide() {
        List<Panel.Item> l = new ArrayList<>();
        final Video v = current();
        for (Past.E e : Past.lines(v, pre.span(), more)) {
            final long to = e.from * 1000;
            Runnable act = e.can ? () -> { goal = -1; removeCallbacks(land); pre.seek(to); if (!pre.playing()) pre.toggle(); mode(INFO); info.invalidate(); }
                    : e.vod ? () -> Past.play((androidx.fragment.app.FragmentActivity) getContext(), v, e)
                    : () -> Hooks.toast(getContext(), to > System.currentTimeMillis() ? U.t("Begins at ", "מתחיל ב-") + hm(to) : e.wait ? U.t("Still looking in the archive…", "עוד רגע, מחפש ב-VOD…") : e.gone ? U.t("This programme is not in the archive", "התוכנית הזו לא נמצאת ב-VOD") : U.t("On now", "משודר עכשיו"), 0).show();
            Panel.Item i = new Panel.Item(e.title, e.sub, e.on, act, e.can || e.vod, e.gone);
            i.vod = e.vod;
            i.day = e.day;
            l.add(i);
        }
        return l;
    }
    private boolean schedule;
    private final Runnable later = this::swap;
    private void swap() { if (on && mode == PANEL && schedule) panel.swap(guide()); }
    /** Several answers may come at once. */
    private final Runnable more = () -> { removeCallbacks(later); postDelayed(later, 60); };

    // ---- programme --------------------------------------------------------

    private final class Info extends View {
        private final TextPaint t = U.paint(58, 3, U.INK), s = U.paint(26, 1, U.SOFT), n = U.paint(26, 2, U.INK), k = U.paint(22, 2, U.INK);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG), shade = new Paint();
        private final RectF r = new RectF();
        private M m;
        boolean wait;
        String error;
        Info(Context c) { super(c); }
        void set(Video v) { m = M.of(v, M.LIVE); setContentDescription(m.name + ", " + m.title); invalidate(); }
        @Override protected void onSizeChanged(int w, int h, int a, int b) {
            shade.setShader(new LinearGradient(0, U.px(190), 0, U.px(640), new int[]{0x000e1011, 0x8c0e1011, 0xe60e1011, 0xf50e1011}, new float[]{0, .34f, .62f, 1}, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) {
            if (m == null) return;
            float w = getWidth(), a = U.px(96);
            if (mode == INFO && error == null && !wait && !pre.playing()) {
                // paused: seen from the sofa without reading
                float o = U.px(60), cx = w / 2, cy = U.px(540) - low.getTranslationY();
                q.setColor(0x99000000); c.drawCircle(cx, cy, o, q); q.setColor(U.INK);
                U.icon(c, "pause", cx - U.px(28), cy - U.px(28), U.px(56), U.INK);
            }
            c.drawRect(0, U.px(190), w, getHeight() + U.px(20), shade);
            Bitmap lg = U.logo(m.logo);
            float x = a, y = U.px(420);
            if (lg != null) {
                float hh = U.px(54), ww = Math.min(U.px(170), lg.getWidth() * hh / lg.getHeight());
                hh = ww * lg.getHeight() / lg.getWidth();
                r.set(U.rtl ? w - x - ww : x, y - hh / 2, U.rtl ? w - x : x + ww, y + hh / 2);
                c.drawBitmap(lg, null, r, q);
                x += ww + U.px(24);
            } else {
                U.line(c, m.name, n, a, w - a, y + U.px(9));
                x += n.measureText(m.name) + U.px(24);
            }
            long[] sp = pre.span();
            long here = sp == null ? 0 : goal >= 0 ? goal : sp[2];
            boolean late = sp != null && sp[1] - here > 15000;
            String title = m.title;
            String[] meta = m.meta;
            float part = m.progress;
            if (late) for (EpgItemDto i : epg()) {
                long i0 = Math.min(i.start, i.end) * 1000, i1 = Math.max(i.start, i.end) * 1000;
                if (here >= i0 && here < i1) { title = M.clean(i.name); meta = new String[]{U.span(Clock.raw(i0), Clock.raw(i1))}; break; }
            }
            // the one place red is used
            String tag = late && error == null && pre.playing() ? ago(sp[1] - here) : error != null ? U.t("OFFLINE", "לא זמין") : pre.playing() || wait ? U.t("LIVE", "חי") : U.t("PAUSED", "מושהה");
            float z = n.measureText(tag) + U.px(28);
            q.setColor(!late && error == null && (pre.playing() || wait) ? U.LIVE : U.HI);
            r.set(U.rtl ? w - x - z : x, y - U.px(20), U.rtl ? w - x : x + z, y + U.px(20));
            c.drawRoundRect(r, U.px(6), U.px(6), q);
            U.center(c, tag, n, r.left, r.right, y + U.px(9));
            q.setColor(U.INK);
            if (wait) {
                float o = U.px(17), cx = U.rtl ? r.left - U.px(44) : r.right + U.px(44);
                q.setStyle(Paint.Style.STROKE);
                q.setStrokeWidth(U.px(5));
                q.setColor(U.ACC);
                r.set(cx - o, y - o, cx + o, y + o);
                c.drawArc(r, SystemClock.uptimeMillis() / 3 % 360, 250, false, q);
                q.setStyle(Paint.Style.FILL);
                postInvalidateOnAnimation();
            }
            U.line(c, !digits.isEmpty() ? digits + "…" : error != null ? error : title, t, a, w - a, U.px(516));
            StringBuilder b = new StringBuilder();
            for (String e : meta) if (e.length() > 0) b.append(b.length() > 0 ? "     " : "").append(e);
            U.line(c, b, s, a, w - a, U.px(564));
            // time runs from left to right, like the keys that move through it
            if (sp != null) {
                float l = a, e = w - a, yy = U.px(594), len = Math.max(1, sp[1] - sp[0]), x1 = l + (e - l) * Math.min(1, (here - sp[0]) / len);
                q.setColor(0x40ffffff);
                r.set(l, yy, e, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
                q.setColor(U.ACC);
                r.set(l, yy, x1, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
                q.setColor(U.BG);
                for (EpgItemDto i : epg()) {
                    long i0 = Math.min(i.start, i.end) * 1000;
                    if (i0 > sp[0] && i0 < sp[1]) { float g = l + (e - l) * (i0 - sp[0]) / len; c.drawRect(g - U.px(2), yy, g + U.px(2), yy + U.px(6), q); }
                }
                q.setColor(U.INK);
                c.drawCircle(x1, yy + U.px(3), U.px(goal >= 0 ? 15 : 10), q);
                String at = hm(here);
                float half = k.measureText(at) / 2, mid = Math.max(l + half, Math.min(e - half, x1)), base = U.px(636);
                k.setColor(U.INK);
                c.drawText(at, mid - half, base, k);
                k.setColor(U.DIM);
                String from = hm(sp[0]), end = U.t("Live", "שידור חי");
                if (mid - half > l + k.measureText(from) + U.px(20)) c.drawText(from, l, base, k);
                float z1 = k.measureText(end);
                if (mid + half < e - z1 - U.px(20)) c.drawText(end, e - z1, base, k);
                if (mode != OFF) postInvalidateDelayed(1000);
            } else if (part >= 0) {
                float l = a, e = w - a, yy = U.px(594), p = (e - l) * Math.min(1, part);
                q.setColor(0x40ffffff);
                r.set(l, yy, e, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
                q.setColor(U.ACC);
                r.set(l, yy, l + p, yy + U.px(6));
                c.drawRoundRect(r, U.px(3), U.px(3), q);
            }
            q.setColor(U.INK);
        }
    }

    // ---- buttons ----------------------------------------------------------

    private final class Bar extends View {
        private final List<String> names = new ArrayList<>(), icons = new ArrayList<>();
        private final List<Runnable> acts = new ArrayList<>();
        private final TextPaint p = U.paint(26, 2, U.INK);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private int sel;
        Bar(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); }
        private void add(String n, String i, Runnable a) { names.add(n); icons.add(i); acts.add(a); }
        void build() {
            String was = sel < icons.size() ? icons.get(sel) : "";
            names.clear(); icons.clear(); acts.clear();
            add(pre.playing() ? U.t("Pause", "השהיה") : U.t("Play", "ניגון"), pre.playing() ? "pause" : "play", () -> { pre.toggle(); build(); info.invalidate(); });
            long[] s = pre.span();
            if (s != null && s[1] - s[2] > 15000) add(U.t("Back to live", "חזרה לשידור החי"), "live", () -> { pre.live(); mode(INFO); info.invalidate(); });
            if (!epg().isEmpty()) { Past.warm(current()); add(U.t("Guide", "לוח שידורים"), "list", () -> { choose(U.t("Guide", "לוח שידורים"), guide()); schedule = true; }); }
            if (tracks(C.TRACK_TYPE_AUDIO).size() > 1) add(U.t("Audio", "שמע"), "radio", () -> choose(U.t("Audio", "שמע"), tracks(C.TRACK_TYPE_AUDIO)));
            if (!tracks(C.TRACK_TYPE_TEXT).isEmpty()) add(U.t("Subtitles", "כתוביות"), "subs", () -> choose(U.t("Subtitles", "כתוביות"), tracks(C.TRACK_TYPE_TEXT)));
            add(fill ? U.t("Fit picture", "התאמה למסך") : U.t("Fill screen", "מילוי מסך"), "fill", () -> { fill = !fill; owner.fill(fill); build(); });
            // the same button stays chosen when others come and go
            int i = icons.indexOf(was.equals("play") ? "pause" : was.equals("pause") ? "play" : was);
            if (i < 0) i = icons.indexOf(was);
            sel = i >= 0 ? i : Math.max(0, Math.min(sel, names.size() - 1));
            invalidate();
        }
        private void choose(String t, List<Panel.Item> l) { schedule = false; panel.set(t, l); mode(PANEL); }
        void key(int k, boolean ok) {
            int fwd = U.rtl ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT, bck = U.rtl ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
            if (k == fwd && sel < names.size() - 1) sel++;
            else if (k == bck && sel > 0) sel--;
            else if (ok) { acts.get(sel).run(); return; }
            setContentDescription(names.get(sel));
            invalidate();
        }
        @Override protected void onFocusChanged(boolean g, int d, Rect x) { super.onFocusChanged(g, d, x); if (g && sel < names.size()) setContentDescription(names.get(sel)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float x = U.px(96), w = getWidth(), h = getHeight();
            for (int i = 0; i < names.size(); i++) {
                boolean f = i == sel && hasFocus();
                float z = p.measureText(names.get(i)) + U.px(108), l = U.rtl ? w - x - z : x;
                q.setColor(f ? U.INK : 0x33ffffff);
                r.set(l, 0, l + z, h);
                c.drawRoundRect(r, U.px(U.RB), U.px(U.RB), q);
                p.setColor(f ? U.DARK : U.INK);
                U.icon(c, icons.get(i), U.rtl ? l + z - U.px(28) - U.px(30) : l + U.px(28), (h - U.px(30)) / 2, U.px(30), f ? U.DARK : U.INK);
                float tx = U.rtl ? l + U.px(30) : l + U.px(74);
                c.drawText(names.get(i), tx, h / 2 + U.px(9), p);
                x += z + U.px(16);
            }
        }
    }

    // ---- list at the side -------------------------------------------------

    static final class Panel extends View {
        static final class Item {
            final String text, sub; final boolean on; final Runnable act;
            boolean can, gone, note, vod;
            /** The day, where there are several. */
            String day;
            Item(String t, String s, boolean o, Runnable a) { text = t; sub = s; on = o; act = a; }
            Item(String t, String s, boolean o, Runnable a, boolean c, boolean g) { this(t, s, o, a); can = c; gone = g; note = !c; }
        }
        private List<Item> l = new ArrayList<>();
        private String title = "";
        private int sel;
        private float f, at;
        private ValueAnimator an, mv;
        private final TextPaint h = U.paint(40, 3, U.INK), p = U.paint(27, 2, U.INK), s = U.paint(22, 1, U.DIM), dp = U.paint(25, 2, U.ACC);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        Panel(Context c) { super(c); setFocusable(true); setFocusableInTouchMode(true); if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false); }
        void set(String t, List<Item> x) { title = t; l = x; sel = 0; for (int i = 0; i < x.size(); i++) if (x.get(i).on) sel = i; at = sel; }
        /** More has arrived, above or below: what is chosen stays where it is. */
        void swap(List<Item> x) {
            if (x.isEmpty() || l.isEmpty()) return;
            Item was = l.get(Math.min(sel, l.size() - 1));
            int to = -1;
            for (int i = 0; i < x.size() && to < 0; i++) if (x.get(i).sub.replace("  ·  VOD", "").equals(was.sub.replace("  ·  VOD", "")) && x.get(i).text.equals(was.text)) to = i;
            if (to < 0) to = Math.max(0, Math.min(x.size() - 1, sel + x.size() - l.size()));
            if (mv != null) mv.cancel();
            l = x;
            sel = to;
            at = to;
            invalidate();
        }
        void show(boolean on) {
            if (on == (f > 0) && an == null) return;
            if (an != null) an.cancel();
            if (on) setAlpha(1);
            an = ValueAnimator.ofFloat(f, on ? 1 : 0);
            an.setDuration(on ? 280 : 200);
            an.setInterpolator(U.EASE);
            an.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); });
            an.start();
        }
        void key(int k, boolean ok) {
            int n = k == KeyEvent.KEYCODE_DPAD_DOWN ? sel + 1 : k == KeyEvent.KEYCODE_DPAD_UP ? sel - 1 : sel;
            // left is earlier here too: a day at a time
            if ((k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) && sel < l.size() && l.get(sel).day != null) n = day(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            if (n != sel && n >= 0 && n < l.size()) {
                sel = n;
                if (mv != null) mv.cancel();
                mv = ValueAnimator.ofFloat(at, n);
                mv.setDuration(Math.abs(at - n) > 3 ? 260 : 160);
                mv.setInterpolator(U.EASE);
                mv.addUpdateListener(v -> { at = (float) v.getAnimatedValue(); invalidate(); });
                mv.start();
                setContentDescription(l.get(n).text);
            }
            if (ok && sel < l.size() && l.get(sel).act != null) {
                boolean told = l.get(sel).gone || l.get(sel).vod || !l.get(sel).can && l.get(sel).note;
                l.get(sel).act.run();
                if (told) return;
                List<Item> x = new ArrayList<>();
                for (int i = 0; i < l.size(); i++) { Item y = new Item(l.get(i).text, l.get(i).sub, i == sel, l.get(i).act, l.get(i).can, l.get(i).gone); y.day = l.get(i).day; y.vod = l.get(i).vod; x.add(y); }
                l = x;
                invalidate();
            }
        }
        private void arrow(Canvas c, float x, float y, float z, boolean back, boolean on) {
            q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(U.px(4)); q.setStrokeCap(Paint.Cap.ROUND); q.setStrokeJoin(Paint.Join.ROUND); q.setColor(on ? U.INK : U.OFF);
            way.rewind();
            float a = back ? x + z * .62f : x + z * .38f, b = back ? x + z * .34f : x + z * .66f;
            way.moveTo(a, y + z * .22f); way.lineTo(b, y + z * .5f); way.lineTo(a, y + z * .78f);
            c.drawPath(way, q);
            q.setStyle(Paint.Style.FILL);
        }
        private final Path way = new Path();
        /** The same time of the day before or after, as near as there is one. */
        private int day(int d) {
            int i = sel;
            String was = l.get(sel).day;
            while (i >= 0 && i < l.size() && was.equals(l.get(i).day)) i += d;
            if (i < 0 || i >= l.size()) return d < 0 ? 0 : l.size() - 1;
            if (d > 0) return i;
            String now = l.get(i).day;
            while (i > 0 && now.equals(l.get(i - 1).day)) i--;
            return i;
        }
        @Override protected void onDraw(Canvas c) {
            if (f <= 0) return;
            float w = getWidth(), hh = getHeight(), z = U.px(640), left = U.rtl ? w - z * f : -z * (1 - f), st = U.px(96);
            q.setColor(U.PANEL);
            c.drawRect(left, 0, left + z, hh, q);
            String day = sel < l.size() ? l.get(sel).day : null;
            U.line(c, title, h, left + U.px(56), left + z - U.px(56), U.px(day == null ? 110 : 88));
            if (day != null) {
                // the day one is in, between the arrows that lead to its neighbours
                float i = U.px(26), y = U.px(132), x0 = U.rtl ? left + z - U.px(56) : left + U.px(56), dw = dp.measureText(day), lx = U.rtl ? x0 - i * 2 - dw - U.px(24) : x0;
                boolean before = !day.equals(l.get(0).day), after = !day.equals(l.get(l.size() - 1).day);
                arrow(c, lx, y - U.px(22), i, true, before);
                c.drawText(day, lx + i + U.px(12), y, dp);
                arrow(c, lx + i + dw + U.px(24), y - U.px(22), i, false, after);
            }
            float top = U.px(day == null ? 160 : 172), off = Math.max(0, at * st - (hh - top) * .4f);
            c.save();
            c.clipRect(left, top, left + z, hh);
            for (int i = 0; i < l.size(); i++) {
                float y = top + i * st - off;
                if (y < top - st || y > hh) continue;
                Item x = l.get(i);
                boolean me = i == sel;
                if (me) { q.setColor(U.INK); r.set(left + U.px(32), y + U.px(4), left + z - U.px(32), y + st - U.px(4)); c.drawRoundRect(r, U.px(20), U.px(20), q); }
                p.setColor(me ? x.gone ? 0xff7b7e81 : U.DARK : x.gone ? U.OFF : U.INK);
                s.setColor(me ? 0xff4a4d50 : U.DIM);
                float a = left + U.px(56), b = left + z - U.px(56), in = x.on || x.can ? U.px(44) : 0;
                if (x.can && !x.on) U.icon(c, "play", U.rtl ? a : b - U.px(28), y + st / 2 - U.px(14), U.px(28), me ? U.DARK : U.ACC);
                if (x.on) U.icon(c, "check", U.rtl ? a : b - U.px(28), y + st / 2 - U.px(14), U.px(28), me ? U.DARK : U.ACC);
                float l0 = U.rtl ? a + in : a, r0 = U.rtl ? b : b - in;
                U.line(c, x.text, p, l0, r0, y + st / 2 + (x.sub.isEmpty() ? U.px(9) : -U.px(5)));
                if (!x.sub.isEmpty()) U.line(c, x.sub, s, l0, r0, y + st / 2 + U.px(26));
            }
            c.restore();
        }
    }
}
