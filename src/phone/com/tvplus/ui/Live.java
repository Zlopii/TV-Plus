package com.tvplus.ui;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.*;
import android.widget.FrameLayout;
import androidx.recyclerview.widget.*;
import com.example.idan.box.Classes.Dtos.EpgItemDto;
import com.example.idan.box.Utils;
import com.example.idan.box.model.Video;
import com.google.android.exoplayer2.*;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.trackselection.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Watching a channel. Upright: picture, programme, and below it the channels or the guide. Lying: only the picture and its controls. */
final class Live extends FrameLayout implements Over.Src {
    interface Owner { void zap(Video v); void back(); void fill(boolean on); void turned(); }

    /** Stations hand out their stream some way behind the clock; only more than this counts as looking back. */
    private static final long LATE = 30000;
    private final Activity a;
    private final Owner owner;
    private final Preview pre;
    private final Over over;
    private final Under under;
    private final Info info;
    private final Tap[] tabs = new Tap[2];
    private final RecyclerView list;
    private final Sheet.Lines guide;
    private final Sheet sheet;
    private List<Video> all = new ArrayList<>();
    private int at, tab;
    private boolean fill, wait, small;
    private String error;
    private float shape = 16 / 9f;
    boolean on;
    /** The channel being watched, if any. */
    static Live now;
    private final RectF box = new RectF();
    private final Rect safe = new Rect();

    Live(Activity c, Owner o, Preview p) {
        super(c);
        a = c;
        owner = o;
        pre = p;
        setClipChildren(false);
        under = new Under();
        addView(under);
        info = new Info();
        under.addView(info);
        for (int i = 0; i < 2; i++) { final int n = i; under.addView(tabs[i] = new Tap(c, null, i == 0 ? U.t("Channels", "ערוצים") : U.t("Guide", "לוח שידורים"), Tap.BARE, 0, () -> tab(n))); }
        list = new RecyclerView(c);
        list.setLayoutManager(new LinearLayoutManager(c));
        list.setItemAnimator(null);
        list.setClipToPadding(false);
        list.setOverScrollMode(OVER_SCROLL_NEVER);
        list.setPadding(U.px(16), 0, U.px(16), 0);
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return all.size(); }
            @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup q, int t) {
                Card v = new Card(q.getContext(), Card.LIST);
                v.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(v) { };
                v.setOnClickListener(x -> { int i = h.getAdapterPosition(); if (i >= 0 && i != at) go(i); });
                return h;
            }
            @Override public void onBindViewHolder(RecyclerView.ViewHolder h, int i) { Card v = (Card) h.itemView; v.chosen = i == at; v.bind(M.of(all.get(i), M.LIVE)); }
        });
        under.addView(list);
        guide = new Sheet.Lines(c);
        under.addView(guide);
        guide.setVisibility(GONE);
        over = new Over(c, this);
        addView(over);
        sheet = new Sheet(c);
        addView(sheet, new LayoutParams(-1, -1));
        setVisibility(GONE);
        turn = new OrientationEventListener(c) {
            @Override public void onOrientationChanged(int d) {
                if (d < 0 || forced == 0) return;
                boolean lies = d > 60 && d < 120 || d > 240 && d < 300, up = d < 25 || d > 335;
                // once the phone is held the way that was asked for, it may turn freely again
                if (forced == 1 && lies || forced == 2 && up) { forced = 0; a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER); }
            }
        };
    }

    // ---- upright and lying ------------------------------------------------

    private final OrientationEventListener turn;
    /** 1: lying was asked for with the button, 2: upright. */
    private int forced;
    private boolean lying() { return getWidth() > getHeight(); }
    @Override public Boolean full() { return lying(); }
    @Override public void full(boolean on) {
        forced = on ? 1 : 2;
        a.setRequestedOrientation(on ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if (turn.canDetectOrientation()) turn.enable();
    }
    void place(Rect s, RectF b) { safe.set(s); box.set(b); over.safe.set(s); if (!lying()) over.safe.set(0, 0, 0, 0); sheet.bottom = s.bottom; sheet.edge = Math.max(s.left, s.right); requestLayout(); over.requestLayout(); }
    private boolean pip() { return android.os.Build.VERSION.SDK_INT >= 24 && a.isInPictureInPictureMode(); }
    void small(boolean s) { if (small == s && (over.getVisibility() != VISIBLE) == s) return; small = s; over.setVisibility(s ? INVISIBLE : VISIBLE); if (s) sheet.close(); requestLayout(); }
    void shape(float x) { shape = x; Hooks.auto(a, pre.playing(), x); }

    @Override protected void onMeasure(int x, int y) {
        int w = MeasureSpec.getSize(x), h = MeasureSpec.getSize(y);
        setMeasuredDimension(w, h);
        boolean whole = w > h || small;
        over.whole = whole;
        int bw = whole ? w : Math.round(box.width()), bh = whole ? h : Math.round(box.height());
        over.measure(MeasureSpec.makeMeasureSpec(bw, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bh, MeasureSpec.EXACTLY));
        under.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, h - Math.round(box.bottom)), MeasureSpec.EXACTLY));
        sheet.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        boolean whole = lying() || small;
        int x = whole ? 0 : Math.round(box.left), y = whole ? 0 : Math.round(box.top);
        over.layout(x, y, x + over.getMeasuredWidth(), y + over.getMeasuredHeight());
        int low = Math.round(box.bottom);
        under.layout(0, low, getWidth(), low + under.getMeasuredHeight());
        under.setVisibility(whole ? INVISIBLE : VISIBLE);
        sheet.layout(0, 0, getWidth(), getHeight());
    }
    @Override protected void onSizeChanged(int w, int h, int x, int y) { super.onSizeChanged(w, h, x, y); if (on) { small(pip()); post(() -> { small(pip()); owner.turned(); over.refresh(); over.show(true); }); } }

    // ---- open and close ---------------------------------------------------

    void open(List<Video> channels, Video v) {
        on = true;
        now = this;
        over.deaf = android.os.SystemClock.uptimeMillis() + 450;
        all = channels;
        at = 0;
        for (int i = 0; i < all.size(); i++) if (M.key(all.get(i)).equals(M.key(v))) at = i;
        error = null;
        wait = true;
        list.getAdapter().notifyDataSetChanged();
        ((LinearLayoutManager) list.getLayoutManager()).scrollToPositionWithOffset(Math.max(0, at - 1), 0);
        info.set();
        tab(0);
        setVisibility(VISIBLE);
        under.setAlpha(0);
        under.setTranslationY(U.px(90));
        under.animate().alpha(1).translationY(0).setDuration(300).setInterpolator(U.EASE).start();
        over.setAlpha(1);
        over.show(true);
        a.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
        requestLayout();
        post(beat);
    }
    void close() {
        on = false;
        now = null;
        over.plain();
        forced = 0;
        turn.disable();
        removeCallbacks(beat);
        sheet.close();
        fill = false;
        owner.fill(false);
        over.setKeepScreenOn(false);
        over.animate().alpha(0).setDuration(140).start();
        under.animate().alpha(0).translationY(U.px(60)).setDuration(200).withEndAction(() -> { if (!on) { setVisibility(GONE); over.show(false); } }).start();
    }
    void end() { if (now == this) now = null; turn.disable(); removeCallbacks(beat); }
    /** True when it used the key itself. */
    boolean back() {
        if (sheet.open) { sheet.close(); return true; }
        if (lying() && !U.big(a)) { full(false); return true; }
        return false;
    }
    Video current() { return all.get(at); }

    /** The tick in the guide follows a jump at once. */
    private void ticks() { postDelayed(() -> { if (on && tab == 1 && guide.getScrollState() == 0) guide.set(guide(), false); }, 700); }
    private boolean plays;
    private final Runnable beat = new Runnable() {
        private int n;
        @Override public void run() {
            if (!on) return;
            small(pip());
            if (over.shown) { over.requestLayout(); over.invalidate(); }
            if (++n % 40 == 0) { info.set(); if (tab == 1 && guide.getScrollState() == 0) guide.set(guide(), false); }
            info.tick();
            boolean p = pre.playing();
            if (p != plays) { plays = p; over.refresh(); Hooks.auto(a, p, shape); }
            postDelayed(this, 500);
        }
    };

    void waiting(boolean w) { wait = w; error = null; over.refresh(); over.stay(); }
    void failed() { wait = false; error = Fix.online() ? U.t("This channel is not answering right now", "הערוץ לא מגיב כרגע") : Fix.offline(); over.show(true); over.refresh(); }
    void refresh() { if (!on) return; info.set(); for (int i = 0; i < list.getChildCount(); i++) { int n = list.getChildAdapterPosition(list.getChildAt(i)); if (n >= 0 && n < all.size()) ((Card) list.getChildAt(i)).bind(M.of(all.get(n), M.LIVE)); } }
    void frame(String key) { for (int i = 0; i < list.getChildCount(); i++) { Card c = (Card) list.getChildAt(i); if (c.m != null && key.equals(c.m.channel)) c.frame(); } }

    private void go(int i) {
        int old = at;
        at = i;
        error = null;
        wait = true;
        list.getAdapter().notifyItemChanged(old);
        list.getAdapter().notifyItemChanged(i);
        info.set();
        if (tab == 1) guide.set(guide(), true);
        LinearLayoutManager lm = (LinearLayoutManager) list.getLayoutManager();
        if (i < lm.findFirstCompletelyVisibleItemPosition() || i > lm.findLastCompletelyVisibleItemPosition()) { if (Math.abs(i - old) > 6) lm.scrollToPositionWithOffset(Math.max(0, i - 1), 0); else list.smoothScrollToPosition(i); }
        owner.zap(all.get(i));
        over.show(true);
        over.refresh();
    }
    boolean key(KeyEvent e) {
        int k = e.getKeyCode();
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_HEADSETHOOK || k == KeyEvent.KEYCODE_SPACE) { if (up) { toggle(); over.show(true); } return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE) { if (up && pre.playing() != (k == KeyEvent.KEYCODE_MEDIA_PLAY)) { toggle(); over.show(true); } return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_NEXT) { if (up) skip(1); return true; }
        if (k == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { if (up) skip(-1); return true; }
        return false;
    }

    private void tab(int n) {
        tab = n;
        for (int i = 0; i < 2; i++) { tabs[i].on = i == n; tabs[i].setSelected(i == n); tabs[i].invalidate(); }
        list.setVisibility(n == 0 ? VISIBLE : GONE);
        guide.setVisibility(n == 1 ? VISIBLE : GONE);
        if (n == 1) guide.set(guide(), true);
        under.invalidate();
    }

    // ---- what the controls ask --------------------------------------------

    @Override public String title() { String[] p = programme(); return p != null ? p[0] : M.of(current(), M.LIVE).title; }
    @Override public String sub() { M m = M.of(current(), M.LIVE); String[] p = programme(); return (m.name.equals(title()) ? "" : m.name) + (p != null ? "  ·  " + p[1] : m.sub.isEmpty() || m.sub.equals(U.t("Live", "שידור חי")) ? "" : "  ·  " + m.sub); }
    @Override public boolean ready() { return pre.main.first || error != null; }
    @Override public boolean playing() { return pre.playing(); }
    @Override public boolean waiting() { return wait && error == null; }
    @Override public String error() { return error; }
    @Override public long[] span() { return pre.span(); }
    @Override public void seek(long to) { pre.seek(to); info.tick(); ticks(); }
    @Override public String stamp(long t) { return hm(t); }
    @Override public String[] ends() { long[] s = pre.span(); return new String[]{s == null ? "" : hm(s[0]), U.t("Live", "שידור חי")}; }
    @Override public int live() { long[] s = pre.span(); return error != null ? 0 : s != null && s[1] - s[2] > LATE ? 2 : pre.playing() ? 1 : 0; }
    @Override public void golive() { pre.live(); ticks(); }
    @Override public void toggle() { if (error != null) { error = null; wait = true; owner.zap(current()); } else pre.toggle(); over.refresh(); Hooks.auto(a, pre.playing(), shape); }
    @Override public void leave() { if (!back()) owner.back(); }
    @Override public boolean many() { return all.size() > 1; }
    @Override public void skip(int d) { if (all.size() > 1) go((at + d + all.size()) % all.size()); }
    @Override public void fill(boolean on) { fill = on; owner.fill(on); }
    @Override public void shown(boolean on) { }
    @Override public float[] marks() {
        long[] s = pre.span();
        if (s == null) return new float[0];
        List<EpgItemDto> l = epg();
        float[] m = new float[l.size()];
        for (int i = 0; i < m.length; i++) m[i] = (Math.min(l.get(i).start, l.get(i).end) * 1000 - s[0]) / (float) Math.max(1, s[1] - s[0]);
        return m;
    }
    @Override public List<Over.B> more() {
        List<Over.B> l = new ArrayList<>();
        String ch = U.t("Channels", "ערוצים"), gd = U.t("Guide", "לוח שידורים"), cc = U.t("Subtitles", "כתוביות"), au = U.t("Audio", "שמע");
        if (lying()) {
            if (all.size() > 1) l.add(new Over.B("tv", ch, () -> sheet.open(ch, channels())));
            if (!guide().isEmpty()) l.add(new Over.B("list", gd, () -> sheet.open(gd, guide())));
        }
        if (!tracks(C.TRACK_TYPE_TEXT).isEmpty()) l.add(new Over.B("subs", cc, () -> sheet.open(cc, tracks(C.TRACK_TYPE_TEXT))));
        if (tracks(C.TRACK_TYPE_AUDIO).size() > 1) l.add(new Over.B("radio", au, () -> sheet.open(au, tracks(C.TRACK_TYPE_AUDIO))));
        if (Hooks.canSmall(a)) l.add(new Over.B("small", U.t("Small window", "חלון קטן"), () -> Hooks.small(a, shape)));
        return l;
    }
    private List<Sheet.Item> channels() {
        List<Sheet.Item> l = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) { M m = M.of(all.get(i), M.LIVE); final int n = i; l.add(new Sheet.Item(m.name, m.title.equals(m.name) ? "" : m.title, i == at, () -> go(n))); }
        return l;
    }

    // ---- time -------------------------------------------------------------

    private List<EpgItemDto> epg() {
        Video v = current();
        try { if (v.epgList == null) Utils.setEpgToChannel(v); } catch (Throwable e) { Hooks.log(e); }
        return v.epgList == null ? Collections.emptyList() : v.epgList;
    }
    private static String hm(long ms) { return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ms)); }
    /** Name and time of what is on the screen when that is not now. */
    private String[] programme() {
        long[] s = pre.span();
        if (s == null || s[1] - s[2] < LATE) return null;
        for (EpgItemDto i : epg()) {
            long i0 = Math.min(i.start, i.end) * 1000, i1 = Math.max(i.start, i.end) * 1000;
            if (s[2] >= i0 && s[2] < i1) return new String[]{M.clean(i.name), U.span(hm(i0), hm(i1))};
        }
        return null;
    }

    private List<Sheet.Item> tracks(int type) {
        List<Sheet.Item> l = new ArrayList<>();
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
                l.add(new Sheet.Item(n, "", sel, () -> s.ts.setParameters(s.ts.buildUponParameters().setRendererDisabled(rr, false).setSelectionOverride(rr, g, new DefaultTrackSelector.SelectionOverride(ii, 0)))));
            }
            if (type == C.TRACK_TYPE_TEXT && g.length > 0) {
                final int rr = r;
                l.add(0, new Sheet.Item(U.t("Off", "ללא"), "", now == null, () -> s.ts.setParameters(s.ts.buildUponParameters().clearSelectionOverrides(rr).setRendererDisabled(rr, true))));
            }
        }
        return l;
    }

    private List<Sheet.Item> guide() {
        List<Sheet.Item> l = new ArrayList<>();
        long[] s = pre.span();
        long now = System.currentTimeMillis() / 1000, here = s == null || s[1] - s[2] < LATE ? now : s[2] / 1000;
        SimpleDateFormat d = new SimpleDateFormat("EEEE", U.he ? new Locale("iw") : Locale.ENGLISH);
        String today = d.format(new Date());
        for (EpgItemDto x : epg()) {
            long a = Math.min(x.start, x.end), b = Math.max(x.start, x.end);
            if (b <= now && (s == null || b < s[0] / 1000 - 6 * 3600)) continue;
            // what already ran can be watched as far as the station still keeps it
            boolean can = s != null && a < now && b > s[0] / 1000 + 60, cut = can && a < s[0] / 1000;
            final long to = a * 1000;
            String day = d.format(new Date(a * 1000));
            l.add(new Sheet.Item(M.clean(x.name), (day.equals(today) ? "" : day + "  ") + U.span(hm(a * 1000), hm(b * 1000)) + (cut ? U.t("  ·  from ", "  ·  זמין מ-") + hm(s[0]) : ""), a <= here && here < b,
                    can ? () -> { pre.seek(to); if (!pre.playing()) pre.toggle(); over.show(true); info.tick(); } : null, can, b <= now && !can));
            if (l.size() > 80) break;
        }
        if (l.isEmpty() && !lying()) l.add(new Sheet.Item(U.t("There is no guide for this channel", "אין לוח שידורים לערוץ הזה"), "", false, null));
        return l;
    }

    // ---- under the picture ------------------------------------------------

    private final class Under extends FrameLayout {
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        Under() { super(a); setWillNotDraw(false); setBackgroundColor(U.BG); setClickable(true); }
        @Override protected void onMeasure(int x, int y) {
            int w = MeasureSpec.getSize(x), h = MeasureSpec.getSize(y);
            setMeasuredDimension(w, h);
            info.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), 0);
            int top = info.getMeasuredHeight() + U.px(48), ls = MeasureSpec.makeMeasureSpec(Math.max(0, h - top), MeasureSpec.EXACTLY);
            for (Tap t : tabs) t.measure(MeasureSpec.makeMeasureSpec(t.wants(U.px(44)), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(U.px(44), MeasureSpec.EXACTLY));
            if (list.getPaddingBottom() != safe.bottom + U.px(12)) { list.setPadding(U.px(16), U.px(4), U.px(16), safe.bottom + U.px(12)); guide.setPadding(0, U.px(4), 0, safe.bottom + U.px(12)); }
            list.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), ls);
            guide.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), ls);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int rr, int b) {
            int w = getWidth(), y = info.getMeasuredHeight();
            info.layout(0, 0, w, y);
            int x = U.px(0);
            for (Tap v : tabs) { int z = v.getMeasuredWidth(), q = U.rtl ? w - x - z : x; v.layout(q, y, q + z, y + U.px(44)); x += z; }
            y += U.px(48);
            list.layout(0, y, w, y + list.getMeasuredHeight());
            guide.layout(0, y, w, y + guide.getMeasuredHeight());
        }
        @Override protected void onDraw(Canvas c) {
            float y = info.getMeasuredHeight() + U.px(44);
            q.setColor(0x1affffff);
            c.drawRect(0, y, getWidth(), y + Math.max(1, U.px(.7f)), q);
            Tap v = tabs[tab];
            q.setColor(U.ACC);
            r.set(v.getLeft() + U.px(16), y - U.px(2), v.getRight() - U.px(16), y + U.px(1));
            c.drawRoundRect(r, U.px(1.5f), U.px(1.5f), q);
        }
    }

    /** Channel and programme. */
    private final class Info extends View {
        private final TextPaint t = U.paint(20, 3, U.INK), s = U.paint(13, 1, U.DIM), n = U.paint(14, 2, U.INK), d = U.paint(13.5f, 0, U.SOFT);
        private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private M m;
        private StaticLayout name, more;
        private String key = "", line = "";
        private int made;
        /** Name above the programme only when there is something to tell apart. */
        private boolean head() { return U.logo(m.logo) != null || !m.name.equals(title()); }
        Info() { super(a); }
        void tick() { String x = title() + sub(); if (!x.equals(key)) set(); }
        void set() {
            if (all.isEmpty()) return;
            m = M.of(current(), M.LIVE);
            key = title() + sub();
            setContentDescription(m.name + ", " + title());
            name = null;
            requestLayout();
            invalidate();
        }
        @Override protected void onMeasure(int x, int y) {
            int w = MeasureSpec.getSize(x);
            if (m != null && (name == null || made != w)) {
                made = w;
                String[] p = programme();
                name = Txt.layout(title(), t, w - U.px(32), 2, false);
                StringBuilder b = new StringBuilder();
                for (String i : p != null ? new String[]{p[1]} : m.meta) if (i.length() > 0) b.append(b.length() > 0 ? "   " : "").append(i);
                line = b.toString();
                more = p == null && m.desc.length() > 0 ? Txt.layout(m.desc.replaceAll("\\s*\\n\\s*", " "), d, w - U.px(32), 2, false) : null;
            }
            setMeasuredDimension(w, U.px(14 + 26 + 10 + 24 + 12 - (m == null || head() ? 0 : 32)) + (name == null ? 0 : name.getHeight()) + (more == null ? 0 : more.getHeight() + U.px(6)));
        }
        @Override protected void onDraw(Canvas c) {
            if (m == null || name == null) return;
            float w = getWidth(), in = U.px(16), y = U.px(14);
            Bitmap lg = U.logo(m.logo);
            if (!head()) y -= U.px(32);
            else if (lg != null) {
                float hh = U.px(24), ww = Math.min(U.px(90), lg.getWidth() * hh / lg.getHeight());
                hh = ww * lg.getHeight() / lg.getWidth();
                r.set(U.rtl ? w - in - ww : in, y + (U.px(24) - hh) / 2, U.rtl ? w - in : in + ww, y + (U.px(24) + hh) / 2);
                c.drawBitmap(lg, null, r, q);
            } else U.line(c, m.name, n, in, w - in, y + U.px(17));
            y += U.px(32);
            c.save(); c.translate(U.rtl ? w - in - name.getWidth() : in, y); name.draw(c); c.restore();
            y += name.getHeight() + U.px(17);
            U.line(c, line, s, in, w - in, y);
            y += U.px(11);
            if (more != null) { c.save(); c.translate(U.rtl ? w - in - more.getWidth() : in, y); more.draw(c); c.restore(); }
        }
    }
}
