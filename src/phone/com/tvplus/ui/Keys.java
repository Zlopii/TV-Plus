// TV-Plus · Built by Zlopii
package com.tvplus.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import com.example.idan.box.tv.app.TvpApp;
import com.example.idan.box.tv.app.SearchSupportFragment;
import java.util.*;

/** Search with the phone's own keyboard. */
final class Keys extends FrameLayout {
    private final Host host;
    private final Stage stage;
    private final EditText edit;
    private final Tap back, clear, mic;
    private final Tap[] kinds = new Tap[2];
    private final boolean tv, both, voice;
    private boolean asked;
    private String note = "", sent = "";
    private final TextPaint small = U.paint(14, 1, U.DIM);
    private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);

    Keys(Context c, Host h, Stage s) {
        super(c);
        host = h;
        stage = s;
        setWillNotDraw(false);
        setBackgroundColor(U.BG);
        setClickable(true);
        String n = h.f.getClass().getSimpleName();
        both = n.startsWith("SearchMoviedb");
        tv = n.contains("TV");
        edit = new EditText(c);
        edit.setBackground(U.box(U.HI, 24, 0, 0));
        edit.setHint(both ? (tv ? U.t("Search for a series", "חיפוש סדרה") : U.t("Search for a film", "חיפוש סרט")) : U.t("Search", "חיפוש"));
        edit.setHintTextColor(U.OFF);
        edit.setTextColor(U.INK);
        edit.setTypeface(U.T[1]);
        edit.setTextSize(0, U.px(16) * U.fs);
        edit.setSingleLine(true);
        edit.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        edit.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        edit.setPaddingRelative(U.px(18), 0, U.px(50), 0);
        addView(edit);
        addView(back = new Tap(c, "chev", null, Tap.BARE, 24, () -> { fold(); h.a.finish(); }).say(U.t("Back", "חזרה")));
        back.setRotation(U.rtl ? 0 : 180);
        addView(clear = new Tap(c, "close", null, Tap.BARE, 18, () -> { edit.setText(""); unfold(); }).say(U.t("Clear", "ניקוי")));
        addView(mic = new Tap(c, "mic", null, Tap.BARE, 20, this::speak).say(U.t("Speak", "חיפוש קולי")));
        voice = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(c.getPackageManager()) != null;
        if (both) for (int i = 0; i < 2; i++) {
            final boolean me = (i == 1) == tv;
            addView(kinds[i] = new Tap(c, null, i == 0 ? U.t("Films", "סרטים") : U.t("Series", "סדרות"), me ? Tap.FULL : Tap.SOFT, 0, () -> { if (!me) other(); }));
        }
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence x, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence x, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable x) { if (x.toString().trim().isEmpty()) { sent = ""; asked = false; stage.busy(false); stage.wipe(true); } ask(650); }
        });
        edit.setOnEditorActionListener((v, id, e) -> { sent = ""; ask(0); fold(); return true; });
        String s0 = h.a.getIntent().getStringExtra("tvpq");
        if (s0 != null) { edit.setText(s0); edit.setSelection(s0.length()); }
        else postDelayed(this::unfold, 250);
    }

    int tall() { return getPaddingTop() + U.px(both ? 118 : note.isEmpty() ? 70 : 96); }
    @Override protected void onMeasure(int a, int b) {
        int w = MeasureSpec.getSize(a);
        setMeasuredDimension(w, tall());
        ask(edit, w - U.px(68), U.px(46));
        for (int i = 0; i < getChildCount(); i++) if (getChildAt(i) instanceof Tap) { Tap t = (Tap) getChildAt(i); boolean k = t == kinds[0] || t == kinds[1]; ask(t, k ? U.px(92) : U.px(48), k ? U.px(42) : U.px(48)); }
    }
    private static void ask(View v, int w, int h) { v.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)); }
    private void put(View v, int x, int y) { int l = U.rtl ? getWidth() - x - v.getMeasuredWidth() : x; v.layout(l, y, l + v.getMeasuredWidth(), y + v.getMeasuredHeight()); }
    @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
        int y = getPaddingTop() + U.px(8);
        put(back, U.px(4), y - U.px(1));
        put(edit, U.px(52), y);
        int e = getWidth() - U.px(64);
        put(clear, e, y - U.px(1));
        put(mic, e, y - U.px(1));
        boolean empty = edit.length() == 0;
        clear.setVisibility(empty ? GONE : VISIBLE);
        mic.setVisibility(empty && voice ? VISIBLE : GONE);
        if (both) { put(kinds[0], U.px(16), y + U.px(52)); put(kinds[1], U.px(116), y + U.px(52)); }
    }

    void fold() { InputMethodManager m = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE); m.hideSoftInputFromWindow(getWindowToken(), 0); edit.clearFocus(); stage.requestFocus(); }
    private void unfold() { edit.requestFocus(); InputMethodManager m = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE); m.showSoftInput(edit, 0); }

    void results(List<Rows.R> l) {
        for (Rows.R x : l) for (Object o : x.cards.items) if (!(o instanceof Rows.Note)) { asked = false; note(""); removeCallbacks(none); stage.busy(false); }
        invalidate();
    }
    private final Runnable none = this::nothing;
    private void nothing() { if (asked) { asked = false; sent = ""; note(Fix.online() ? U.t("No results", "לא נמצאו תוצאות") : Fix.offline()); stage.busy(false); } }
    private void note(String s) { boolean was = note.isEmpty(); note = s; if (was != s.isEmpty() && !both) { requestLayout(); stage.room(); } invalidate(); }
    private boolean pressed;
    private final Runnable go = this::send;
    private void send() {
        String s = edit.getText().toString().trim();
        if (s.length() < (pressed ? 2 : 3) || s.equals(sent)) return;
        if (!Fix.online()) { note(Fix.offline()); return; }
        sent = s;
        stage.wipe(false);
        asked = true;
        stage.busy(true);
        postDelayed(none, 6000);
        try { TvpApp.provider((SearchSupportFragment) host.f).onQueryTextChange(s); } catch (Throwable e) { Hooks.log(e); }
    }
    private void ask(int wait) {
        removeCallbacks(none);
        int n = edit.getText().toString().trim().length();
        pressed = wait == 0;
        note(n > 0 && n < (pressed ? 2 : 3) ? pressed ? U.t("At least 2 letters", "לפחות 2 אותיות") : U.t("Press search for short names", "שם קצר? לחצו חיפוש") : "");
        removeCallbacks(go);
        if (wait == 0) go.run(); else postDelayed(go, wait);
        requestLayout();
        invalidate();
    }

    private void other() {
        Intent i = new Intent(host.a, tv ? com.example.idan.box.Tasks.Torrentz.TMDB.SearchMoviedbActivity.class : com.example.idan.box.Tasks.Torrentz.TMDB.SearchMoviedbTVActivity.class);
        long id = host.a.getIntent().getLongExtra("ID", 37);
        i.putExtra("ID", tv ? id - (id > 100 ? 10 : 1) : id + (id > 100 ? 10 : 1));
        if (edit.length() > 0) i.putExtra("tvpq", edit.getText().toString());
        host.a.startActivity(i);
        host.a.finish();
        host.a.overridePendingTransition(0, 0);
    }
    private void speak() { try { host.f.startActivityForResult(((SearchSupportFragment) host.f).getRecognizerIntent(), 16); } catch (Throwable e) { Hooks.log(e); } }

    @Override protected void onDraw(Canvas c) {
        if (note.isEmpty()) return;
        float y = getPaddingTop() + U.px(both ? 85 : 78);
        if (!both) U.line(c, note, small, U.px(24), getWidth() - U.px(24), y + U.px(4));
        else U.line(c, note, small, U.rtl ? U.px(16) : U.px(224), U.rtl ? getWidth() - U.px(224) : getWidth() - U.px(16), y);
    }
}
