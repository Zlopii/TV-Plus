// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.graphics.*;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;

/** Title, facts and description of the focused item. */
final class Hero extends View {
    private final TextPaint k = U.paint(24, 1, U.SOFT), t = U.paint(76, 3, U.INK), m = U.paint(23, 1, U.SOFT), d = U.paint(25, 0, U.DIM);
    private String kick = "";
    private String[] meta = {};
    private StaticLayout title, desc;
    private int lines = 2;

    Hero(Context c, int descLines) { super(c); lines = descLines; }

    @Override public boolean hasOverlappingRendering() { return false; }

    void set(String kicker, M x) {
        int w = U.px(1120);
        kick = kicker == null ? "" : kicker;
        String s = x.title.replace('\n', ' ');
        t.setTextSize((s.length() > 44 ? 50 : s.length() > 26 ? 62 : 76) * U.s);
        title = Txt.layout(s, t, w, 2, false);
        String b = x.desc.replaceAll("\\s*\\n\\s*", "\n").trim();
        desc = b.isEmpty() ? null : Txt.layout(b, d, U.px(980), lines, false);
        meta = x.meta;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (title == null) return;
        float y = getHeight(), w = getWidth(), s = U.px(262);
        if (desc != null) { y -= desc.getHeight(); put(c, desc, s, y, w); y -= U.px(16); }
        if (meta.length > 0) {
            float x = s, base = y - U.px(8);
            for (int i = 0; i < meta.length; i++) {
                if (meta[i].length() == 0) continue;
                if (x > s) {
                    m.setColor(0x59ffffff);
                    float dx = x + U.px(14);
                    c.drawRect((U.rtl ? w - dx : dx) - U.px(1), base - U.px(17), (U.rtl ? w - dx : dx) + U.px(1), base + U.px(1), m);
                    x += U.px(28);
                }
                m.setColor(U.SOFT);
                CharSequence e = android.text.TextUtils.ellipsize(meta[i], m, U.px(700), android.text.TextUtils.TruncateAt.END);
                float z = m.measureText(e, 0, e.length());
                c.drawText(e, 0, e.length(), U.rtl ? w - x - z : x, base, m);
                x += z;
            }
            y -= U.px(48);
        }
        y -= title.getHeight();
        put(c, title, s, y, w);
        if (kick.length() > 0) U.line(c, kick, k, s, w - s, y - U.px(16));
    }

    private void put(Canvas c, StaticLayout l, float s, float y, float w) {
        c.save();
        c.translate(U.rtl ? w - s - l.getWidth() : s, y);
        l.draw(c);
        c.restore();
    }
}
