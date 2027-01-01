// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import androidx.core.graphics.PathParser;
import java.io.InputStream;
import java.util.HashMap;

/** Shared measures, colours, fonts, icons and logos of the new design. */
final class U {
    static final boolean PHONE = true;
    static final int BG = 0xff0e1011, PANEL = 0xff1a1d1f, HI = 0xff2b2f32, LO = 0xff212527, KEY = 0xff25292c,
            INK = 0xfff8f6f1, SOFT = 0xffd3d2ce, DIM = 0xffa3a5a4, OFF = 0xff868a8b, ACC = 0xffffcb45, LIVE = 0xffd92f37, DARK = 0xff111314;
    /** Corner radius of cards and of buttons. */
    static final float RC = 10, RB = 24;
    static final Interpolator EASE = new PathInterpolator(.3f, .7f, .2f, 1f);
    static float s = 1, fs = 1;
    static boolean rtl, he;
    static final Typeface[] T = new Typeface[4];
    private static final HashMap<String, Bitmap> LOGOS = new HashMap<>();
    private static final HashMap<String, Path[]> ICONS = new HashMap<>();
    static Context app;

    static void init(Context c) {
        Resources r = c.getResources();
        android.util.DisplayMetrics m = r.getDisplayMetrics();
        // one unit is one dp; very narrow phones get everything a little smaller
        float small = Math.min(m.widthPixels, m.heightPixels) / m.density;
        s = m.density * Math.min(1, Math.max(.8f, small / 360f));
        fs = Math.max(.9f, Math.min(1.15f, r.getConfiguration().fontScale));
        // the app has a language of its own; the phone's must not turn half a page around
        he = rtl = !"en".equals(com.example.idan.box.Utils.getLanguage_key(c.getApplicationContext() != null ? c.getApplicationContext() : c));
        app = c.getApplicationContext();
        Img.setup(app);
        if (T[0] == null) Fix.moved(app);
        if (T[0] == null) {
            int[] w = {400, 600, 700, 800};
            for (int i = 0; i < 4; i++) {
                try { T[i] = Typeface.createFromAsset(app.getAssets(), "tvplus/ui" + w[i] + ".ttf"); }
                catch (Throwable e) { T[i] = i < 2 ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD; }
            }
        }
    }

    static void way(View v) { v.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR); }
    static int px(float v) { return Math.round(v * s); }
    /** A stretch of time, read from left to right in every language. */
    static String span(String a, String b) { return (rtl ? "\u200f" : "") + "\u200e" + Clock.span(a, b) + "\u200e"; }
    static String t(String en, String heb) { return he ? heb : en; }

    /** weight: 0 regular, 1 semibold, 2 bold, 3 extrabold */
    static TextPaint paint(float size, int weight, int color) {
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTextSize(size * s * fs);
        p.setTypeface(T[weight]);
        p.setColor(color);
        if (weight == 3 && !he) p.setLetterSpacing(-.03f);
        return p;
    }

    /** Tablets and unfolded phones. */
    static boolean big(Context c) { return c.getResources().getConfiguration().smallestScreenWidthDp >= 600; }

    /** One line of text, aligned to the reading start of [l, r]. */
    static void line(Canvas c, CharSequence x, TextPaint p, float l, float r, float base) {
        if (x == null || x.length() == 0) return;
        CharSequence e = TextUtils.ellipsize(Txt.mark(x), p, r - l, TextUtils.TruncateAt.END);
        float at = rtl ? r - p.measureText(e, 0, e.length()) : l;
        c.drawText(e, 0, e.length(), at, base, p);
    }

    static void center(Canvas c, CharSequence x, TextPaint p, float l, float r, float base) {
        CharSequence e = TextUtils.ellipsize(Txt.mark(x), p, r - l, TextUtils.TruncateAt.END);
        c.drawText(e, 0, e.length(), (l + r - p.measureText(e, 0, e.length())) / 2, base, p);
    }

    static int mix(int a, int b, float f) {
        if (f <= 0) return a;
        if (f >= 1) return b;
        return Color.argb((int) (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f),
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }

    static GradientDrawable box(int fill, float radius, int stroke, float sw) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radius * s);
        if (sw > 0) g.setStroke(Math.max(1, px(sw)), stroke);
        return g;
    }

    private static Boolean plain;
    /** The logos of channels and stations in white instead of their own colours. */
    static boolean plain() { if (plain == null) plain = app.getSharedPreferences("tvplus_ui", 0).getBoolean("plain_logos", false); return plain; }
    static void plain(boolean on) { plain = on; app.getSharedPreferences("tvplus_ui", 0).edit().putBoolean("plain_logos", on).apply(); LOGOS.clear(); }

    static Bitmap logo(String n) {
        if (n == null) return null;
        if (LOGOS.containsKey(n)) return LOGOS.get(n);
        Bitmap b = null;
        // not every logo has a white one
        for (String d : plain() ? new String[]{"plain/", ""} : new String[]{""}) {
            if (b == null) try (InputStream i = app.getAssets().open("tvplus/" + d + n + ".webp")) { b = BitmapFactory.decodeStream(i); } catch (Throwable ignored) { }
        }
        LOGOS.put(n, b);
        return b;
    }

    static String channelLogo(long id) {
        switch ((int) id) {
            case 11: return "kan";
            case 12: return "keshet";
            case 13: return "tv13";
            case 14: return "tv14";
            case 16: return "tv16";
            case 10: return "ch10";
            case 23: return "tv23";
            case 24: return "tv24";
            case 27: return "i24";
            case 5: return "sport5";
            case 33: return "makan";
            case 9: return "tv9";
            case 99: return "knesset";
        }
        return null;
    }

    static String radioLogo(String tag) {
        if (tag == null) return null;
        switch (tag) {
            case "glglz": return "glglz";
            case "glz": return "glz";
            case "kan-88": case "88": return "radio88";
            case "103fm": case "90fm": case "97fm": case "100fm": case "102fm": return "radio" + tag;
            case "99fm": case "eco99fm": case "eco99": return "eco99fm";
        }
        return null;
    }

    private static final Paint IP = new Paint(Paint.ANTI_ALIAS_FLAG);
    static {
        IP.setStyle(Paint.Style.STROKE);
        IP.setStrokeCap(Paint.Cap.ROUND);
        IP.setStrokeJoin(Paint.Join.ROUND);
        IP.setStrokeWidth(2);
    }

    static void icon(Canvas c, String n, float x, float y, float size, int color) {
        Path[] ps = ICONS.get(n);
        if (ps == null) {
            Path p = new Path();
            try { Path q = PathParser.createPathFromPathData(data(n)); if (q != null) p = q; } catch (Throwable ignored) { }
            switch (n) {
                case "search": p.addCircle(11, 11, 7, Path.Direction.CW); break;
                case "tv": rect(p, 3, 7, 18, 13, 3); break;
                case "film": rect(p, 4, 3, 16, 18, 2.5f); break;
                case "series": rect(p, 3, 9, 18, 12, 3); break;
                case "kids": case "help": case "clock": p.addCircle(12, 12, 9, Path.Direction.CW); break;
                case "vod": rect(p, 3, 4, 18, 16, 3.5f); break;
                case "radio": p.addCircle(6.5f, 18, 2.5f, Path.Direction.CW); p.addCircle(17.5f, 16, 2.5f, Path.Direction.CW); break;
                case "set": p.addCircle(12, 12, 3, Path.Direction.CW); break;
                case "clip": rect(p, 3, 5, 13, 14, 3); break;
                case "mic": rect(p, 9, 3, 6, 11, 3); break;
                case "apps": rect(p, 4, 4, 6, 6, 1.5f); rect(p, 14, 4, 6, 6, 1.5f); rect(p, 4, 14, 6, 6, 1.5f); rect(p, 14, 14, 6, 6, 1.5f); break;
            }
            ICONS.put(n, ps = new Path[]{p});
        }
        // drawn once per size and only tinted afterwards: outlines are expensive for a TV box
        int z = Math.max(1, Math.round(size)), pad = 2;
        String k = n + z;
        Bitmap b = STAMPS.get(k);
        if (b == null) {
            b = Bitmap.createBitmap(z + 2 * pad, z + 2 * pad, Bitmap.Config.ALPHA_8);
            Canvas o = new Canvas(b);
            o.translate(pad, pad);
            o.scale(z / 24f, z / 24f);
            IP.setColor(0xffffffff);
            o.drawPath(ps[0], IP);
            STAMPS.put(k, b);
        }
        TP.setColor(color);
        c.drawBitmap(b, x - pad, y - pad, TP);
    }
    private static final java.util.HashMap<String, Bitmap> STAMPS = new java.util.HashMap<>();
    private static final Paint TP = new Paint(Paint.FILTER_BITMAP_FLAG);

    private static void rect(Path p, float x, float y, float w, float h, float r) {
        p.addRoundRect(new RectF(x, y, x + w, y + h), r, r, Path.Direction.CW);
    }

    private static String data(String n) {
        switch (n) {
            case "search": return "M20.5 20.5 L16 16";
            case "fav": return "M6 3h12a1 1 0 0 1 1 1v17l-7-4-7 4V4a1 1 0 0 1 1-1z";
            case "tv": return "M8 2.5l4 4.5 4-4.5";
            case "film": return "M8.5 3v18M15.5 3v18M4 9h4.5M4 15h4.5M15.5 9H20M15.5 15H20M8.5 12h7";
            case "series": return "M6 5.5h12M8.5 2.5h7";
            case "kids": return "M8.5 14.5a4.5 4.5 0 0 0 7 0M9 9.5v.1M15 9.5v.1";
            case "vod": return "M10 9l5 3-5 3z";
            case "tg": return "M21 4L3 11l5.5 2.5L18 7l-7 8 6.5 5zM8.5 13.5V20l2.8-3";
            case "list": return "M10 6h11M10 12h11M10 18h11M3 8.5L6.5 12 3 15.5";
            case "radio": return "M9 18V5l11-2v13";
            case "set": return "M12 2.5L20 7v10l-8 4.5L4 17V7z";
            case "clip": return "M16 10l5-3v10l-5-3";
            case "go": return "M3 12h18M14.5 5.5L21 12l-6.500 6.500";
            case "plus": return "M12 5v14M5 12h14";
            case "live": return "M6 5.500v13l9.500-6.500zM19 5.500v13";
            case "prev": return "M18 5.500v13L8.500 12zM5 5.500v13";
            case "back": return "M4.300 4v5.200h5.200M4.900 9.200A8.200 8.200 0 1 1 4.200 15";
            case "ahead": return "M19.700 4v5.200h-5.200M19.100 9.200A8.200 8.200 0 1 0 19.800 15";
            case "small": return "M20.500 11V6a1 1 0 0 0-1-1h-15a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1H9M13 14h7.500v5H13z";
            case "pause": return "M8.500 5v14M15.500 5v14";
            case "fill": return "M4 9V5h4M20 9V5h-4M4 15v4h4M20 15v4h-4";
            case "subs": return "M4 5h16a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM7 15h5M15 15h2M7 11h2M12 11h5";
            case "play": return "M7 4.500v15l12-7.500z";
            case "help": return "M9.500 9.500a2.500 2.500 0 1 1 3.500 2.300c-.7.300-1 .8-1 1.700M12 16.600v.1";
            case "heart": return "M12 20S3.500 15 3.500 9A4.500 4.500 0 0 1 12 7a4.500 4.500 0 0 1 8.500 2c0 6-8.500 11-8.500 11z";
            case "del": return "M9 5h11a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H9l-6-7zM12 9.500l5 5M17 9.500l-5 5";
            case "space": return "M3 10v5h18v-5";
            case "down": return "M12 4v11M6.500 10L12 15.500 17.500 10M4 20h16";
            case "chev": return "M9 5l7 7-7 7";
            case "close": return "M5.500 5.500l13 13M18.500 5.500l-13 13";
            case "wide": return "M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7";
            case "narrow": return "M13 5v6h6M13 11l7-7M11 19v-6H5M11 13l-7 7";
            case "bright": return "M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.500 1.500M17.500 17.500L19 19M19 5l-1.500 1.500M6.500 17.500L5 19M12 7.500a4.500 4.500 0 1 0 .01 0";
            case "sound": return "M4 9.500v5h3.500L12 18.500v-13L7.500 9.500zM15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a7.800 7.800 0 0 1 0 11";
            case "palette": return "M12 3a9 9 0 0 0 0 18c1.500 0 2-1 1.500-2.200-.500-1.300.200-2.300 1.600-2.300H17a4 4 0 0 0 4-4C21 7 17 3 12 3zM7.500 12v.1M10 7.800v.1M14.600 7.800v.1";
            case "clock": return "M12 7v5.300l3.500 2.100";
            case "check": return "M4.500 12.500l5 5 10-11";
            case "mic": return "M5.500 11.500a6.500 6.500 0 0 0 13 0M12 18v3";
        }
        return "";
    }
}
