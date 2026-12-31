package com.tvplus.ui;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.View;
import android.view.ViewGroup;
import com.squareup.picasso.Picasso;
import com.squareup.picasso.Target;

/** Radio and music have no picture of their own: the station's logo and programme, under the player's controls. */
final class Air extends View implements Target {
    private M m;
    private Bitmap pic;
    private final TextPaint t = U.paint(26, 3, U.INK), s = U.paint(15, 1, U.SOFT);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), glow = new Paint();
    private final RectF r = new RectF();

    static void put(Activity a, androidx.fragment.app.Fragment f, M m) {
        ViewGroup player = (ViewGroup) f.getView();
        Air x = new Air(a, m);
        // above the empty picture, below the controls
        player.addView(x, Math.min(1, player.getChildCount()), new ViewGroup.LayoutParams(-1, -1));
        x.setAlpha(0);
        x.animate().alpha(1).setDuration(300).start();
        if (f instanceof androidx.leanback.app.PlaybackSupportFragment) ((androidx.leanback.app.PlaybackSupportFragment) f).setBackgroundType(0);
        // the player's own drawing of a radio and its title would say the same thing again, across this one
        int[] ids = {id(a, "image"), id(a, "description_dock")};
        player.getViewTreeObserver().addOnGlobalLayoutListener(() -> { View shade = player.findViewById(id(a, "playback_fragment_background")); if (shade != null) shade.setVisibility(INVISIBLE); for (int i : ids) { View v = i == 0 ? null : player.findViewById(i); if (v != null && v.getVisibility() == VISIBLE) v.setVisibility(INVISIBLE); } });
        // the sound bars stand still on many boxes and lie across the buttons
        View bars = a.findViewById(id(a, "blast"));
        if (bars != null) bars.setAlpha(0);
    }
    private static int id(Activity a, String n) { return a.getResources().getIdentifier(n, "id", a.getPackageName()); }

    private Air(Context c, M m) {
        super(c);
        set(m);
    }

    /** Another station or song in the same player. */
    void set(M x) {
        m = x;
        pic = U.logo(m.logo);
        if (pic == null) Img.into(getContext(), m.image, U.px(240), this);
        invalidate();
    }

    @Override public void onBitmapLoaded(Bitmap b, Picasso.LoadedFrom f) { pic = b; invalidate(); }
    @Override public void onBitmapFailed(Exception e, Drawable d) { }
    @Override public void onPrepareLoad(Drawable d) { }

    @Override protected void onSizeChanged(int w, int h, int x, int y) {
        glow.setShader(new RadialGradient(w / 2f, h * .3f, Math.max(w, h) * .5f, 0xff23282b, 0xff0e1011, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h * .3f;
        c.drawRect(0, 0, w, h, glow);
        if (pic != null && !pic.isRecycled()) {
            float k = Math.min(U.px(210) / (float) pic.getWidth(), U.px(150) / (float) pic.getHeight()), a = pic.getWidth() * k / 2, b = pic.getHeight() * k / 2;
            r.set(cx - a, cy - b, cx + a, cy + b);
            c.drawBitmap(pic, null, r, q);
        } else U.icon(c, "radio", cx - U.px(48), cy - U.px(48), U.px(96), U.ACC);
        U.center(c, m.title, t, U.px(24), w - U.px(24), h * .3f + U.px(128));
        String x = m.name.equals(m.title) || m.name.isEmpty() ? m.sub : m.sub.isEmpty() ? m.name : m.name + "  ·  " + m.sub;
        U.center(c, x, s, U.px(24), w - U.px(24), h * .3f + U.px(156));
    }
}
