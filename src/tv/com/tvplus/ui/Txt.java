// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.text.*;

final class Txt {
    /** Hebrew when there is a word of it, even behind a foreign name: "The Voice - ..." reads from the right too. */
    static boolean rtl(CharSequence x) {
        boolean other = false;
        for (int i = 0; i < x.length(); i++) {
            byte d = Character.getDirectionality(x.charAt(i));
            if (d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return true;
            if (d == Character.DIRECTIONALITY_LEFT_TO_RIGHT) { if (!U.rtl) return false; other = true; }
        }
        return U.rtl && !other;
    }
    static CharSequence mark(CharSequence x) { return U.rtl && rtl(x) ? "\u200f" + x : x; }

    /** Wrapped text cut to a number of lines, aligned to the reading start of the interface. */
    static StaticLayout layout(CharSequence x, TextPaint p, int w, int lines, boolean center) {
        if (x == null) x = "";
        w = Math.max(1, w);
        // a line without letters (a date) would otherwise start at the wrong side
        if (U.rtl && rtl(x)) x = "\u200f" + x.toString().replace("\n", "\n\u200f");
        Layout.Alignment a = center ? Layout.Alignment.ALIGN_CENTER : rtl(x) == U.rtl ? Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_OPPOSITE;
        float sp = p.getTextSize() > 50 * U.s ? .95f : 1.12f;
        StaticLayout l = new StaticLayout(x, p, w, a, sp, 0, false);
        if (l.getLineCount() <= lines) return l;
        int s = l.getLineStart(lines - 1);
        CharSequence last = TextUtils.ellipsize(x.subSequence(s, Math.min(x.length(), s + 400)).toString().replace('\n', ' '), p, w * .97f, TextUtils.TruncateAt.END);
        return new StaticLayout(TextUtils.concat(x.subSequence(0, s), last), p, w, a, sp, 0, false);
    }
}
