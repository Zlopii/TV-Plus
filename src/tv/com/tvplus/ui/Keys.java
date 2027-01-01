// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.speech.RecognizerIntent;
import android.text.TextPaint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import com.example.idan.box.tv.app.TvpApp;
import com.example.idan.box.tv.app.SearchSupportFragment;
import java.util.*;

/** Search field with an own keyboard, made for the remote. */
final class Keys extends View {
    private static final String[][] SETS = {
            {"אבגדהוזחטי", "כךלמםנןסעפ", "ףצץקרשת'-."},
            {"abcdefghij", "klmnopqrst", "uvwxyz'-.&"},
            {"1234567890", ":!?+/()#@,", "\"*%=_;$€£₪"}};
    private Host host;
    private int set = U.he ? 0 : 1, row = 0, col = 0;
    private String q = "", note = "";
    private final List<String> fn = new ArrayList<>();
    private final TextPaint big = U.paint(54, 3, U.INK), hint = U.paint(54, 1, U.OFF), key = U.paint(29, 1, U.INK), small = U.paint(23, 1, U.INK);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final boolean tv, both;
    private boolean asked;

    Keys(Context c, Host h) {
        super(c);
        host = h;
        setFocusable(true);
        setFocusableInTouchMode(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        String n = h.f.getClass().getSimpleName();
        both = n.startsWith("SearchMoviedb");
        tv = n.contains("TV");
        fn.add("lang"); fn.add("num"); fn.add("space"); fn.add("del");
        if (both) fn.add("kind");
        if (new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(c.getPackageManager()) != null) fn.add("mic");
        String s = h.a.getIntent().getStringExtra("tvpq");
        if (s != null) { q = s; ask(); }
    }

    void results(List<Rows.R> l) {
        for (Rows.R x : l) for (Object o : x.cards.items) if (!(o instanceof Rows.Note)) { asked = false; note = ""; removeCallbacks(none); }
        invalidate();
    }

    private final Runnable none = () -> { if (asked) { note = Fix.online() ? U.t("No results", "לא נמצאו תוצאות") : Fix.offline(); invalidate(); } };
    private final Runnable go = () -> {
        String s = q.trim();
        if (s.length() < 3) return;
        if (!Fix.online()) { note = Fix.offline(); invalidate(); return; }
        asked = true;
        postDelayed(none, 5000);
        try { TvpApp.provider((SearchSupportFragment) host.f).onQueryTextChange(s); } catch (Throwable e) { Hooks.log(e); }
    };
    private void ask() {
        removeCallbacks(none);
        int n = q.trim().length();
        note = n > 0 && n < 3 ? U.t("At least 3 letters", "לפחות 3 אותיות") : "";
        removeCallbacks(go); postDelayed(go, 650); invalidate(); setContentDescription(q);
    }
    private void type(String s) { q += s; ask(); }
    private void back() { if (q.length() > 0) { q = q.substring(0, q.length() - 1); ask(); } }

    private String label(String f) {
        switch (f) {
            case "lang": return set == 0 ? "ABC" : "אבג";
            case "num": return set == 2 ? (U.he ? "אבג" : "ABC") : "123";
            case "kind": return tv ? U.t("Series", "סדרות") : U.t("Films", "סרטים");
        }
        return null;
    }

    private void press() {
        if (row < 3) { type(SETS[set][row].substring(col, col + 1)); return; }
        switch (fn.get(col)) {
            case "lang": set = set == 0 ? 1 : 0; break;
            case "num": set = set == 2 ? (U.he ? 0 : 1) : 2; break;
            case "space": if (q.length() > 0 && !q.endsWith(" ")) type(" "); break;
            case "del": back(); break;
            case "kind":
                Intent i = new Intent(host.a, tv ? com.example.idan.box.Tasks.Torrentz.TMDB.SearchMoviedbActivity.class : com.example.idan.box.Tasks.Torrentz.TMDB.SearchMoviedbTVActivity.class);
                long id = host.a.getIntent().getLongExtra("ID", 37);
                i.putExtra("ID", tv ? id - (id > 100 ? 10 : 1) : id + (id > 100 ? 10 : 1));
                i.putExtra("tvpq", q);
                host.a.startActivity(i);
                host.a.finish();
                host.a.overridePendingTransition(0, 0);
                break;
            case "mic":
                try { host.f.startActivityForResult(((SearchSupportFragment) host.f).getRecognizerIntent(), 16); } catch (Throwable e) { Hooks.log(e); }
        }
        invalidate();
    }

    boolean last() { return row == 3; }
    private int cols() { return row < 3 ? 10 : fn.size(); }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        int in = turned() ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT, out = turned() ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        if (k == in) { if (col < cols() - 1) col++; }
        else if (k == out) { if (col > 0) col--; }
        else if (k == KeyEvent.KEYCODE_DPAD_UP) {
            if (row == 3) { col = Math.min(9, col * 10 / fn.size()); row = 2; } else if (row > 0) row--;
        } else if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (row == 3) return false;
            if (++row == 3) col = Math.min(fn.size() - 1, col * fn.size() / 10);
        } else if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) {
            if (e.getRepeatCount() == 0 || row == 3 && fn.get(col).equals("del")) press();
        } else if (k == KeyEvent.KEYCODE_DEL) back();
        else {
            int u = e.getUnicodeChar();
            if (u <= 0) return false;
            type(new String(Character.toChars(u)));
        }
        invalidate();
        return true;
    }

    /** Latin letters and digits run from left to right, whatever the page does. */
    private boolean turned() { return U.rtl && (row == 3 || set == 0); }
    private void cell(int rw, int i, RectF o) {
        if (U.rtl && rw < 3 && set != 0) i = 9 - i;
        float x0 = U.px(262), full = U.px(1010), g = U.px(10), h = U.px(68), n = rw < 3 ? 10 : fn.size();
        float w = (full - g * (n - 1)) / n, x = x0 + i * (w + g), y = U.px(212) + rw * (h + g);
        if (U.rtl) x = getWidth() - x - w;
        o.set(x, y, x + w, y + h);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        for (int a = 0; a < 4; a++) for (int i = 0; i < (a < 3 ? 10 : fn.size()); i++) {
            cell(a, i, r);
            if (r.contains(e.getX(), e.getY())) {
                if (e.getAction() == MotionEvent.ACTION_UP) { row = a; col = i; requestFocus(); press(); }
                return true;
            }
        }
        return false;
    }

    @Override protected void onFocusChanged(boolean on, int d, Rect x) { super.onFocusChanged(on, d, x); if (on && d == FOCUS_UP) row = 3; col = Math.min(col, cols() - 1); invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float s = U.px(262), w = getWidth();
        String h = both ? (tv ? U.t("Search for a series", "חיפוש סדרה") : U.t("Search for a film", "חיפוש סרט")) : U.t("Search", "חיפוש");
        U.icon(c, "search", U.rtl ? w - s - U.px(46) : s, U.px(108), U.px(46), U.SOFT);
        float a = U.rtl ? s : s + U.px(74), b = U.rtl ? w - s - U.px(74) : w - s;
        U.line(c, q.isEmpty() ? h : q, q.isEmpty() ? hint : big, a, b, U.px(150));
        if (!q.isEmpty()) {
            float z = Math.min(b - a, big.measureText(q)) + U.px(8);
            p.setColor(U.ACC);
            c.drawRect(U.rtl ? b - z - U.px(4) : a + z, U.px(102), U.rtl ? b - z : a + z + U.px(4), U.px(160), p);
        }
        if (!note.isEmpty()) {
            small.setColor(U.DIM);
            float z = small.measureText(note);
            c.drawText(note, U.rtl ? w - U.px(262) - U.px(1010) : U.px(262) + U.px(1010) - z, U.px(146), small);
        }
        for (int rw = 0; rw < 4; rw++) for (int i = 0; i < (rw < 3 ? 10 : fn.size()); i++) {
            cell(rw, i, r);
            boolean on = isFocused() && rw == row && i == col;
            p.setColor(on ? U.INK : U.KEY);
            c.drawRoundRect(r, U.px(U.RC), U.px(U.RC), p);
            int ink = on ? U.DARK : U.INK;
            if (rw < 3) {
                key.setColor(ink);
                U.center(c, SETS[set][rw].substring(i, i + 1), key, r.left, r.right, r.centerY() + U.px(10));
            } else {
                String t = label(fn.get(i));
                small.setColor(ink);
                if (t != null) U.center(c, t, small, r.left, r.right, r.centerY() + U.px(8));
                else U.icon(c, fn.get(i), r.centerX() - U.px(16), r.centerY() - U.px(16), U.px(32), ink);
            }
        }
    }
}
