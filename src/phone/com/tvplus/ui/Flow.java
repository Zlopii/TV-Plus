// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.graphics.*;
import android.os.Bundle;
import android.view.View;
import android.view.ViewTreeObserver;
import androidx.recyclerview.widget.RecyclerView;
import java.io.InputStream;

/** The movement that ties the pages together. The light version goes without all of it, and so does a phone whose owner has switched animations off. */
final class Flow {
    private Flow() { }
    private static Boolean full;
    static boolean on() {
        if (full == null) {
            full = false;
            try (InputStream i = U.app.getAssets().open("tvplus/update.json")) { byte[] b = new byte[2000]; int n = i.read(b); full = n > 0 && !new String(b, 0, n, "UTF-8").contains("phone-lite"); }
            catch (Throwable e) { Hooks.log(e); }
        }
        return full && (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }

    // ---- from page to page ------------------------------------------------

    private static boolean told;
    /** Every page comes in from the side it is read towards, and leaves the same way; players fade. */
    static void pages(Activity a) {
        if (told || !on()) return;
        told = true;
        final int page = style(a, U.rtl ? "TvpPageRtl" : "TvpPageLtr"), fade = style(a, "TvpFade");
        if (page == 0 || fade == 0) return;
        a.getApplication().registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity x, Bundle b) {
                String n = x.getClass().getName();
                if (!n.startsWith("com.example.idan.box.") || x instanceof com.example.idan.box.ui.MainActivity) return;
                x.getWindow().setWindowAnimations(n.contains(".Players.") || n.contains("Trailer") || n.contains("Login") ? fade : page);
            }
            @Override public void onActivityStarted(Activity x) { }
            @Override public void onActivityResumed(Activity x) { }
            @Override public void onActivityPaused(Activity x) { }
            @Override public void onActivityStopped(Activity x) { }
            @Override public void onActivitySaveInstanceState(Activity x, Bundle b) { }
            @Override public void onActivityDestroyed(Activity x) { }
        });
    }
    private static int style(Activity a, String n) { return a.getResources().getIdentifier(n, "style", a.getPackageName()); }

    // ---- what comes up on a page ------------------------------------------

    /** What has just arrived rises into its place, one after the other. */
    static void rise(RecyclerView g, View but) {
        if (!on()) return;
        g.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                g.getViewTreeObserver().removeOnPreDrawListener(this);
                int k = 0;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View v = g.getChildAt(i);
                    if (v != but) up(v, Math.min(9, k++) * 34L, 18);
                }
                return true;
            }
        });
    }
    private static void up(View v, long after, float dp) {
        v.animate().cancel();
        v.setAlpha(0);
        v.setTranslationY(U.px(dp));
        v.animate().alpha(1).translationY(0).setStartDelay(after).setDuration(300).setInterpolator(U.EASE).withEndAction(() -> v.animate().setStartDelay(0)).start();
    }
    /** A row that joins the others later. */
    static void join(View v) { if (on() && v.getAlpha() == 1) up(v, 0, 10); }
    /** One page of the same screen takes the place of another: deeper comes from the reading direction, back from the other side. */
    static void turn(View v, boolean deeper) {
        if (!on()) return;
        v.animate().cancel();
        v.setAlpha(0);
        v.setTranslationX(U.px(40) * (deeper == U.rtl ? -1 : 1));
        v.animate().alpha(1).translationX(0).setDuration(240).setInterpolator(U.EASE).start();
    }

    // ---- while a page is still empty --------------------------------------

    /** The shape of what is about to come: lines of a list, a grid, or rows, with light running over them. */
    static final class Ghost {
        static final int LIST = 0, GRID = 1, ROWS = 2;
        int form = GRID, kind = M.POSTER;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix mx = new Matrix();
        private final RectF r = new RectF();
        private LinearGradient g;
        private float span, w;
        private Canvas c;
        private void box(float x, float y, float bw, float bh, float round) {
            r.set(U.rtl ? w - x - bw : x, y, U.rtl ? w - x : x + bw, y + bh);
            c.drawRoundRect(r, U.px(round), U.px(round), p);
        }
        void draw(Canvas c, float w, float top, float h, float wide, long now, float alpha) {
            this.c = c; this.w = w;
            if (g == null || span != w) { span = w; g = new LinearGradient(0, 0, w * .7f, w * .2f, new int[]{U.PANEL, 0xff282c2f, U.PANEL}, null, Shader.TileMode.CLAMP); p.setShader(g); }
            float z = now % 1300 / 1300f * 2.2f - 1;
            mx.setTranslate((U.rtl ? -z : z) * w + (U.rtl ? w * .3f : 0), 0);
            g.setLocalMatrix(mx);
            p.setAlpha((int) (255 * alpha));
            float m = U.px(16), y = top;
            int n = Math.max(1, Card.columns(kind, wide));
            if (form == ROWS) {
                float[] s = Card.size(kind);
                for (; y < h; y += U.px(44 + s[1] + 18)) {
                    box(m, y + U.px(16), U.px(128), U.px(15), 7);
                    for (float x = m; x < w; x += U.px(s[0] + 10)) box(x, y + U.px(44), U.px(s[0]), U.px(kind == M.POSTER ? s[1] : s[1] - 46), U.RC);
                }
            } else if (form == LIST || n == 1) {
                float ph = U.px(82), pw = ph * 16 / 9, x = m + pw + U.px(14);
                for (int i = 0; y < h; y += U.px(96), i++) {
                    box(m, y + U.px(7), pw, ph, U.RC);
                    box(x, y + U.px(30), Math.min(w - x - m, U.px(i % 2 == 0 ? 168 : 132)), U.px(14), 7);
                    box(x, y + U.px(54), U.px(i % 3 == 0 ? 84 : 104), U.px(11), 5.5f);
                }
            } else {
                float gap = U.px(10), cw = (w - 2 * m - (n - 1) * gap) / n, ch = kind == M.POSTER || kind == M.ALL ? cw * 1.5f : cw;
                for (; y < h; y += ch + gap) for (int i = 0; i < n; i++) box(m + i * (cw + gap), y, cw, ch, U.RC);
            }
        }
    }
}
